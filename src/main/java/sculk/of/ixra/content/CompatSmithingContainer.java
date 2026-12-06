package sculk.of.ixra.content;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import sculk.of.ixra.compat.CompatibilityWorkstations;
import xy177.farmersfuturedelight.common.inventory.ContainerSmithingTable;

/** FFD's three-input smithing transactions at its selected external workstation. */
public final class CompatSmithingContainer extends ContainerSmithingTable {
    private final World world;
    private final BlockPos position;

    public CompatSmithingContainer(InventoryPlayer inventory,World world,BlockPos position){
        super(inventory,world,position);
        this.world=world;this.position=position.toImmutable();
    }

    @Override public boolean canInteractWith(EntityPlayer player){
        return player.world==world&&CompatibilityWorkstations.isSelectedExternalSmithingTable(world,position)
                &&player.getDistanceSq(position.getX()+.5D,position.getY()+.5D,position.getZ()+.5D)<=64D;
    }
}
