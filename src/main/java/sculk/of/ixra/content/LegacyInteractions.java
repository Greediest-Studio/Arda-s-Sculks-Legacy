package sculk.of.ixra.content;

import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.*;
import net.minecraft.util.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.*;
import sculk.of.ixra.SculksOfArdaMod;
import java.util.*;

/** Upstream global axe/shovel interactions apply to vanilla and addon tools alike. */
@Mod.EventBusSubscriber(modid = SculksOfArdaMod.MODID)
public final class LegacyInteractions {
    private static final Map<String, String> STRIPPED = new HashMap<>();
    static {
        STRIPPED.put("sculk_log_log", "stripped_sculk_log");
        STRIPPED.put("sculk_log_wood", "stripped_sculk_log_wood");
        for (String family : new String[]{"wisterya", "black_birch", "radioactive_balsa"}) {
            STRIPPED.put(family + "_log", "stripped_" + family + "_log");
            STRIPPED.put(family + "_wood", "stripped_" + family + "_wood");
        }
    }
    private LegacyInteractions() {}
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void use(PlayerInteractEvent.RightClickBlock event) {
        EntityPlayer player = event.getEntityPlayer(); ItemStack held = player.getHeldItem(event.getHand());
        if (held.isEmpty()) return;
        World world = event.getWorld(); BlockPos pos = event.getPos(); IBlockState state = world.getBlockState(pos);
        ResourceLocation id = state.getBlock().getRegistryName();
        if (id == null || !id.getNamespace().equals(SculksOfArdaMod.MODID)) return;
        Set<String> tools = held.getItem().getToolClasses(held); String target = null;
        if ((held.getItem() instanceof ItemAxe || tools.contains("axe")) && STRIPPED.containsKey(id.getPath())) target = STRIPPED.get(id.getPath());
        if ((held.getItem() instanceof ItemSpade || tools.contains("shovel")) && id.getPath().equals("sculk_grass_block")) target = "sculk_grass_path_block";
        if (target == null || !player.canPlayerEdit(pos, event.getFace() == null ? EnumFacing.UP : event.getFace(), held) || !world.isBlockModifiable(player, pos)) return;
        IBlockState next = LegacyContent.block(target).getDefaultState();
        for (IProperty<?> old : state.getPropertyKeys()) for (IProperty<?> replacement : next.getPropertyKeys())
            if (old.getName().equals(replacement.getName())) next = LegacyBlocks.Stateful.set(next, replacement, value(state, old));
        if (!world.isRemote) { world.setBlockState(pos, next, 3); if (!player.capabilities.isCreativeMode) held.damageItem(1, player); }
        event.setCancellationResult(EnumActionResult.SUCCESS); event.setCanceled(true);
    }
    private static <T extends Comparable<T>> String value(IBlockState state, IProperty<T> property) { return property.getName(state.getValue(property)); }
}
