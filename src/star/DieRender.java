package star;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.util.Identifier;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import java.util.*;
import static star.Client.*;
import static star.Tumble.*;
import static star.Table.*;

final class DieRender {
    static final Identifier WHITE=Identifier.of("startable","textures/item/white.png");
    static class RollView{Thrown.Frame old,now;long stamp;}
    static final Map<String,RollView> rolling=new LinkedHashMap<>();
    static void clear(){rolling.clear();}
    static void receive(String body){
        var f=G.fromJson(body,Thrown.Frame.class);if(f.result()<0){rolling.remove(f.id());return;}
        var r=rolling.computeIfAbsent(f.id(),k->new RollView());r.old=r.now==null?f:r.now;r.now=f;r.stamp=System.nanoTime();
    }
    static Quaternionf rot(Thrown.Pose p){return new Quaternionf(p.qx(),p.qy(),p.qz(),p.qw());}
    static void vertex(VertexConsumer v,MatrixStack.Entry m,Vector3f p,Vector3f normal,int color){
        v.vertex(m,p.x,p.y,p.z).color(color).texture(.5f,.5f).overlay(OverlayTexture.DEFAULT_UV).light(15728880).normal(m,normal.x,normal.y,normal.z);
    }
    static void solid(WorldRenderContext ctx,Face[] faces,int side,int pair,int tint,boolean labels){
        var ms=ctx.matrixStack();var m=ms.peek();
        for(int j=0;j<faces.length;j++){
            var f=faces[j];var n=f.normal();var c=f.center();var corners=f.corners();
            int fill=0xff000000|(((tint&0xfefefe)>>1)&0x7f7f7f);
            var v=ctx.consumers().getBuffer(RenderLayer.getEntityCutoutNoCull(WHITE));
            for(int i=0;i<corners.length;i++){
                var a=corners[i];var b=corners[(i+1)%corners.length];
                var aa=new Vector3f(a).lerp(c,.092f);var bb=new Vector3f(b).lerp(c,.092f);
                vertex(v,m,c,n,fill);vertex(v,m,aa,n,fill);vertex(v,m,bb,n,fill);vertex(v,m,c,n,fill);
                int edge=0xff000000|tint;
                vertex(v,m,a,n,edge);vertex(v,m,b,n,edge);vertex(v,m,bb,n,edge);vertex(v,m,aa,n,edge);
            }
        }
        if(!labels)return;
        for(int j=0;j<faces.length;j++){
            var face=faces[j];var c=face.center();var n=face.normal();
            ms.push();ms.translate(c.x+n.x*.009f,c.y+n.y*.009f,c.z+n.z*.009f);
            ms.multiply(new Quaternionf().rotationTo(new Vector3f(0,0,1),n));
            float scale=faces.length>10?.035f:.046f;
            ms.scale(scale,-scale,scale);
            String text=side==100?""+((j+1)%10)+(pair==0?"0":""):Integer.toString(j+1);
            mc().textRenderer.draw(text,-mc().textRenderer.getWidth(text)/2f,-4,0xffffffff,false,ms.peek().getPositionMatrix(),ctx.consumers(),TextRenderer.TextLayerType.NORMAL,0,15728880);
            ms.pop();
        }
    }
    static void draw(WorldRenderContext ctx){
        if(rolling.isEmpty()||ctx.consumers()==null||ctx.matrixStack()==null||mc().world==null)return;
        long now=System.nanoTime();var eye=ctx.camera().getPos();var ms=ctx.matrixStack();
        rolling.values().removeIf(r->!r.now.zone().isEmpty()&&!ZoneChat.list.here().contains(r.now.zone())||now-r.stamp>(r.now.result()>0?4600000000L:1600000000L));
        for(var r:rolling.values()){
            var f=r.now;
            if(!mc().world.getRegistryKey().getValue().toString().equals(f.dim()))continue;
            float t=Math.min(1,(now-r.stamp)/50000000f);
            for(int i=0;i<f.poses().length;i++){
                var p=f.poses()[i];var prev=r.old.poses()[i];
                double x=prev.x()+(p.x()-prev.x())*t-eye.x,y=prev.y()+(p.y()-prev.y())*t-eye.y,z=prev.z()+(p.z()-prev.z())*t-eye.z;
                double d=x*x+y*y+z*z;if(d>prefs.distance*prefs.distance)continue;
                Quaternionf q=rot(prev).slerp(rot(p),t);
                Face[] faces=MODELS.get(f.sides()==100?10:f.sides());
                if(p.contact()){
                    float low=0;
                    for(var face:faces)for(var v:face.corners())low=Math.min(low,q.transform(v,new Vector3f()).y);
                    y-=R*(1+low);
                }
                int color=f.sides()==100&&i%2==1?Desk.gold:Die.color(f.sides());
                ms.push();ms.translate(x,y,z);ms.multiply(q);ms.scale((float)R,(float)R,(float)R);
                solid(ctx,faces,f.sides(),i%2,color,prefs.detail>0&&d<144);ms.pop();
                if(i==0&&f.result()>0){
                    ms.push();ms.translate(x,y+.56,z);ms.multiply(ctx.camera().getRotation());ms.scale(.026f,-.026f,.026f);
                    String text=f.name()+"  d"+f.sides()+" = "+f.result();
                    mc().textRenderer.draw(text,-mc().textRenderer.getWidth(text)/2f,0,0xff000000|color,true,ms.peek().getPositionMatrix(),ctx.consumers(),TextRenderer.TextLayerType.NORMAL,0,15728880);
                    ms.pop();
                }
            }
        }
    }
}
