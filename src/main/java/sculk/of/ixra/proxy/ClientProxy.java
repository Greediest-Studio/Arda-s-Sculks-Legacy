package sculk.of.ixra.proxy;

import net.minecraft.block.*;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.block.statemap.StateMap;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.*;
import sculk.of.ixra.SculksOfArdaMod;
import sculk.of.ixra.client.LegacyMachineScreen;
import sculk.of.ixra.client.entity.LegacyChestRenderer;
import sculk.of.ixra.client.gui.LegacyBookScreen;
import sculk.of.ixra.combat.LegacyCombat;
import sculk.of.ixra.content.*;
import sculk.of.ixra.entity.LegacyEntities;

import java.util.*;

@SideOnly(Side.CLIENT)
@Mod.EventBusSubscriber(modid = SculksOfArdaMod.MODID, value = Side.CLIENT)
public final class ClientProxy extends CommonProxy {
    @Override public void preInit() { LegacyEntities.registerRenderers(); LegacyCombat.registerClient(); }
    @Override public void init() { LegacyChestRenderer.register();
        sculk.core.client.CoreSky.register(new net.minecraft.util.ResourceLocation("sculks_of_arda", "sky"), world -> {
            net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.getMinecraft();
            if (client.getRenderViewEntity() == null) return false;
            net.minecraft.util.ResourceLocation biome = world.getBiome(new BlockPos(client.getRenderViewEntity())).getRegistryName();
            return biome != null && biome.getNamespace().equals("sculks_of_arda");
        }, sculk.of.ixra.world.SculkSkyRenderer.INSTANCE); }
    @Override public void configurationError(String message) { throw new sculk.of.ixra.client.CompatibilityLoadingError(message); }
    @Override public Object gui(int id, EntityPlayer p, World w, int x, int y, int z) {
        if (id == 1) return new LegacyBookScreen();
        if (id == sculk.of.ixra.compat.CompatibilityWorkstations.GUI_SMITHING) {
            xy177.farmersfuturedelight.client.GuiSmithingTable screen = new xy177.farmersfuturedelight.client.GuiSmithingTable(p.inventory, w, new BlockPos(x, y, z));
            screen.inventorySlots = new CompatSmithingContainer(p.inventory, w, new BlockPos(x, y, z));
            return screen;
        }
        TileEntity tile = w.getTileEntity(new BlockPos(x, y, z));
        return tile instanceof LegacyMachines.InventoryTile ? new LegacyMachineScreen(new LegacyMachines.MachineContainer(p.inventory, (LegacyMachines.InventoryTile) tile)) : null;
    }
    @SubscribeEvent public static void models(ModelRegistryEvent event) {
        for (Map.Entry<String, Item> entry : LegacyContent.ITEMS.entrySet())
            ModelLoader.setCustomModelResourceLocation(entry.getValue(), 0, new ModelResourceLocation(entry.getValue().getRegistryName(), "inventory"));
        for (Block b : LegacyContent.BLOCKS.values()) {
            if (b instanceof LegacyBlocks.Button) {
                ModelLoader.setCustomStateMapper(b, block -> {
                    Map<IBlockState, ModelResourceLocation> result = new HashMap<>();
                    for (IBlockState s : block.getBlockState().getValidStates()) {
                        EnumFacing facing = s.getValue(BlockButton.FACING);
                        String face = facing == EnumFacing.UP ? "floor" : facing == EnumFacing.DOWN ? "ceiling" : "wall";
                        result.put(s, new ModelResourceLocation(block.getRegistryName(), "face=" + face + ",facing=" + (facing.getAxis().isVertical() ? "north" : facing.getName()) + ",powered=" + s.getValue(BlockButton.POWERED)));
                    }
                    return result;
                });
            } else {
                List<IProperty<?>> ignored = new ArrayList<>();
                for (IProperty<?> property : b.getDefaultState().getPropertyKeys()) if (property.getName().equals("waterlogged")) ignored.add(property);
                if (b instanceof LegacyBlocks.Leaves) { ignored.add(BlockLeaves.CHECK_DECAY); ignored.add(BlockLeaves.DECAYABLE); }
                if (b instanceof LegacyBlocks.DoublePlant) { ignored.add(BlockDoublePlant.VARIANT); ignored.add(BlockDoublePlant.FACING); }
                if (b instanceof BlockWall) ignored.add(BlockWall.VARIANT);
                if (!ignored.isEmpty()) ModelLoader.setCustomStateMapper(b, new StateMap.Builder().ignore(ignored.toArray(new IProperty<?>[0])).build());
            }
        }
    }
}
