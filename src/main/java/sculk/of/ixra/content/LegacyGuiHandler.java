package sculk.of.ixra.content;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.network.IGuiHandler;
import sculk.of.ixra.SculksOfArdaMod;

public final class LegacyGuiHandler implements IGuiHandler {
    @Override public Object getServerGuiElement(int id, EntityPlayer p, World w, int x, int y, int z) {
        if (id == sculk.of.ixra.compat.CompatibilityWorkstations.GUI_SMITHING)
            return new CompatSmithingContainer(p.inventory, w, new BlockPos(x, y, z));
        if (id != 0) return null;
        TileEntity tile = w.getTileEntity(new BlockPos(x, y, z));
        return tile instanceof LegacyMachines.InventoryTile ? new LegacyMachines.MachineContainer(p.inventory, (LegacyMachines.InventoryTile) tile) : null;
    }
    @Override public Object getClientGuiElement(int id, EntityPlayer p, World w, int x, int y, int z) { return SculksOfArdaMod.PROXY.gui(id, p, w, x, y, z); }
}
