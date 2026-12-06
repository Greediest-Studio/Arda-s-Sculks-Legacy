package sculk.of.ixra.content;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import sculk.of.ixra.SculksOfArdaMod;
import sculk.of.ixra.compat.FfdCompatibility;

import java.util.LinkedHashMap;
import java.util.Map;

/** Resolve modern structure item components against this world's Forge IDs. */
@Mod.EventBusSubscriber(modid = SculksOfArdaMod.MODID)
public final class LegacyStructureItems {
    private static final String ORIGINAL = "ArdasSculksOriginalComponents";
    private static final String SENSOR_PHASE_TICKS = "ArdasSculksInitialSensorPhaseTicks";
    private LegacyStructureItems() {}

    public static boolean migrate(ItemStack stack) {
        if (stack.isEmpty() || !stack.hasTagCompound() || !stack.getTagCompound().hasKey(ORIGINAL, 10)) return false;
        NBTTagCompound tag = stack.getTagCompound();
        NBTTagCompound components = tag.getCompoundTag(ORIGINAL);
        boolean changed = false;
        for (String kind : new String[] {"minecraft:stored_enchantments", "minecraft:enchantments"}) {
            if (!components.hasKey(kind, 10)) continue;
            NBTTagCompound levels = components.getCompoundTag(kind).getCompoundTag("levels");
            Map<Enchantment, Integer> enchantments = new LinkedHashMap<>(EnchantmentHelper.getEnchantments(stack));
            for (String name : levels.getKeySet()) {
                Enchantment enchantment = FfdCompatibility.resolveEnchantment(name);
                if (enchantment == null) {
                    // A missing enchantment changes the promised reward. Remove
                    // the whole source stack rather than creating a plain book.
                    stack.setCount(0);
                    return true;
                }
                enchantments.put(enchantment, levels.getInteger(name));
            }
            EnchantmentHelper.setEnchantments(enchantments, stack);
            components.removeTag(kind);
            changed = true;
        }
        if (components.hasKey("minecraft:potion_contents", 10)) {
            NBTTagCompound potion = components.getCompoundTag("minecraft:potion_contents");
            if (potion.hasKey("potion", 8)) tag.setString("Potion", potion.getString("potion"));
            if (potion.hasKey("custom_color", 3)) tag.setInteger("CustomPotionColor", potion.getInteger("custom_color"));
            components.removeTag("minecraft:potion_contents");
            changed = true;
        }
        if (components.isEmpty()) tag.removeTag(ORIGINAL);
        return changed;
    }

    private static boolean inventory(IInventory inventory) {
        boolean changed = false;
        for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (migrate(stack)) { inventory.setInventorySlotContents(slot, stack); changed = true; }
        }
        return changed;
    }

    /** Structure templates store durations; FFD's tile stores an absolute time. */
    public static boolean restoreSensorPhase(TileEntity tile) {
        if (tile == null || tile.getWorld() == null
                || !tile.getClass().getName().equals("xy177.farmersfuturedelight.common.tile.TileEntitySculkSensor")
                || !tile.getTileData().hasKey(SENSOR_PHASE_TICKS, 3)) return false;
        int remaining = tile.getTileData().getInteger(SENSOR_PHASE_TICKS);
        if (remaining < 1 || remaining > 30) throw new IllegalStateException("Invalid source sculk sensor phase duration " + remaining);
        tile.getTileData().removeTag(SENSOR_PHASE_TICKS);
        NBTTagCompound data = tile.writeToNBT(new NBTTagCompound());
        data.setLong("PhaseEnd", tile.getWorld().getTotalWorldTime() + remaining);
        tile.readFromNBT(data);
        tile.markDirty();
        return true;
    }

    @SubscribeEvent(priority = net.minecraftforge.fml.common.eventhandler.EventPriority.HIGHEST)
    public static void sensorPhases(TickEvent.WorldTickEvent event) {
        if (event.world.isRemote || event.phase != TickEvent.Phase.START) return;
        for (TileEntity tile : LoadedTileEntities.snapshot(event.world))
            if (LoadedTileEntities.isAttached(event.world, tile)) restoreSensorPhase(tile);
    }

    @SubscribeEvent public static void generatedItems(TickEvent.WorldTickEvent event) {
        if (event.world.isRemote || event.phase != TickEvent.Phase.END || event.world.getTotalWorldTime() % 20 != 0) return;
        for (TileEntity tile : LoadedTileEntities.snapshot(event.world))
            if (LoadedTileEntities.isAttached(event.world, tile)) migrateTile(tile);
    }

    private static void migrateTile(TileEntity tile) {
        if (tile == null) return;
        if (tile instanceof IInventory) {
            if (inventory((IInventory) tile)) tile.markDirty();
        } else if (tile.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null)) {
            IItemHandler handler = tile.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
            if (!(handler instanceof IItemHandlerModifiable)) return;
            boolean changed = false;
            for (int slot = 0; slot < handler.getSlots(); slot++) {
                ItemStack stack = handler.getStackInSlot(slot).copy();
                if (migrate(stack)) { ((IItemHandlerModifiable) handler).setStackInSlot(slot, stack); changed = true; }
            }
            if (changed) tile.markDirty();
        }
    }

    @SubscribeEvent(priority = net.minecraftforge.fml.common.eventhandler.EventPriority.HIGHEST)
    public static void beforeContainerOpens(PlayerInteractEvent.RightClickBlock event) {
        if (event.getWorld().isRemote) return;
        migrateTile(event.getWorld().getTileEntity(event.getPos()));
        inventory(event.getEntityPlayer().inventory);
    }

    @SubscribeEvent public static void carriedItems(TickEvent.PlayerTickEvent event) {
        if (event.player.world.isRemote || event.phase != TickEvent.Phase.END || event.player.ticksExisted % 20 != 0) return;
        inventory(event.player.inventory);
        inventory(event.player.getInventoryEnderChest());
    }

    @SubscribeEvent public static void droppedItems(EntityJoinWorldEvent event) {
        if (!event.getWorld().isRemote && event.getEntity() instanceof EntityItem)
            migrate(((EntityItem) event.getEntity()).getItem());
    }
}
