package sculk.of.ixra.content;

import com.google.gson.*;
import net.minecraft.block.*;
import net.minecraft.block.material.Material;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.*;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.potion.Potion;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import sculk.of.ixra.SculksOfArdaMod;
import sculk.of.ixra.combat.LegacyCombat;
import sculk.of.ixra.compat.FfdCompatibility;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** The upstream registry names and constants are kept in an auditable generated manifest. */
@Mod.EventBusSubscriber(modid = SculksOfArdaMod.MODID)
public final class LegacyContent {
    public static final Map<String, Block> BLOCKS = new LinkedHashMap<>();
    public static final Map<String, Item> ITEMS = new LinkedHashMap<>();
    public static final Map<String, JsonObject> DEFINITIONS = new LinkedHashMap<>();
    public static final CreativeTabs TAB = LegacyTabs.primary();
    private static final JsonObject CONTENT = read("content.json").getAsJsonObject();
    private LegacyContent() {}

    public static JsonElement read(String name) {
        String path = "/assets/sculks_of_arda/legacy/" + name;
        try (InputStream stream = LegacyContent.class.getResourceAsStream(path)) {
            if (stream == null) throw new IllegalStateException("Missing port manifest " + path);
            return new JsonParser().parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
        } catch (IOException e) { throw new IllegalStateException(path, e); }
    }
    public static String text(JsonObject d, String key, String fallback) { return d.has(key) ? d.get(key).getAsString() : fallback; }
    public static int integer(JsonObject d, String key, int fallback) { return d.has(key) ? d.get(key).getAsInt() : fallback; }
    public static float decimal(JsonObject d, String key, float fallback) { return d.has(key) ? d.get(key).getAsFloat() : fallback; }
    public static boolean flag(JsonObject d, String key) { return d.has(key) && d.get(key).getAsBoolean(); }
    public static ResourceLocation id(String name) { return new ResourceLocation(name.indexOf(':') < 0 ? SculksOfArdaMod.MODID + ":" + name : name); }

    public static Block block(String name) {
        ResourceLocation id = id(name);
        Block own = BLOCKS.get(id.getPath());
        if (SculksOfArdaMod.MODID.equals(id.getNamespace()) && own != null) return own;
        net.minecraft.block.state.IBlockState effective = FfdCompatibility.overrideState(id.toString());
        if (effective == null) effective = FfdCompatibility.effectiveState(id.toString());
        return effective == null ? Blocks.AIR : effective.getBlock();
    }
    public static Item item(String name) {
        ResourceLocation id = id(name);
        Item own = ITEMS.get(id.getPath());
        if (SculksOfArdaMod.MODID.equals(id.getNamespace()) && own != null) return own;
        return FfdCompatibility.resolveItem(id.toString()).getItem();
    }

    @SubscribeEvent public static void blocks(RegistryEvent.Register<Block> event) {
        for (JsonElement entry : CONTENT.getAsJsonArray("blocks")) {
            JsonObject d = entry.getAsJsonObject();
            String name = d.get("id").getAsString();
            DEFINITIONS.put(name, d);
            if (name.equals("sculk_world_portal")) {
                BLOCKS.put(name, sculk.core.SculkCore.PORTAL);
                continue;
            }
            Block b = makeBlock(d);
            b.setRegistryName(id(name));
            b.setTranslationKey(SculksOfArdaMod.MODID + "." + name);
            b.setCreativeTab(TAB);
            b.setHardness(decimal(d, "hardness", 1));
            // The legacy setter multiplies by 3 and its explosion getter divides by 5.
            b.setResistance(decimal(d, "resistance", 0) * 5F / 3F);
            b.setLightLevel(decimal(d, "light", 0) / 15F);
            net.minecraftforge.fml.common.ObfuscationReflectionHelper.setPrivateValue(Block.class, b, FfdBridge.sound(text(d, "sound", "STONE")), "field_149762_H");
            b.slipperiness = decimal(d, "slipperiness", .6F);
            if (integer(d, "flammability", 0) > 0 || integer(d, "fireSpread", 0) > 0)
                Blocks.FIRE.setFireInfo(b, integer(d, "fireSpread", 0), integer(d, "flammability", 0));
            if (!"FlowerBlock".equals(text(d, "base", "")) && !"DoublePlantBlock".equals(text(d, "base", "")))
                b.setHarvestLevel(text(d, "tool", "pickaxe"), integer(d, "level", 0));
            event.getRegistry().register(b);
            BLOCKS.put(name, b);
            LegacyWaterlogging.register(b);
        }
        Block bulb = new CompatCopperBulb().setRegistryName(id("compat_copper_bulb")).setTranslationKey(SculksOfArdaMod.MODID + ".compat_copper_bulb").setCreativeTab(TAB).setHardness(3).setResistance(10);
        bulb.setHarvestLevel("pickaxe", 1);
        event.getRegistry().register(bulb); BLOCKS.put("compat_copper_bulb", bulb);
    }

