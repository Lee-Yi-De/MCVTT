package star;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import java.util.*;
import java.util.random.RandomGenerator;
import static java.lang.Math.*;

/** Shared rigid orientations and face geometry. The result comes from the resting face. */
final class Tumble {
    static final double R=.275;
    record Face(Vector3f[] corners,Vector3f normal,Vector3f center){}
    static final Map<Integer,Face[]> MODELS=new HashMap<>();
    static {for(int n:new int[]{4,6,8,10,12,20})MODELS.put(n,build(n));}
    static Vector3f vec(double x,double y,double z){return new Vector3f((float)x,(float)y,(float)z);}
    static Face face(List<Vector3f> points){
        Vector3f center=new Vector3f();for(var v:points)center.add(v);center.div(points.size());
        var normal=new Vector3f(center).normalize();
        var u=new Vector3f(points.getFirst()).sub(center).normalize();var v=normal.cross(u,new Vector3f());
        var sorted=new ArrayList<>(points);
        sorted.sort(Comparator.comparingDouble(q->atan2(q.dot(v),q.dot(u))));
        return new Face(sorted.toArray(Vector3f[]::new),normal,center);
    }
    static Face[] build(int sides){
        ArrayList<Vector3f> verts=new ArrayList<>();
        if(sides==10){
            double h=(1-cos(PI/5))/(1+cos(PI/5));
            // The long and short diagonals of a pentagonal trapezohedron.
            for(int i=0;i<10;i++)verts.add(vec(.92*cos(i*PI/5),i%2==0?-h:h,.92*sin(i*PI/5)));
            Face[] faces=new Face[10];
            for(int i=0;i<10;i++){
                var vs=List.of(vec(0,i%2==0?1:-1,0),verts.get((i+9)%10),verts.get(i),verts.get((i+1)%10));
                var f=face(vs);var n=new Vector3f(vs.get(1)).sub(vs.getFirst()).cross(new Vector3f(vs.get(2)).sub(vs.getFirst())).normalize();
                if(n.dot(f.center)<0)n.negate();
                faces[i]=new Face(f.corners,n,f.center);
            }
            return faces;
        }
        for(int i:new int[]{-1,1})for(int j:new int[]{-1,1}){
            if(sides==4)verts.add(vec(i,j,i*j));
            if(sides==6)for(int k:new int[]{-1,1})verts.add(vec(i,j,k));
            if(sides==12||sides==20){
                double f=(1+sqrt(5))/2;
                verts.add(vec(i,j*f,0));verts.add(vec(j*f,0,i));verts.add(vec(0,i,j*f));
            }
        }
        if(sides==8)for(int i:new int[]{-1,1}){verts.add(vec(i,0,0));verts.add(vec(0,i,0));verts.add(vec(0,0,i));}
        verts.forEach(Vector3f::normalize);
        var list=new ArrayList<Face>();
        // Convex hull of the regular solids, including coplanar quadrilaterals.
        var used=new HashSet<List<Vector3f>>();
        for(int i=0;i<verts.size();i++)for(int j=0;j<i;j++)for(int k=0;k<j;k++){
            var a=verts.get(i);var n=new Vector3f(verts.get(j)).sub(a).cross(new Vector3f(verts.get(k)).sub(a)).normalize();
            if(n.dot(a)<0)n.negate();
            if(n.dot(a)<.01||verts.stream().anyMatch(v->n.dot(v)>n.dot(a)+.0001))continue;
            var group=verts.stream().filter(v->abs(n.dot(v)-n.dot(a))<.0001).toList();
            if(used.add(group))list.add(face(group));
        }
        if(sides==12){
            var dual=new ArrayList<Face>();
            for(var v:verts)dual.add(face(list.stream().filter(f->Arrays.asList(f.corners).contains(v)).map(Face::normal).toList()));
            list=dual;
        }
        if(list.size()!=sides)throw new IllegalStateException("invalid solid");
        return list.toArray(Face[]::new);
    }
    record Delta(double x,double y,double z){}
    interface Collider {Delta clip(double x,double y,double z,double dx,double dy,double dz);}
    static int percent(int tens,int ones){int v=(tens%10)*10+ones%10;return v==0?100:v;}
    static class Body{
        double x,y,z,vx,vy,vz;
        final int sides;
        final Quaternionf rot=new Quaternionf();
        final Vector3f axis=new Vector3f();
        int still,land,face;boolean bounced;
        Quaternionf goal;
        Body(int n,double x,double y,double z,double vx,double vy,double vz,RandomGenerator rng){
            sides=n;this.x=x;this.y=y;this.z=z;this.vx=vx;this.vy=vy;this.vz=vz;
            // Uniform starting orientation, independent of the throw direction.
            rot.set((float)rng.nextGaussian(),(float)rng.nextGaussian(),(float)rng.nextGaussian(),(float)rng.nextGaussian()).normalize();
            axis.set((float)rng.nextGaussian(),(float)rng.nextGaussian(),(float)rng.nextGaussian()).normalize();
        }
        boolean done(){return land>=6;}
        void align(){
            float best=-2;var up=new Vector3f(0,sides==4?-1:1,0);var dir=new Vector3f();
            Face[] model=MODELS.get(sides);
            for(int i=0;i<model.length;i++){
                float score=rot.transform(model[i].normal,new Vector3f()).dot(up);
                if(score>best){best=score;face=i+1;dir.set(model[i].normal);}
            }
            goal=new Quaternionf().rotationTo(rot.transform(dir),up).mul(rot).normalize();
        }
        void step(Collider clip){
            bounced=false;
            if(done())return;
            if(goal!=null){rot.slerp(goal,1f/(6-land)).normalize();land++;return;}
            vy=max(-1.4,vy-.051);
            var d=clip.clip(x,y,z,vx,vy,vz);
            x+=d.x;y+=d.y;z+=d.z;
            boolean ground=d.y>vy+1e-7&&vy<0;
            if(abs(vx-d.x)>1e-6)vx*=-.52;
            if(abs(vz-d.z)>1e-6)vz*=-.52;
            if(abs(vy-d.y)>1e-6){bounced=abs(vy)>.118;vy=bounced?-vy*.46:0;}
            double speed=hypot(d.x,d.z);
            if(ground){
                if(speed>1e-6)rot.premul(new Quaternionf().rotationAxis((float)(speed/R),(float)(d.z/speed),0,(float)(-d.x/speed))).normalize();
                double factor=bounced?.86:.893;vx*=factor;vz*=factor;
            }else{
                rot.rotateAxis(.47f,axis).normalize();vx*=.992;vz*=.992;
            }
            if(ground&&speed<.009&&abs(vy)<.001){if(++still==3)align();}else still=0;
        }
    }
}
