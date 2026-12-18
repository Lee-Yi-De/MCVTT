package star;
import net.minecraft.block.*;
import net.minecraft.world.EmptyBlockView;
import net.minecraft.util.math.*;
import net.minecraft.util.shape.*;
import net.minecraft.util.function.BooleanBiFunction;
import java.util.*;
import static star.Adventure.Spot;

/** Real Minecraft block states, collision shapes and boxes in an isolated fixture. */
public final class MovementCheck implements Route.Grid {
    final Map<BlockPos,BlockState> blocks=new HashMap<>();
    final EmptyBlockView w=EmptyBlockView.INSTANCE;
    final Box size=new Box(-.3,0,-.3,.3,1.8,.3);
    public boolean stand(Spot s){
        BlockPos p=new BlockPos(s.x(),s.y()-1,s.z());
        return WalkGrid.support(blocks.getOrDefault(p,Blocks.AIR.getDefaultState()),w,p);
    }
    public boolean sweep(Spot a,Spot b){
        var shape=VoxelShapes.cuboid(WalkGrid.swept(size,Vec3d.ZERO,a,b));
        for(var entry:blocks.entrySet()){
            var pos=entry.getKey();
            var solid=entry.getValue().getCollisionShape(w,pos).offset(pos.getX(),pos.getY(),pos.getZ());
            if(VoxelShapes.matchesAnywhere(shape,solid,BooleanBiFunction.AND))return false;
        }
        return true;
    }
    static void require(boolean result){if(!result)throw new AssertionError("MC collision check");}
    public static void run(){
        var grid=new MovementCheck();
        require(Survival.cell("world",new Vec3d(-.01,64.9,-16.01)).equals(new Spot("world",-1,64,-17)));
        require(Survival.cell("world",new Vec3d(0,64,-16)).equals(new Spot("world",0,64,-16)));
        var o=new Spot("world",0,64,0);var east=o.offset(1,0,0);var top=east.offset(0,1,0);
        var stone=Blocks.STONE.getDefaultState();
        for(int x=-2;x<=4;x++)for(int z=-2;z<=2;z++)grid.blocks.put(new BlockPos(x,63,z),stone);
        require(grid.step(o,east,false));
        var step=new BlockPos(1,64,0);grid.blocks.put(step,stone);
        require(!grid.step(o,east,false)&&grid.step(o,top,false)&&grid.step(top,o,false));
        grid.blocks.put(step.up(),stone);
        require(!grid.step(o,top,false)&&!grid.step(o,east.offset(0,0,1),false));
        var path=Route.plan(List.of(o),o.offset(2,0,0),grid,false);
        require(path.size()>3&&!path.contains(east));
        grid.blocks.remove(step);grid.blocks.remove(step.up());grid.blocks.remove(step.down());
        require(!grid.step(o,east,false)&&grid.step(o,east,true));
        grid.blocks.put(step.down(),Blocks.OAK_SLAB.getDefaultState());
        require(!grid.stand(east));
        System.out.println("QA Minecraft voxel fixtures passed");
    }
}
