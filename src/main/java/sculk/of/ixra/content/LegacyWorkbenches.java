package sculk.of.ixra.content;

import net.minecraft.block.BlockWorkbench;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ContainerWorkbench;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** The original custom tables deliberately override the vanilla table identity check. */
public final class LegacyWorkbenches {
    private LegacyWorkbenches() {}
    public static ContainerWorkbench container(InventoryPlayer inventory, World level, BlockPos at) {
        return new ContainerWorkbench(inventory, level, at) {
            @Override public boolean canInteractWith(EntityPlayer player) { return true; }
        };
    }
    public static BlockWorkbench.InterfaceCraftingTable provider(World level, BlockPos at) {
        return new BlockWorkbench.InterfaceCraftingTable(level, at) {
            @Override public Container createContainer(InventoryPlayer inventory, EntityPlayer player) { return container(inventory, level, at); }
        };
    }
}
