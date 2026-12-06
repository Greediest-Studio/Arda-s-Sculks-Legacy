package sculk.of.ixra.content;

import com.google.gson.*;
import net.minecraft.block.*;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.*;
import net.minecraft.init.*;
import net.minecraft.inventory.*;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.*;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.util.text.*;
import net.minecraft.world.*;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraftforge.items.*;
import net.minecraftforge.items.wrapper.*;
import sculk.of.ixra.SculksOfArdaMod;
import sculk.of.ixra.compat.FfdCompatibility;

import javax.annotation.Nullable;
import java.util.*;

public final class LegacyMachines {
    public static final JsonObject LAYOUTS = LegacyContent.read("machines.json").getAsJsonObject();
    private LegacyMachines() {}
    public static void register() {
        GameRegistry.registerTileEntity(AlloyTile.class, LegacyContent.id("advanced_furnace"));
        GameRegistry.registerTileEntity(AlloyOnTile.class, LegacyContent.id("advanced_furnace_on"));
        GameRegistry.registerTileEntity(CrafterTile.class, LegacyContent.id("deepslate_dispenser"));
        GameRegistry.registerTileEntity(ChestTile.class, LegacyContent.id("sculk_chest"));
    }
    public static class MachineBlock extends LegacyBlocks.Stateful {
        public MachineBlock(JsonObject d) { super(d); }
        @Override public boolean hasTileEntity(IBlockState state) { return true; }
        @Override public TileEntity createTileEntity(World world, IBlockState state) { return name.equals("deepslate_dispenser") ? new CrafterTile() : name.equals("advanced_furnace_on") ? new AlloyOnTile() : new AlloyTile(); }
        @Override public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing face, float x, float y, float z) {
            if (!world.isRemote) player.openGui(SculksOfArdaMod.INSTANCE, 0, world, pos.getX(), pos.getY(), pos.getZ()); return true;
        }
        @Override public void breakBlock(World world, BlockPos pos, IBlockState state) { dropInventory(world, pos); super.breakBlock(world, pos, state); }
        @Override public boolean hasComparatorInputOverride(IBlockState state) { return true; }
        @Override public int getComparatorInputOverride(IBlockState state, World w, BlockPos p) { TileEntity tile = w.getTileEntity(p); return tile instanceof IInventory ? Container.calcRedstoneFromInventory((IInventory) tile) : 0; }
        @Override public int getLightValue(IBlockState s, IBlockAccess w, BlockPos p) {
            for (net.minecraft.block.properties.IProperty<?> property : s.getPropertyKeys())
                if (property.getName().equals("blockstate") && s.getValue(property).equals(1)) return 4;
            TileEntity tile = w.getTileEntity(p); return tile instanceof AlloyTile && ((AlloyTile) tile).burn > 0 ? 4 : super.getLightValue(s, w, p);
        }
    }
    public static class Chest extends BlockChest {
        public Chest() { super(BlockChest.Type.BASIC); }
        @Override public TileEntity createNewTileEntity(World world, int meta) { return new ChestTile(); }
        @Override public boolean canPlaceBlockAt(World w, BlockPos p) { return true; }
        @Override public void onBlockAdded(World w, BlockPos p, IBlockState s) {}
        @Override public void neighborChanged(IBlockState s, World w, BlockPos p, Block b, BlockPos from) {}
        @Override public IBlockState checkForSurroundingChests(World w, BlockPos p, IBlockState s) { return s; }
        @Override public boolean onBlockActivated(World w, BlockPos p, IBlockState s, EntityPlayer player, EnumHand h, EnumFacing f, float x, float y, float z) {
            if (w.getBlockState(p.up()).isNormalCube()) return true;
            if (!w.isRemote) player.openGui(SculksOfArdaMod.INSTANCE, 0, w, p.getX(), p.getY(), p.getZ()); return true;
        }
        @Override public void breakBlock(World w, BlockPos p, IBlockState s) { dropInventory(w, p); w.removeTileEntity(p); }
        @Override public boolean eventReceived(IBlockState s, World w, BlockPos p, int id, int param) { TileEntity tile = w.getTileEntity(p); return tile != null && tile.receiveClientEvent(id, param); }
        @Override public int getComparatorInputOverride(IBlockState s, World w, BlockPos p) { TileEntity t = w.getTileEntity(p); return t instanceof IInventory ? Container.calcRedstoneFromInventory((IInventory) t) : 0; }
        @Override public boolean canProvidePower(IBlockState s) { return false; }
    }
    private static void dropInventory(World world, BlockPos pos) { TileEntity tile = world.getTileEntity(pos); if (tile instanceof IInventory) InventoryHelper.dropInventoryItems(world, pos, (IInventory) tile); world.updateComparatorOutputLevel(pos, world.getBlockState(pos).getBlock()); }

    public abstract static class InventoryTile extends TileEntity implements ISidedInventory, ITickable {
        protected NonNullList<ItemStack> stacks;
        public int progress, burn, maxBurn;
        protected InventoryTile(int size) { stacks = NonNullList.withSize(size, ItemStack.EMPTY); }
        public abstract String layout();
        public JsonObject layoutData() { return LAYOUTS.getAsJsonObject(layout()); }
        @Override public int getSizeInventory() { return stacks.size(); }
        @Override public boolean isEmpty() { for (ItemStack s : stacks) if (!s.isEmpty()) return false; return true; }
        @Override public ItemStack getStackInSlot(int i) { return stacks.get(i); }
        @Override public ItemStack decrStackSize(int i, int count) { ItemStack s = ItemStackHelper.getAndSplit(stacks, i, count); if (!s.isEmpty()) markDirty(); return s; }
        @Override public ItemStack removeStackFromSlot(int i) { ItemStack s = ItemStackHelper.getAndRemove(stacks, i); markDirty(); return s; }
        @Override public void setInventorySlotContents(int i, ItemStack s) { stacks.set(i, s); if (!s.isEmpty() && s.getCount() > getInventoryStackLimit()) s.setCount(getInventoryStackLimit()); markDirty(); }
        @Override public int getInventoryStackLimit() { return 64; }
        @Override public boolean isUsableByPlayer(EntityPlayer p) { return world.getTileEntity(pos) == this && p.getDistanceSq(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5) <= 64; }
        @Override public void openInventory(EntityPlayer p) {}
        @Override public void closeInventory(EntityPlayer p) {}
        @Override public boolean isItemValidForSlot(int i, ItemStack s) { return !(this instanceof AlloyTile) || i < 4; }
        @Override public int getField(int i) { return i == 0 ? progress : i == 1 ? burn : maxBurn; }
        @Override public void setField(int i, int v) { if (i == 0) progress = v; else if (i == 1) burn = v; else maxBurn = v; }
        @Override public int getFieldCount() { return 3; }
        @Override public void clear() { stacks.clear(); markDirty(); }
        @Override public String getName() { return "tile.sculks_of_arda." + (this instanceof AlloyTile ? "advanced_furnace" : this instanceof CrafterTile ? "deepslate_dispenser" : "sculk_chest") + ".name"; }
        @Override public boolean hasCustomName() { return false; }
        @Override public ITextComponent getDisplayName() { return new TextComponentTranslation(getName()); }
        @Override public int[] getSlotsForFace(EnumFacing side) { if (this instanceof AlloyTile) return side == EnumFacing.DOWN ? new int[]{4, 5} : side == EnumFacing.UP ? new int[]{0, 1, 3} : new int[]{2}; int[] result = new int[stacks.size()]; for (int i = 0; i < result.length; i++) result[i] = i; return result; }
        @Override public boolean canInsertItem(int i, ItemStack s, EnumFacing side) { return isItemValidForSlot(i, s); }
        @Override public boolean canExtractItem(int i, ItemStack s, EnumFacing side) { return !(this instanceof AlloyTile) || i >= 4; }
        @Override public boolean hasCapability(Capability<?> c, @Nullable EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY || super.hasCapability(c, f); }
        @Nullable @Override public <T> T getCapability(Capability<T> c, @Nullable EnumFacing f) { if (c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) return CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(f == null ? new InvWrapper(this) : new SidedInvWrapper(this, f)); return super.getCapability(c, f); }
        @Override public NBTTagCompound writeToNBT(NBTTagCompound nbt) { super.writeToNBT(nbt); ItemStackHelper.saveAllItems(nbt, stacks); nbt.setInteger("Progress", progress); nbt.setInteger("Burn", burn); nbt.setInteger("MaxBurn", maxBurn); return nbt; }
        @Override public void readFromNBT(NBTTagCompound nbt) { super.readFromNBT(nbt); ItemStackHelper.loadAllItems(nbt, stacks); progress = nbt.getInteger("Progress"); burn = nbt.getInteger("Burn"); maxBurn = nbt.getInteger("MaxBurn"); }
        @Override public NBTTagCompound getUpdateTag() {
            NBTTagCompound tag = super.getUpdateTag();
            tag.setInteger("Progress", progress); tag.setInteger("Burn", burn); tag.setInteger("MaxBurn", maxBurn); return tag;
        }
        @Override public void handleUpdateTag(NBTTagCompound tag) { progress = tag.getInteger("Progress"); burn = tag.getInteger("Burn"); maxBurn = tag.getInteger("MaxBurn"); }
        @Override public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(pos, 0, getUpdateTag()); }
        @Override public void onDataPacket(NetworkManager manager, SPacketUpdateTileEntity packet) { handleUpdateTag(packet.getNbtCompound()); }
        protected void synchronize() { IBlockState state = world.getBlockState(pos); world.notifyBlockUpdate(pos, state, state, 2); }
        protected boolean is(int i, String item) {
            ItemStack actual = stacks.get(i), expected = FfdCompatibility.resolveItem(LegacyContent.id(item).toString());
            return !actual.isEmpty() && !expected.isEmpty() && actual.getItem() == expected.getItem()
                    && (actual.isItemStackDamageable() || actual.getMetadata() == expected.getMetadata());
        }
        protected boolean room(int i, Item item, int count) { ItemStack s = stacks.get(i); return s.isEmpty() ? count <= item.getItemStackLimit(new ItemStack(item)) : s.getItem() == item && s.getCount() + count <= s.getMaxStackSize(); }
        protected void add(int i, Item item, int count) { ItemStack s = stacks.get(i); if (s.isEmpty()) stacks.set(i, new ItemStack(item, count)); else s.grow(count); }
        protected void active(boolean active) {
            IBlockState state = world.getBlockState(pos);
            for (net.minecraft.block.properties.IProperty<?> p : state.getPropertyKeys()) if (p.getName().equals("blockstate")) {
                IBlockState next = LegacyBlocks.Stateful.set(state, p, active ? "1" : "0"); if (next != state) { world.setBlockState(pos, next, 3); world.checkLight(pos); }
            }
        }
    }
    public static class AlloyTile extends InventoryTile {
        public AlloyTile() { super(6); }
        @Override public String layout() { return "AdvancedFurnaceGui"; }
        @Override public void update() {
            if (world.isRemote || world.getTotalWorldTime() % 20 != 0) return;
            boolean liquids = is(0, "molten_sculk_bucket") && is(1, "molten_iron_bucket") || is(1, "molten_sculk_bucket") && is(0, "molten_iron_bucket");
            Item result = is(3, "minecraft:netherite_ingot") ? LegacyContent.item("sculk_ingot") : is(3, "minecraft:emerald") ? LegacyContent.item("sculked_emerald") : Items.AIR;
            boolean valid = liquids && result != Items.AIR && room(4, result, 1) && room(5, Items.BUCKET, 2);
            if (burn == 0 && valid) {
                if (is(2, "minecraft:coal_block")) burn = 65;
                else if (stacks.get(2).getItem() == Items.COAL) burn = 25;
                if (burn > 0) { maxBurn = burn; stacks.get(2).shrink(1); }
            }
            if (burn > 0) burn--;
            if (valid && burn > 0) {
                if (++progress >= 20) { stacks.get(0).shrink(1); stacks.get(1).shrink(1); stacks.get(3).shrink(1); add(4, result, 1); add(5, Items.BUCKET, 2); progress = 0; }
            } else progress = 0;
            active(burn > 0); markDirty(); synchronize();
        }
    }
    public static class CrafterTile extends InventoryTile {
        public CrafterTile() { super(11); }
        @Override public String layout() { return "DeepslateDispenserGUI"; }
        @Override public void update() {
            if (world.isRemote || world.getTotalWorldTime() % 20 != 0) return;
            if (!is(9, "sculkerite_paxel") || !is(10, "sculkresinbrick")) { active(false); return; }
            String[] inputs = {"minecraft:deepslate", "deep_granulite_stone", "polished_deep_granulite", "compressed_deep_granulite"};
            String[] outputs = {"deep_granulite_stone", "polished_deep_granulite", "compressed_deep_granulite", "minecraft:obsidian"};
            int[] counts = {1, 3, 2, 1};
            Item result = Items.AIR; int count = 1;
            for (int recipe = 0; recipe < inputs.length; recipe++) {
                boolean matches = true; for (int i = 0; i < 9; i++) matches &= is(i, inputs[recipe]);
                if (matches) { result = LegacyContent.item(outputs[recipe]); count = counts[recipe]; break; }
            }
            if (result == Items.AIR) {
                boolean bow = true; for (int i = 0; i < 9; i++) bow &= is(i, i == 4 ? "minecraft:bow" : "sculkerite_nugget");
                if (bow) result = LegacyContent.item("sculk_bow");
            }
            if (result == Items.AIR) { active(false); return; }
            for (int i = 0; i < 9; i++) stacks.get(i).shrink(1); stacks.get(10).shrink(1);
            net.minecraft.entity.item.EntityItem item = new net.minecraft.entity.item.EntityItem(world, pos.getX() + .5, pos.getY() + 2, pos.getZ() + .5, new ItemStack(result, count));
            item.setDefaultPickupDelay(); world.spawnEntity(item); active(true); markDirty();
            world.playSound(null, pos, SoundEvents.BLOCK_ANVIL_USE, SoundCategory.BLOCKS, .5F, 1);
        }
    }
    public static final class AlloyOnTile extends AlloyTile { public AlloyOnTile() {} }
    public static class ChestTile extends InventoryTile {
        public float lidAngle, prevLidAngle; public int playerCount;
        public ChestTile() { super(28); }
        @Override public String layout() { return "SculkChestGui"; }
        @Override public void update() { prevLidAngle = lidAngle; lidAngle = MathHelper.clamp(lidAngle + (playerCount > 0 ? .1F : -.1F), 0, 1); }
        @Override public void openInventory(EntityPlayer p) { if (!p.isSpectator()) { playerCount++; world.addBlockEvent(pos, getBlockType(), 1, playerCount); } }
        @Override public void closeInventory(EntityPlayer p) { if (!p.isSpectator()) { playerCount = Math.max(0, playerCount - 1); world.addBlockEvent(pos, getBlockType(), 1, playerCount); } }
        @Override public boolean receiveClientEvent(int id, int param) { if (id == 1) { playerCount = param; return true; } return super.receiveClientEvent(id, param); }
    }
    public static final class MachineContainer extends Container {
        public final InventoryTile tile;
        public MachineContainer(InventoryPlayer inv, InventoryTile tile) {
            this.tile = tile; tile.openInventory(inv.player);
            for (JsonElement element : tile.layoutData().getAsJsonArray("slots")) {
                JsonArray row = element.getAsJsonArray(); int slot = row.get(0).getAsInt();
                addSlotToContainer(new Slot(tile, slot, row.get(1).getAsInt(), row.get(2).getAsInt()) { @Override public boolean isItemValid(ItemStack s) { return tile.isItemValidForSlot(getSlotIndex(), s); } });
            }
            int x = tile instanceof AlloyTile ? 24 : 8, y = tile instanceof AlloyTile ? 138 : tile instanceof CrafterTile ? 111 : 112;
            for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++) addSlotToContainer(new Slot(inv, col + (row + 1) * 9, x + col * 18, y + row * 18));
            for (int col = 0; col < 9; col++) addSlotToContainer(new Slot(inv, col, x + col * 18, y + 58));
        }
        @Override public boolean canInteractWith(EntityPlayer player) { return tile.isUsableByPlayer(player); }
        @Override public void onContainerClosed(EntityPlayer player) { super.onContainerClosed(player); tile.closeInventory(player); }
        @Override public void detectAndSendChanges() { super.detectAndSendChanges(); for (IContainerListener l : listeners) for (int i = 0; i < 3; i++) l.sendWindowProperty(this, i, tile.getField(i)); }
        @Override public void updateProgressBar(int id, int data) { tile.setField(id, data); }
        @Override public ItemStack transferStackInSlot(EntityPlayer p, int index) {
            Slot slot = inventorySlots.get(index); if (!slot.getHasStack()) return ItemStack.EMPTY;
            ItemStack stack = slot.getStack(), original = stack.copy(); int size = tile.getSizeInventory();
            if (index < size) { if (!mergeItemStack(stack, size, inventorySlots.size(), true)) return ItemStack.EMPTY; }
            else if (!mergeItemStack(stack, 0, tile instanceof AlloyTile ? 4 : size, false)) return ItemStack.EMPTY;
            if (stack.isEmpty()) slot.putStack(ItemStack.EMPTY); else slot.onSlotChanged();
            return stack.getCount() == original.getCount() ? ItemStack.EMPTY : original;
        }
    }
}
