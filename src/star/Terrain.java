package star;

import java.util.*;
import static java.lang.Math.*;
import static star.Table.*;

/** Fog and impassable cells are independent layers on a 201 by 201 board.
 * The storage form is compact. Bitsets are decoded once per view, not per frame.
 */
final class Terrain {
    static final int R=100,N=201;
    String wall="",fog="";
    transient BitSet walls,clouds;
    static boolean valid(int x,int z){return x>=-R&&x<=R&&z>=-R&&z<=R;}
    static int cell(int x,int z){return (z+R)*N+x+R;}
    static String encode(BitSet a){return Base64.getEncoder().encodeToString(a.toByteArray());}
    BitSet walls(){if(walls==null)walls=BitSet.valueOf(Base64.getDecoder().decode(wall));return walls;}
    BitSet clouds(){if(clouds==null)clouds=BitSet.valueOf(Base64.getDecoder().decode(fog));return clouds;}
    boolean blocked(int x,int z){return !valid(x,z)||walls().get(cell(x,z));}
    boolean dark(int x,int z){return !valid(x,z)||clouds().get(cell(x,z));}
    boolean sealed(int x,int z){return blocked(x,z)||dark(x,z);}
    Terrain playerCopy(){
        Terrain t=new Terrain();t.fog=fog;
        BitSet visible=(BitSet)walls().clone();visible.andNot(clouds());t.wall=encode(visible);return t;
    }
    void paint(int tool,int x,int z,int u,int v){
        check(valid(x,z)&&valid(u,v)&&tool>=0&&tool<=3,"筆刷超出棋盤");
        BitSet b=(tool<2)?walls():clouds();
        for(int row=min(z,v);row<=max(z,v);row++)b.set(cell(min(x,u),row),cell(max(x,u),row)+1,tool%2==0);
        wall=encode(walls());fog=encode(clouds());
    }
    // Grid traversal using exact integer cross-products, symmetric in both directions.
    boolean clear(int x,int z,int tx,int tz){
        if(sealed(x,z)||sealed(tx,tz))return false;
        if(wall.isEmpty()&&fog.isEmpty())return true;
        int dx=abs(tx-x),dz=abs(tz-z),sx=Integer.signum(tx-x),sz=Integer.signum(tz-z),i=0,j=0;
        while(x!=tx||z!=tz){
            int diff=(1+2*i)*dz-(1+2*j)*dx;
            if(diff==0&&sealed(x+sx,z)&&sealed(x,z+sz))return false;
            if(diff<=0){x+=sx;i++;}
            if(diff>=0){z+=sz;j++;}
            if(sealed(x,z))return false;
        }
        return true;
    }
    boolean aim(Actor a,Action f,int x,int z){
        if(f.shape==2||f.shape==3)return (a.x!=x||a.z!=z)&&!sealed(a.x,a.z);
        return clear(a.x,a.z,x,z);
    }
    boolean covers(Actor a,Action f,int x,int z,int u,int v){
        if(!inside(a,f,x,z,u,v))return false;
        return f.shape==2||f.shape==3?clear(a.x,a.z,u,v):clear(x,z,u,v);
    }
    List<Actor> pick(Collection<Actor> all,Actor a,Action f,int x,int z){
        if(!aim(a,f,x,z))return List.of();
        return all.stream().filter(t->!t.hidden&&covers(a,f,x,z,t.x,t.z)).toList();
    }
}
