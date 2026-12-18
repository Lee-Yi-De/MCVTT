package star;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.client.texture.*;
import net.minecraft.client.util.*;
import net.minecraft.entity.player.PlayerModelPart;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.util.tinyfd.TinyFileDialogs;
import javax.imageio.ImageIO;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import static star.Client.*;
import static star.Desk.*;
import static star.Table.*;

/** Local-only preview. Only the normalized 64x64 RGBA bytes cross the wire. */
public final class Wardrobe {
    static Identifier local;
    static void clear(){
        if(local!=null)mc().getTextureManager().destroyTexture(local);
        local=null;
    }
    static Actor worn(UUID id){
        if(view==null||view.playing==null||view.playing.isEmpty())return null;
        String key=view.playing.get(id.toString());
        return key==null?null:view.get(key);
    }
    static String display(UUID id){
        Actor b=worn(id);
        if(b==null)return null;
        String who=view.players.get(id.toString());
        return who==null?null:label(b,who);
    }
    public static Text tab(GameProfile profile){
        String text=display(profile.getId());
        return text==null?null:Text.literal(text);
    }
    static SkinTextures model(Identifier texture,boolean slim){
        return new SkinTextures(texture,null,null,null,slim?SkinTextures.Model.SLIM:SkinTextures.Model.WIDE,false);
    }
    public static SkinTextures skin(UUID id){
        Actor b=worn(id);if(b==null)return null;
        var tex=textures.get(b.skin);
        return tex==null?null:model(tex,b.slim);
    }
    static byte[] load(Path p)throws IOException{
        check(Files.isRegularFile(p)&&Files.size(p)<=1048576,"請選 1 MiB 內的 Skin PNG");
        try(var in=ImageIO.createImageInputStream(p.toFile())){
            var reader=ImageIO.getImageReadersByFormatName("png").next();
            try{
                reader.setInput(in,true,true);
                check(reader.getWidth(0)==64&&reader.getHeight(0)==64,"Skin 需為 64×64 PNG");
                var image=reader.read(0);byte[] raw=new byte[16384];
                for(int i=0;i<4096;i++){
                    int c=image.getRGB(i%64,i/64),j=i*4;
                    raw[j]=(byte)(c>>>16);raw[j+1]=(byte)(c>>>8);raw[j+2]=(byte)c;raw[j+3]=(byte)(c>>>24);
                }
                image.flush();return raw;
            }finally{reader.dispose();}
        }
    }
    static Identifier texture(byte[] raw){
        var image=new NativeImage(64,64,false);
        for(int i=0;i<4096;i++){
            int j=i*4,x=i%64,y=i/64;
            // Vanilla base layers must be opaque. Keep optional hat, coat and sleeve alpha.
            int alpha=y<16&&x<32||y>=16&&y<32||y>=48&&x>=16&&x<48?255:(raw[j+3]&255);
            image.setColor(x,y,(raw[j]&255)|((raw[j+1]&255)<<8)|((raw[j+2]&255)<<16)|(alpha<<24));
        }
        return mc().getTextureManager().registerDynamicTexture("star_skin",new NativeImageBackedTexture(image));
    }

