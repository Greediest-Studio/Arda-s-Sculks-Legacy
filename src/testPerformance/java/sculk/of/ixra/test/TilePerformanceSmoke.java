package sculk.of.ixra.test;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.init.*;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.*;
import net.minecraftforge.fml.common.event.*;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.items.ItemStackHandler;
import sculk.of.ixra.content.*;
import xy177.farmersfuturedelight.common.tile.TileEntitySculkSensor;

/** Executes actual transformed methods, not just their helper implementations. */
@Mod(modid="arda_performance_smoke", version="test", dependencies="required-after:sculks_of_arda")
public final class TilePerformanceSmoke {
    private static final String SOURCE="ArdasSculksOriginalComponents";
    private int assertions;
    private void check(boolean pass,String detail) { assertions++; if(!pass) throw new AssertionError(detail); }

    @Mod.EventHandler public void init(FMLInitializationEvent event) {
        if(event.getSide().isClient() && System.getProperty("arda.performanceReport")!=null)
            MinecraftForge.EVENT_BUS.register(new ClientLaunch());
    }

    /** Launch a disposable integrated world to exercise reobfuscated release jars. */
    private static final class ClientLaunch {
        private boolean launched;
        @net.minecraftforge.fml.common.eventhandler.SubscribeEvent
        public void tick(TickEvent.ClientTickEvent event) {
            if(event.phase!=TickEvent.Phase.END) return;
            net.minecraft.client.Minecraft mc=net.minecraft.client.Minecraft.getMinecraft();
            if(Files.exists(Paths.get(System.getProperty("arda.performanceReport")))) { mc.shutdown(); return; }
            if(!launched && mc.currentScreen instanceof net.minecraft.client.gui.GuiMainMenu) {
                launched=true;
                net.minecraft.world.WorldSettings settings=new net.minecraft.world.WorldSettings(123L,
                        net.minecraft.world.GameType.CREATIVE,false,false,net.minecraft.world.WorldType.FLAT);
                settings.setGeneratorOptions("3;minecraft:bedrock;1;");
                mc.launchIntegratedServer("performance-fixture","Performance regression",settings);
            }
        }
    }

    @Mod.EventHandler public void started(FMLServerStartedEvent event) throws Exception {
        if(System.getProperty("arda.performanceReport")==null) return;
        MinecraftServer server=FMLCommonHandler.instance().getMinecraftServerInstance();
        JsonObject report=new JsonObject();
        try {
            WorldServer world=server.getWorld(0);
            check(world.getSaveHandler().getWorldDirectory().toPath().toAbsolutePath().toString().contains("build"),"isolated test world");
            items();
            sensor(world);
            furnace(world);
            noWorldScans(world);
            report.addProperty("success",true);
        } catch(Throwable failure) {
            failure.printStackTrace(); report.addProperty("success",false); report.addProperty("failure",failure.toString());
        } finally {
            report.addProperty("assertions",assertions);
            Path output=Paths.get(System.getProperty("arda.performanceReport"));
            Files.createDirectories(output.getParent());
            Files.write(output,new GsonBuilder().setPrettyPrinting().create().toJson(report).getBytes(StandardCharsets.UTF_8));
            server.initiateShutdown();
        }
    }

    private static ItemStack payload() {
        ItemStack stack=new ItemStack(Items.ENCHANTED_BOOK,3);
        NBTTagCompound tag=new NBTTagCompound(),source=new NBTTagCompound(),enchant=new NBTTagCompound(),levels=new NBTTagCompound();
        levels.setInteger("minecraft:unbreaking",2); enchant.setTag("levels",levels);
        source.setTag("minecraft:stored_enchantments",enchant); tag.setTag(SOURCE,source);
        tag.setString("Unrelated","preserved"); stack.setTagCompound(tag); return stack;
    }

    private void migrated(ItemStack stack) {
        check(stack.getItem()==Items.ENCHANTED_BOOK && stack.getCount()==3,"preserve identity/count");
        check(stack.hasTagCompound() && "preserved".equals(stack.getTagCompound().getString("Unrelated")),"preserve unrelated NBT");
        check(!stack.getTagCompound().hasKey(SOURCE),"consume legacy components on deserialize");
        check(Integer.valueOf(2).equals(EnchantmentHelper.getEnchantments(stack).get(Enchantments.UNBREAKING)),"resolve enchantment");
        check(!LegacyStructureItems.migrate(stack),"migration is idempotent");
    }

