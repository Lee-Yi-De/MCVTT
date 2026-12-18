package star;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.*;
import net.minecraft.util.math.*;
import net.minecraft.util.hit.*;
import java.util.*;
import static java.lang.Math.*;
import static star.Table.*;
import static star.Adventure.*;
import static star.Client.*;

/** Pick an actual block surface, or a nearby role hit by the view ray. */
final class Aim {
    final String actor;final int index;final Intent intent;
    Spot center,fixed;List<String> picked=List.of();String reason="";
    Aim(Actor a,int i,int ignored,int level){actor=a.id;index=i;intent=new Intent(view,actor,List.of());}
    boolean active(){return view!=null&&intent.current(view)&&view.can(view.get(actor))&&!view.busy&&near.spots().containsKey(actor);}
    void update(){
        Actor a=view.get(actor);Action f=a.actions.get(index);var p=mc().player;
        Spot origin=near.spots().get(actor);
        if(fixed!=null){center=fixed;evaluate(f,origin);return;}
        HitResult hit=p.raycast(150,1f,false);
        Vec3d eye=p.getEyePos(),dir=p.getRotationVec(1f);
        double far=eye.distanceTo(hit.getPos());
        center=null;
        if(hit.getType()==HitResult.Type.BLOCK){
            BlockHitResult block=(BlockHitResult)hit;
            var pos=block.getBlockPos().offset(block.getSide());
            center=new Spot(origin.dim(),pos.getX(),pos.getY(),pos.getZ());
        }
        for(var e:near.spots().entrySet()){
            Spot c=e.getValue();if(!view.target(actor,e.getKey())||e.getKey().equals(actor)||view.order.contains(e.getKey())!=view.order.contains(actor))continue;
            Actor b=view.get(e.getKey());if(b==null)continue;
            double r=max(.48,.4*factor(b.stature));
            var box=new Box(c.x()+.5-r,c.y(),c.z()+.5-r,c.x()+.5+r,c.y()+1.9*factor(b.stature),c.z()+.5+r);
            var pick=box.raycast(eye,eye.add(dir.multiply(far)));
            if(pick.isPresent()){far=eye.distanceTo(pick.get());center=c;}
        }
        if(p.isSneaking())center=origin;
        if(center==null){picked=List.of();reason="對準地面或角色";return;}
        evaluate(f,origin);
    }
    void evaluate(Action f,Spot origin){
        picked=participants(near.spots(),actor,f,center,view.order).stream().filter(k->view.target(actor,k)).toList();
        double d=origin.distance(center);
        reason=(f.shape==2||f.shape==3)?d==0?"請指定方向":d>160?"超出射程":"":d>f.range?"超出射程":"";
        if(reason.isEmpty()&&picked.isEmpty())reason="範圍內沒有角色";
        if(reason.isEmpty()&&f.shape==0&&picked.size()>1)reason="目標重疊，按確認選擇一名";
    }
    void wire(WorldRenderContext ctx,Spot p,double h,int color,double r){
        Vec3d eye=ctx.camera().getPos();
        double x=p.x()+.5-eye.x,y=p.y()+.04-eye.y,z=p.z()+.5-eye.z;
        WorldRenderer.drawBox(ctx.matrixStack(),ctx.consumers().getBuffer(RenderLayer.getLines()),x-r,y,z-r,x+r,y+h,z+r,
            ((color>>16)&255)/255f,((color>>8)&255)/255f,(color&255)/255f,.94f);
    }
    void draw(WorldRenderContext ctx){
        if(!active())return;
        update();if(center==null)return;
        Actor a=view.get(actor);Action f=a.actions.get(index);
        wire(ctx,center,.18,reason.isEmpty()?Desk.gold:Desk.rose,.49);
        if(f.shape>0&&f.shape<5&&prefs.detail>0){
            Spot from=near.spots().get(actor);
            boolean directed=f.shape==2||f.shape==3;
            int n=directed?f.size*2:f.size;
            int dx=center.x()-from.x(),dz=center.z()-from.z();
            // Draw boundary samples, including pitched cones and lines.
            if(directed){
                Vec3d dir=new Vec3d(dx,center.y()-from.y(),dz).normalize(),normal=new Vec3d(-dir.z,0,dir.x).normalize();
                if(normal.lengthSquared()==0)normal=new Vec3d(1,0,0);
                for(int i=1;i<=f.size;i++)for(int side:new int[]{-1,1}){
                    var t=dir.multiply(i).add(normal.multiply(side*(f.shape==2?i*.5:0)));
                    wire(ctx,from.offset((int)round(t.x),(int)round(t.y),(int)round(t.z)),.05,Desk.gold,.41);
                }
            }else for(int i=-n;i<=n;i++){
                int edge=f.shape==4?n:(int)sqrt(n*n-i*i);
                for(int k:new int[]{-edge,edge}){
                    wire(ctx,center.offset(i,0,k),.04,Desk.gold,.40);
                    wire(ctx,center.offset(k,0,i),.04,Desk.gold,.40);
                }
            }
        }
        for(String id:picked){Actor b=view.get(id);if(b!=null)wire(ctx,near.spots().get(id),1.9*factor(b.stature),b.team==a.team?Desk.sea:Desk.rose,.51);}
    }
    void hud(DrawContext g){
        if(!active()||mc().currentScreen!=null)return;
        Actor a=view.get(actor);Action f=a.actions.get(index);int w=g.getScaledWindowWidth();
        var font=mc().textRenderer;
        g.fill(w/2-136,6,w/2+136,47,0xd0191420);
        String title=f.name+" · "+SHAPES[f.shape]+"  "+(center==null?"":round(near.spots().get(actor).distance(center)*5)+" 呎")+"  "+picked.size()+" 名";
        g.drawCenteredTextWithShadow(font,font.trimToWidth(title,260),w/2,11,Desk.gold);
        g.drawCenteredTextWithShadow(font,aimKey.getBoundKeyLocalizedText().getString()+" 確認   "+quickKey.getBoundKeyLocalizedText().getString()+" 微調   蹲下選自己   "+open.getBoundKeyLocalizedText().getString()+" 取消",w/2,23,Desk.ink);
        String names=String.join("、",picked.stream().map(view::get).filter(Objects::nonNull).map(Actor::title).toList());
        g.drawCenteredTextWithShadow(font,font.trimToWidth(reason.isEmpty()?names:reason,258),w/2,35,reason.isEmpty()?Desk.sea:Desk.rose);
    }
    void adjust(){
        if(!active()){aim=null;return;}
        update();aim=null;mc().setScreen(new AimPanel(this));
    }
    void lock(){
        if(!active()){aim=null;return;}
        update();if(picked.size()>1&&view.get(actor).actions.get(index).shape==0){adjust();return;}if(!reason.isEmpty()){tell(reason);return;}
        aim=null;RollDialog.cast(actor,index,center,picked);
    }
}