    private static Block makeBlock(JsonObject d) {
        String name = text(d, "id", "");
        Material material = LegacyBlocks.material(d);
        if (name.equals("advanced_furnace") || name.equals("advanced_furnace_on") || name.equals("deepslate_dispenser"))
            return new LegacyMachines.MachineBlock(d);
        if (name.equals("sculk_chest")) return new LegacyMachines.Chest();
        switch (text(d, "base", "Block")) {
            case "StairBlock": return new LegacyBlocks.Stairs(material);
            case "SlabBlock": return new LegacyBlocks.Slab(material);
            case "WallBlock": return new LegacyBlocks.Wall(material);
            case "FenceBlock": return new BlockFence(material, material.getMaterialMapColor());
            case "FenceGateBlock": return new BlockFenceGate(BlockPlanks.EnumType.OAK);
            case "DoorBlock": return new LegacyBlocks.Door(material);
            case "TrapDoorBlock": return new LegacyBlocks.Trapdoor(material);
            case "PressurePlateBlock": return new LegacyBlocks.Plate(material);
            case "ButtonBlock": return new LegacyBlocks.Button(!name.equals("wisterya_tiny_rock"));
            case "LeavesBlock": return new LegacyBlocks.Leaves(d);
            case "FlowerBlock": return new LegacyBlocks.Plant(d);
            case "DoublePlantBlock": return new LegacyBlocks.DoublePlant(d);
            case "FallingBlock": return new LegacyBlocks.Falling(d);
            default: return new LegacyBlocks.Stateful(d);
        }
    }

    @SubscribeEvent public static void items(RegistryEvent.Register<Item> event) {
        for (Map.Entry<String, Block> entry : BLOCKS.entrySet()) {
            String name = entry.getKey(); Block b = entry.getValue();
            if (name.equals("sculk_world_portal")) continue;
            Item item;
            if (b instanceof BlockDoor) item = new ItemDoor(b);
            else if (b instanceof LegacyBlocks.Slab) item = new LegacyBlocks.SlabItem((LegacyBlocks.Slab) b);
            else if (b instanceof LegacyBlocks.DoublePlant) item = new LegacyBlocks.DoublePlantItem(b);
            else item = new ItemBlock(b);
            item.setRegistryName(id(name)); item.setTranslationKey(SculksOfArdaMod.MODID + "." + name); item.setCreativeTab(TAB);
            event.getRegistry().register(item); ITEMS.put(name, item);
        }
        for (JsonElement entry : CONTENT.getAsJsonArray("items")) {
            JsonObject d = entry.getAsJsonObject(); String name = text(d, "id", "");
            DEFINITIONS.put(name, d);
            if (name.endsWith("_spawn_egg")) continue;
            if (MoltenBuckets.disablesItem(id(name).toString())) continue;
            registerItem(event, name, d);
        }
    }
    private static void registerItem(RegistryEvent.Register<Item> event, String name, JsonObject definition) {
        Item item = LegacyItems.create(definition);
        item.setRegistryName(id(name)); item.setTranslationKey(SculksOfArdaMod.MODID + "." + name); item.setCreativeTab(TAB);
        event.getRegistry().register(item); ITEMS.put(name, item);
    }
    @SubscribeEvent public static void missingItems(RegistryEvent.MissingMappings<Item> event) {
        for (RegistryEvent.MissingMappings.Mapping<Item> mapping : event.getMappings()) {
            if (sculk.of.ixra.entity.LegacyEntities.isOldEgg(mapping.key.toString())) mapping.remap(net.minecraft.init.Items.SPAWN_EGG);
            if (MoltenBuckets.disablesItem(mapping.key.toString()))
                mapping.remap(MoltenBuckets.savedReplacement(mapping.key).getItem());
        }
    }
    @SubscribeEvent public static void potions(RegistryEvent.Register<Potion> event) { LegacyCombat.registerPotions(event.getRegistry()); }
    @SubscribeEvent public static void missingBlocks(RegistryEvent.MissingMappings<Block> event) {
        for (RegistryEvent.MissingMappings.Mapping<Block> mapping : event.getMappings())
            if (mapping.key.equals(id("sculk_world_portal"))) mapping.remap(sculk.core.SculkCore.PORTAL);
    }
}