    private void items() {
        migrated(new ItemStack(payload().writeToNBT(new NBTTagCompound())));
        NBTTagCompound ordinary=new ItemStack(Items.DIAMOND,5).writeToNBT(new NBTTagCompound());
        check(ordinary.equals(new ItemStack(ordinary.copy()).writeToNBT(new NBTTagCompound())),"ordinary item unchanged");
        ItemStackHandler source=new ItemStackHandler(3),restored=new ItemStackHandler();
        source.setStackInSlot(2,payload()); restored.deserializeNBT(source.serializeNBT());
        migrated(restored.getStackInSlot(2)); check(restored.getStackInSlot(0).isEmpty(),"capability slot placement");
        NBTTagCompound chestNbt=new NBTTagCompound(),entry=payload().writeToNBT(new NBTTagCompound());
        entry.setByte("Slot",(byte)8); NBTTagList list=new NBTTagList(); list.appendTag(entry); chestNbt.setTag("Items",list);
        TileEntityChest chest=new TileEntityChest(); chest.readFromNBT(chestNbt); migrated(chest.getStackInSlot(8));
        ItemStack missing=payload(); missing.getTagCompound().getCompoundTag(SOURCE).getCompoundTag("minecraft:stored_enchantments")
                .getCompoundTag("levels").setInteger("arda_missing_fixture:missing",1);
        check(new ItemStack(missing.writeToNBT(new NBTTagCompound())).isEmpty(),"missing promised enchantment removes reward");
        ItemStack potion=new ItemStack(Items.POTIONITEM); NBTTagCompound tag=new NBTTagCompound(),components=new NBTTagCompound(),contents=new NBTTagCompound();
        contents.setString("potion","minecraft:healing"); contents.setInteger("custom_color",0x123456);
        components.setTag("minecraft:potion_contents",contents); tag.setTag(SOURCE,components); potion.setTagCompound(tag);
        ItemStack loaded=new ItemStack(potion.writeToNBT(new NBTTagCompound()));
        check("minecraft:healing".equals(loaded.getTagCompound().getString("Potion")),"potion conversion");
        check(loaded.getTagCompound().getInteger("CustomPotionColor")==0x123456,"potion color");
    }

    private void sensor(WorldServer world) {
        TileEntitySculkSensor tile=new TileEntitySculkSensor(); tile.setWorld(world); tile.setPos(new BlockPos(0,80,0));
        tile.getTileData().setInteger("ArdasSculksInitialSensorPhaseTicks",20);
        long time=world.getTotalWorldTime(); tile.update();
        check(tile.writeToNBT(new NBTTagCompound()).getLong("PhaseEnd")==time+20,"sensor first update restores absolute time");
        check(!tile.getTileData().hasKey("ArdasSculksInitialSensorPhaseTicks"),"sensor consumes marker");
        tile.update(); check(tile.writeToNBT(new NBTTagCompound()).getLong("PhaseEnd")==time+20,"sensor does not extend phase every tick");
    }

    private void furnace(WorldServer world) {
        BlockPos pos=new BlockPos(8,80,8); world.setBlockState(pos,Blocks.FURNACE.getDefaultState(),18);
        TileEntityFurnace tile=(TileEntityFurnace)world.getTileEntity(pos);
        try {
            ItemStack input=new ItemStack(LegacyContent.item("bucket_filled_with_raw_iron"));
            check(tile.getCookTime(input)==1800,"transformed getCookTime preserves AS duration");
            check(tile.getCookTime(new ItemStack(Blocks.IRON_ORE))==200,"ordinary vanilla duration");
            check(new TileEntityFurnace(){}.getCookTime(input)==200,"subclass timing untouched");
            tile.setInventorySlotContents(0,input); tile.setInventorySlotContents(1,new ItemStack(Items.COAL,3));
            tile.setField(3,200); // Simulate older saved totalCookTime.
            tile.update(); check(tile.getField(3)==1800,"update repairs loaded duration before progress");
            for(int i=1;i<1799;i++)tile.update();
            check(tile.getStackInSlot(2).isEmpty(),"no early smelt");
            tile.update(); check(tile.getStackInSlot(2).getItem()==LegacyContent.item("molten_iron_bucket"),"smelts at exact source duration");
            tile.clear(); tile.setInventorySlotContents(0,new ItemStack(Blocks.IRON_ORE)); tile.setField(3,321);
            tile.update(); check(tile.getField(3)==321,"no override for another mod's ordinary recipe timing");
        } finally { world.setBlockToAir(pos); }
    }

    private void noWorldScans(WorldServer world) {
        for(Class<?> type: new Class<?>[]{LegacyStructureItems.class,LegacyRecipes.class})
            for(java.lang.reflect.Method method:type.getDeclaredMethods())
                check(!Arrays.asList(method.getParameterTypes()).contains(TickEvent.WorldTickEvent.class),"no global WorldTick handler: "+method);
        List<CountingChest> fixtures=new ArrayList<>();
        try {
            for(int i=0;i<10000;i++) { CountingChest tile=new CountingChest();tile.setWorld(world);fixtures.add(tile); }
            world.loadedTileEntityList.addAll(fixtures);
            MinecraftForge.EVENT_BUS.post(new TickEvent.WorldTickEvent(Side.SERVER,TickEvent.Phase.START,world));
            MinecraftForge.EVENT_BUS.post(new TickEvent.WorldTickEvent(Side.SERVER,TickEvent.Phase.END,world));
            for(CountingChest tile:fixtures)check(tile.reads==0,"unrelated container is not scanned");
        } finally { world.loadedTileEntityList.removeAll(fixtures); }
    }
    private static final class CountingChest extends TileEntityChest {
        int reads;
        @Override public ItemStack getStackInSlot(int slot){reads++;return super.getStackInSlot(slot);}
    }
}
