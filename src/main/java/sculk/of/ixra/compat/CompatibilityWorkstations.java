package sculk.of.ixra.compat;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import sculk.of.ixra.SculksOfArdaMod;
import xy177.farmersfuturedelight.common.FFDConfig;
import xy177.farmersfuturedelight.common.registry.FFDBlocks;

/** Keep AUTO's chosen table block while using the FFD three-input smithing menu. */
@Mod.EventBusSubscriber(modid=SculksOfArdaMod.MODID)
public final class CompatibilityWorkstations {
    public static final int GUI_SMITHING=2;
    private CompatibilityWorkstations(){ }

    public static boolean isSelectedExternalSmithingTable(World world,BlockPos position){
        if(FFDConfig.smithingTableMode!=FFDConfig.FeatureMode.AUTO||!world.isBlockLoaded(position))return false;
        IBlockState effective=FfdCompatibility.effectiveState("farmers_future_delight:smithing_table");
        if(effective==null)return false;
        Block selected=effective.getBlock();
        return selected!=Blocks.AIR&&selected!=FFDBlocks.SMITHING_TABLE
                &&selected.getRegistryName()!=null&&!selected.getRegistryName().getNamespace().equals(FfdCompatibility.FFD)
                &&world.getBlockState(position).getBlock()==selected;
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void use(PlayerInteractEvent.RightClickBlock event){
        if(event.getUseBlock()==Event.Result.DENY||!isSelectedExternalSmithingTable(event.getWorld(),event.getPos()))return;
        EntityPlayer player=event.getEntityPlayer();
        // Preserve vanilla's shift-place/item interaction on the same table.
        boolean bypass=player.getHeldItemMainhand().doesSneakBypassUse(event.getWorld(),event.getPos(),player)
                &&player.getHeldItemOffhand().doesSneakBypassUse(event.getWorld(),event.getPos(),player);
        boolean anyHeld=!player.getHeldItemMainhand().isEmpty()||!player.getHeldItemOffhand().isEmpty();
        if(player.isSneaking()&&anyHeld&&!bypass&&event.getUseBlock()!=Event.Result.ALLOW)return;
        // Cancel both hands so the provider's two-input activation never follows
        // a successful open; only main hand sends an open request.
        event.setUseBlock(Event.Result.DENY);event.setUseItem(Event.Result.DENY);
        event.setCancellationResult(EnumActionResult.SUCCESS);event.setCanceled(true);
        if(event.getHand()!=EnumHand.MAIN_HAND)return;
        FutureMcSmithingBridge.refresh();
        if(!event.getWorld().isRemote)player.openGui(SculksOfArdaMod.INSTANCE,GUI_SMITHING,event.getWorld(),
                event.getPos().getX(),event.getPos().getY(),event.getPos().getZ());
    }
}
