package star;
import java.util.*;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.*;
import static star.Adventure.Spot;

/** One planning pass only. Do not retain world checks across ticks. */
final class WalkGrid implements Route.Grid {
    private final Entity actor;
    private final Map<Spot,Boolean> ground=new HashMap<>();
    WalkGrid(Entity e){actor=e;}
    static Vec3d center(Spot s){return new Vec3d(s.x()+.5,s.y(),s.z()+.5);}
    static Box swept(Box bounds,Vec3d actual,Spot from,Spot to){
        Vec3d origin=center(from);
        return bounds.offset(origin.subtract(actual)).stretch(center(to).subtract(origin));
    }
    static boolean support(net.minecraft.block.BlockState state,net.minecraft.world.BlockView w,BlockPos floor){
        return state.isSideSolidFullSquare(w,floor,Direction.UP);
    }
    public boolean stand(Spot pos){
        return ground.computeIfAbsent(pos,s->{
            var w=actor.getWorld();
            var floor=new BlockPos(s.x(),s.y()-1,s.z());
            return !w.isOutOfHeightLimit(floor)&&w.isChunkLoaded(floor)&&w.getWorldBorder().contains(floor)
                &&support(w.getBlockState(floor),w,floor);
        });
    }
    public boolean sweep(Spot from,Spot to){
        var w=actor.getWorld();
        Box box=swept(actor.getBoundingBox(),actor.getPos(),from,to);
        if(box.minY<w.getBottomY()||box.maxY>w.getTopY())return false;
        // Check the entire footprint before querying blocks at a chunk boundary.
        for(double x:new double[]{box.minX,box.maxX-1e-7})for(double z:new double[]{box.minZ,box.maxZ-1e-7}){
            BlockPos corner=BlockPos.ofFloored(x,box.minY,z);
            if(!w.isChunkLoaded(corner)||!w.getWorldBorder().contains(corner))return false;
        }
        return w.isSpaceEmpty(actor,box);
    }
}