    final Desk d;
    String id="",raw="";
    boolean slim,remove;
    int size,preset=-1;
    static final String[] looks={"guard","hunter","raider","mage","night","undead","scale","ember"};
    static final String[] labels={"衛兵","獵手","掠奪者","法師","夜裔","亡靈","鱗族","炎裔"};
    void cycle(){
        preset=(preset+1)%looks.length;
        byte[] bytes=MonsterStyle.paint(looks[preset]);
        clear();local=texture(bytes);raw=Base64.getEncoder().encodeToString(bytes);remove=false;slim=false;
    }
    Preview preview;
    net.minecraft.entity.mob.MobEntity animal;
    Wardrobe(Desk screen){d=screen;}
    void reset(){animal=null;preset=-1;id="";raw="";remove=false;preview=null;}
    void open(){
        if(!view.can(d.a)||view.obscured(d.a)){tell("請先選擇可控制的公開角色");return;}
        if(!id.equals(d.a.id)){reset();id=d.a.id;slim=d.a.slim;size=d.a.stature;}
        d.go(12);
    }
    void select(Path p){
        try{
            check(d.a!=null&&view.can(d.a)&&id.equals(d.a.id),"請先選擇自己的角色");
            preset=-1;byte[] bytes=load(p);clear();local=texture(bytes);
            raw=Base64.getEncoder().encodeToString(bytes);remove=false;
            tell("本機預覽 · 按儲存才會上傳");
        }catch(Exception bad){tell(bad instanceof IllegalArgumentException?bad.getMessage():"無法讀取 Skin，請選 64×64 PNG");}
    }
    void save(){
        if(d.a==null||!id.equals(d.a.id)||!view.can(d.a))return;
        send(G.toJson(new Cmd("look",view.rev,id,0,0,size,slim?1:0,raw,remove?"clear":"")));
    }
    class Preview extends OtherClientPlayerEntity {
        Preview(){super(mc().world,new GameProfile(UUID.randomUUID(),"StarPreview"));}
        @Override public SkinTextures getSkinTextures(){
            Identifier tex=remove?null:raw.isEmpty()?textures.get(d.a.skin):local;
            if(tex==null&&d.a.npc&&MonsterStyle.outfit(MonsterStyle.form(d.a.name)))tex=MonsterView.costume(MonsterStyle.form(d.a.name));
            return tex==null?DefaultSkinHelper.getSkinTextures(mc().player.getGameProfile()):model(tex,slim);
        }
        @Override public boolean isPartVisible(PlayerModelPart part){return part!=PlayerModelPart.CAPE;}
        @Override public Text getDisplayName(){return Text.empty();}
    }
    void draw(){
        Actor a=d.a;
        if(a==null||!id.equals(a.id)||!view.can(a)||view.obscured(a)){reset();d.go(9);return;}
        int w=d.width,h=d.bottom,l=Math.min(180,Math.max(98,w/3)),x=l+18,bw=w-x-11;
        d.btn("‹ 返回角卡",10,30,70,()->{reset();d.go(9);});
        d.label(a.name+"  ·  Skin 與體型",87,34,w-170,gold);
        d.btn("角色立繪",w-78,30,68,blue,false,()->{d.folio.side=a.layout;d.go(10);});
        d.box(10,51,l,h-50,0xff14293c);d.box(10,51,l,1,0xffceab66);
        if(preview==null||preview.getWorld()!=mc().world)preview=new Preview();
        boolean autoAnimal=a.npc&&!MonsterStyle.outfit(MonsterStyle.form(a.name))&&(remove||raw.isEmpty()&&a.skin.isEmpty());
        if(autoAnimal&&(animal==null||animal.getWorld()!=mc().world||animal.getType()!=Survival.modelFor(a.name)))
            animal=Survival.modelFor(a.name).create(mc().world);
        net.minecraft.entity.LivingEntity showing=autoAnimal&&animal!=null?animal:preview;
        int s=Math.min(68,Math.max(12,Math.min((h-86)*40/100,l/2)));
        if(showing==animal)s=Math.min(s,(int)((l-12)/Math.max(1.0f,showing.getWidth())));
        d.g.getMatrices().push();d.g.getMatrices().translate(0,0,80);
        InventoryScreen.drawEntity(d.g,11,56,l+9,h-22,s,0f,Math.clamp(d.mx,l/2-18,l/2+38),(h+34)/2f,showing);
        d.g.getMatrices().pop();
        boolean pending=!raw.isEmpty()||remove||size!=a.stature||slim!=a.slim;
        d.label(pending?"本機預覽 · 未儲存":a.skin.isEmpty()?"預設模型示意":"已儲存的外觀",16,h-15,l-10,pending?gold:sea);
        d.btn("選擇本機 Skin",x,52,bw/2-2,sea,true,()->{
            try{
                String path=TinyFileDialogs.tinyfd_openFileDialog("MCVTT Skin - 64x64 PNG",null,null,"PNG",false);
                if(path!=null)select(Path.of(path));
            }catch(Exception|LinkageError e){tell("也可以直接拖入 64×64 PNG");}
        });
        d.btn(slim?"窄臂  ·  3 px":"標準臂  ·  4 px",x+bw/2,52,bw-bw/2,()->slim=!slim);
        if(a.npc)d.btn(preset<0?"內建人形外觀 ›":"外觀 · "+labels[preset]+" ›",x,70,bw,this::cycle);
        else d.label("拖入 64×64 PNG · 上限 1 MiB",x,74,bw,muted);
        d.btn(a.npc?"自動外觀":"使用帳號外觀",x,89,bw/2-2,()->{preset=-1;remove=true;raw="";slim=false;});
        d.btn("重設預覽",x+bw/2,89,bw-bw/2,()->{reset();open();});
        d.label("體型   "+sizeLabel(size),x,112,bw,gold);
        for(int i=0;i<6;i++){
            int k=i-2;d.btn(SIZES[i],x+i%3*(bw/3),126+i/3*18,bw/3-2,size==k?sea:ink,size==k,()->size=k);
        }
        if(h>201)d.label(a.npc?"自訂 Skin 為人形 · 拖入 64×64 PNG":"站立約 "+String.format(Locale.ROOT,"%.2f",1.8*factor(size))+" 格高 · 影響視角與碰撞",x,168,bw,blue);
        if(h>232)d.folio.wrap("儲存後，同桌玩家能看見此角色的外觀。放大時請先站到空地。",x,186,bw,h-22);
        d.btn("儲存 Skin 與體型",x,h-18,bw,gold,true,this::save);
    }
}
