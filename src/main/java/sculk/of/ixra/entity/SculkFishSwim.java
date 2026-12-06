package sculk.of.ixra.entity;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.block.material.Material;
import net.minecraft.util.math.BlockPos;

/** Chooses water positions; land-wander goals in 1.12 reject these destinations. */
final class SculkFishSwim extends EntityAIBase {
    private final SculkFishEntity fish;
    private BlockPos destination;
    SculkFishSwim(SculkFishEntity fish){this.fish=fish;setMutexBits(1);}
    @Override public boolean shouldExecute(){
        if(!fish.isInWater()||fish.getRNG().nextInt(40)!=0)return false;
        for(int attempt=0;attempt<10;attempt++){
            BlockPos pos=new BlockPos(fish).add(fish.getRNG().nextInt(17)-8,fish.getRNG().nextInt(9)-4,fish.getRNG().nextInt(17)-8);
            if(fish.world.getBlockState(pos).getMaterial()==Material.WATER){destination=pos;return true;}
        }
        return false;
    }
    @Override public boolean shouldContinueExecuting(){return fish.isInWater()&&!fish.getNavigator().noPath();}
    @Override public void startExecuting(){fish.getNavigator().tryMoveToXYZ(destination.getX()+.5,destination.getY()+.5,destination.getZ()+.5,5.5);}
}
