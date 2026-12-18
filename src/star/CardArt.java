package star;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.util.*;
import java.nio.file.*;
import java.io.IOException;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.render.*;
import net.minecraft.client.texture.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.*;
import org.lwjgl.util.tinyfd.TinyFileDialogs;
import static star.Client.*;
import static star.Table.*;
import static star.Artwork.*;

final class CardArt {
    static final Identifier DEFAULT=Identifier.of("startable","textures/item/character_card.png");
    static final Map<String,Identifier> images=new LinkedHashMap<>(32,0.75f,true);
    static final Map<String,Identifier> icons=new LinkedHashMap<>(32,0.75f,true);
    static final Map<String,Long> asked=new HashMap<>();
    static String upload="",target="";static int side,part;
    static void clear(){
        for(var group:List.of(images,icons)){for(var i:group.values())if(!i.equals(DEFAULT))mc().getTextureManager().destroyTexture(i);group.clear();}
        asked.clear();upload="";target="";
    }
    static void trim(Map<String,Identifier> group,int max){
        while(group.size()>max){String id=group.keySet().iterator().next();var tex=group.remove(id);if(!tex.equals(DEFAULT))mc().getTextureManager().destroyTexture(tex);}
    }
    static void tick(){
        trim(images,40);trim(icons,128);
        if(upload.isEmpty())return;
        if(view==null||!view.can(view.get(target))||view.busy){upload="";tell("立繪上傳中斷，請確認控制權與裁定狀態");return;}
        send("U"+target+":"+part+":"+side+":"+upload.substring(part*CHUNK,(part+1)*CHUNK));
        if(++part==COUNT)upload="";
    }
    static boolean publish(String id,int layout,byte[] image){
        if(!upload.isEmpty()){tell("請等待上一張上傳完成");return false;}
        upload=Base64.getEncoder().encodeToString(image);target=id;side=layout;part=0;tell("正在發布立繪…");return true;
    }
    static void receive(String body){
        if(body.length()!=64+CHUNK*COUNT)return;
        String hash=body.substring(0,64);
        if(view==null||view.actors.stream().noneMatch(a->hash.equals(a.portrait)))return;
        byte[] bytes=Base64.getDecoder().decode(body.substring(64));
        if(bytes.length==LEN&&digest(bytes).equals(hash))texture(bytes);
    }
    static Identifier texture(byte[] bytes){
        String hash=digest(bytes);
        return images.computeIfAbsent(hash,k->{
            var img=new NativeImage(W,H,false);
            for(int i=0;i<W*H;i++){
                int j=i*4;
                img.setColor(i%W,i/W,(bytes[j]&255)|((bytes[j+1]&255)<<8)|((bytes[j+2]&255)<<16)|(bytes[j+3]<<24));
            }
            return mc().getTextureManager().registerDynamicTexture("role",new NativeImageBackedTexture(img));
        });
    }
    static Identifier portrait(Actor a){
        if(a.portrait.isEmpty()||view.obscured(a))return null;
        var tex=images.get(a.portrait);
        long now=System.currentTimeMillis();
        if(tex==null&&now-asked.getOrDefault(a.portrait,0L)>10000){send("P"+a.id);asked.put(a.portrait,now);}
        return tex;
    }
    static void show(DrawContext g,Identifier tex,int x,int y,int w,int h){
        if(tex!=null)g.drawTexture(tex,x,y,w,h,0,0,W,H,W,H);
    }
    static Path chooseFile(){
        String file=TinyFileDialogs.tinyfd_openFileDialog("MCVTT - Choose PNG / JPEG",null,null,"PNG / JPEG",false);
        return file==null?null:Path.of(file);
    }
    static byte[] load(Path file)throws IOException{
        check(Files.isRegularFile(file)&&Files.size(file)<=12582912,"請選 12 MiB 內的 PNG 或 JPG");
        BufferedImage src;
        try(var in=ImageIO.createImageInputStream(file.toFile())){
            var readers=ImageIO.getImageReaders(in);check(readers.hasNext(),"無法辨識圖片");
            var r=readers.next();
            try{
                check(Set.of("png","jpeg","jpg").contains(r.getFormatName().toLowerCase(Locale.ROOT)),"請選 PNG 或 JPG");
                r.setInput(in,true,true);
                int w=r.getWidth(0),h=r.getHeight(0);
                check(w>0&&h>0&&w<=8192&&h<=8192&&(long)w*h<=24000000L,"圖片請控制在 2400 萬像素、每邊 8192 內");
                var opts=r.getDefaultReadParam();int step=Math.max(1,Math.max(w/(W*2),h/(H*2)));
                opts.setSourceSubsampling(step,step,0,0);src=r.read(0,opts);
            }finally{r.dispose();}
        }
        double scale=Math.min((double)W/src.getWidth(),(double)H/src.getHeight());
        int w=Math.max(1,(int)Math.round(src.getWidth()*scale)),h=Math.max(1,(int)Math.round(src.getHeight()*scale));
        var canvas=new BufferedImage(W,H,BufferedImage.TYPE_INT_ARGB);
        var g=canvas.createGraphics();
        try{g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);g.drawImage(src,(W-w)/2,(H-h)/2,w,h,null);}
        finally{g.dispose();src.flush();}
        byte[] image=new byte[LEN];
        for(int i=0;i<W*H;i++){
            int c=canvas.getRGB(i%W,i/W),j=4*i;
            image[j]=(byte)(c>>16);image[j+1]=(byte)(c>>8);image[j+2]=(byte)c;image[j+3]=(byte)(c>>>24);
        }
        return image;
    }
    static Identifier icon(ItemStack stack){
        String code=RoleCard.art(stack);if(code.length()!=1368)return DEFAULT;
        return icons.computeIfAbsent(code,s->{
            int[] px;try{px=decode(s);}catch(RuntimeException e){return DEFAULT;}
            var image=new NativeImage(N,N,false);
            for(int i=0;i<px.length;i++){int c=px[i];image.setColor(i%N,i/N,(c&0xff00ff00)|((c>>16)&255)|((c&255)<<16));}
            return mc().getTextureManager().registerDynamicTexture("card",new NativeImageBackedTexture(image));
        });
    }
    static void render(ItemStack stack,net.minecraft.client.render.model.json.ModelTransformationMode mode,MatrixStack matrices,VertexConsumerProvider provider,int light,int overlay){
        var vc=provider.getBuffer(RenderLayer.getEntityCutoutNoCull(icon(stack)));var mat=matrices.peek();
        for(int i=0;i<4;i++){
            float x=i==1||i==2?1:0,y=i>=2?1:0;
            vc.vertex(mat,x,y,.5f).color(0xffffffff).texture(x,1-y).overlay(overlay).light(light).normal(mat,0,0,1);
        }
    }
    static void register(){
        BuiltinItemRendererRegistry.INSTANCE.register(RoleCard.ITEM,CardArt::render);
        RoleCard.visibleName=id->{Actor a=view==null?null:view.get(id);return a==null?"":a.name;};
    }
}
