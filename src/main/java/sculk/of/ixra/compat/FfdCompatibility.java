package sculk.of.ixra.compat;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import sculk.of.ixra.SculksOfArdaMod;
import xy177.farmersfuturedelight.common.FFDCompat;
import xy177.farmersfuturedelight.common.FFDConfig;
import xy177.farmersfuturedelight.common.registry.FFDItems;
import xy177.farmersfuturedelight.common.registry.FFDModernItemLookup;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.*;

/** AS policy on top of FFD's own per-content provider selection. Never changes FFD's configuration. */
public final class FfdCompatibility {
    public static final String FFD = "farmers_future_delight";
    private static final Map<String, String> WARNINGS = new LinkedHashMap<>();
    private static Map<ResourceLocation, Item> localItems;
    private FfdCompatibility() {}

    public static FFDConfig.FeatureMode mode(String key) {
        String field = key.substring(key.lastIndexOf('.') + 1);
        try { return (FFDConfig.FeatureMode) FFDConfig.class.getField(field).get(null); }
        catch (ReflectiveOperationException | ClassCastException e) { throw new IllegalArgumentException("Unknown FFD feature mode " + key, e); }
    }
    public static boolean isDisabled(String key) { return mode(key) == FFDConfig.FeatureMode.DISABLED; }

    public static void preInit() {
        List<String> errors = new ArrayList<>();
        require(errors, "C04", "deepslateMode");
        require(errors, "C14", "cryingObsidianMode", "blackstoneMode", "stoneDecorMode");
        if (!errors.isEmpty()) fail(errors);
        if (isDisabled("copperMode") || !FFDConfig.isRawOreMaterialEnabled("copper"))
            warn("C02", "铜相关内容已关闭，已移除依赖它的合成配方。");
        if (isDisabled("netheriteMode")) warn("C03", "下界合金内容已关闭，已移除相关合成和升级配方。");
        if (isDisabled("amethystMode")) warn("C05", "紫水晶内容已关闭，已停止紫水晶矿石与方解石生成。");
        if (isDisabled("crimsonWoodMode") && isDisabled("warpedWoodMode"))
            warn("C06", "菌光体内容已关闭，已移除相关合成配方。");
        if (isDisabled("soulFireMode")) warn("C07", "灵魂火内容已关闭，AS 结构与生成不再放置此类内容。");
        if (isDisabled("candleMode")) warn("C09", "蜡烛内容已关闭，AS 结构不再放置蜡烛。");
        if (isDisabled("smithingTableMode")) warn("C12", "锻造台已关闭，升级配方保留在 AS API 中，但未加载到工作站。");
        if (isDisabled("flowersMode") || isDisabled("suspiciousStewMode")
                || FFDConfig.suspiciousStewIngredients == null || FFDConfig.suspiciousStewIngredients.length == 0)
            warn("R05", "花卉或谜之炖汤兼容已关闭，已停止对应配方与原料规则兼容。");
    }

    private static void require(List<String> errors, String code, String... keys) {
        for (String key : keys) if (isDisabled(key))
            errors.add(code + " · features." + key + "：你需要将此配置改为true或auto（FFD 对应值：ENABLED 或 AUTO）");
    }
    public static void fail(List<String> errors) {
        String message = String.join("\n", errors);
        if (SculksOfArdaMod.LOGGER != null) SculksOfArdaMod.LOGGER.error(message);
        SculksOfArdaMod.PROXY.configurationError(message);
        throw new IllegalStateException(message);
    }
    public static void warn(String code, String message) {
        if (WARNINGS.putIfAbsent(code, code + " · " + message) == null && SculksOfArdaMod.LOGGER != null)
            SculksOfArdaMod.LOGGER.warn("FFD compatibility: {} · {}", code, message);
    }
    public static List<String> warnings() { return Collections.unmodifiableList(new ArrayList<>(WARNINGS.values())); }

    public static boolean rawDisabled(String material) {
        return isDisabled("rawOreMode") || !FFDConfig.isRawOreMaterialEnabled(material);
    }
    public static boolean oreDropsItself(String material) { return rawDisabled(material) || !FFDConfig.oresDropRawMaterials; }

    /** Resolve both FFD names and their modern minecraft aliases through FFD's selected provider. */
    public static ItemStack resolveItem(String name) {
        ResourceLocation id = new ResourceLocation(name);
        boolean modern = "minecraft".equals(id.getNamespace()) || FFD.equals(id.getNamespace());
        if (!modern) {
            if (sculk.of.ixra.content.MoltenBuckets.disablesItem(name))
                return sculk.of.ixra.content.MoltenBuckets.replacement(name);
            Item item = ForgeRegistries.ITEMS.getValue(id);
            return item == null || item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
        }
        String path = id.getPath();
        if (("raw_gold".equals(path) || "raw_gold_block".equals(path)) && rawDisabled("gold")) return new ItemStack(Blocks.GOLD_ORE);
        if (("raw_iron".equals(path) || "raw_iron_block".equals(path)) && rawDisabled("iron")) return new ItemStack(Blocks.IRON_ORE);
        if ("blast_furnace".equals(path) && isDisabled("blastFurnaceMode")) return new ItemStack(Blocks.FURNACE);
        if (("barrel".equals(path) && isDisabled("barrelMode"))) return new ItemStack(Blocks.CHEST);
        if ("stonecutter".equals(path) && isDisabled("stonecutterMode")) return new ItemStack(Blocks.CRAFTING_TABLE);
        if (("iron_chain".equals(path) || "chain".equals(path)) && isDisabled("ironChainMode")) return new ItemStack(Blocks.IRON_BARS);
        Item local = localItem(path);
        if (local != null) return FFDItems.effectiveStack(local).copy();
        // This also performs the modern-to-1.12 metadata mappings (dyes, logs, fish, etc.).
        ItemStack mapped = FFDModernItemLookup.resolve("minecraft:" + path);
        if (!mapped.isEmpty()) return mapped.copy();
        Item item = ForgeRegistries.ITEMS.getValue(id);
        return item == null || item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
    }

    public static ItemStack resolveStack(String id, int count, Integer explicitData) {
        ItemStack result = resolveItem(id);
        if (!result.isEmpty()) {
            result.setCount(count);
            // Metadata 0 in a source stack refers to the local representation. An AUTO
            // provider may represent that same content using another metadata value.
            ResourceLocation source = new ResourceLocation(id);
            boolean replaced = !source.equals(result.getItem().getRegistryName());
            if (explicitData != null && (!replaced || result.isItemStackDamageable())) result.setItemDamage(explicitData);
        }
        return result;
    }

    public static IBlockState effectiveState(String name) {
        ResourceLocation id = new ResourceLocation(name);
        if (FFD.equals(id.getNamespace()) || "minecraft".equals(id.getNamespace())) {
            Block local = FFDItems.localBlock(new ResourceLocation(FFD, id.getPath()));
            if (local != null) return FFDItems.effectiveBlockState(local);
        }
        Block block = ForgeRegistries.BLOCKS.getValue(id);
        return block == null || block == Blocks.AIR && !"air".equals(id.getPath()) ? null : block.getDefaultState();
    }
    public static IBlockState overrideState(String encoded) { return CompatibilityStates.overrideState(encoded); }

    public static Enchantment resolveEnchantment(String name) {
        ResourceLocation id = new ResourceLocation(name);
        if (!"minecraft".equals(id.getNamespace()) && !FFD.equals(id.getNamespace())) return ForgeRegistries.ENCHANTMENTS.getValue(id);
        String path = id.getPath();
        boolean trident = "loyalty".equals(path) || "riptide".equals(path);
        if (trident && isDisabled("tridentMode")) return null;
        Enchantment enchantment = ForgeRegistries.ENCHANTMENTS.getValue(id);
        if (enchantment == null) enchantment = ForgeRegistries.ENCHANTMENTS.getValue(new ResourceLocation(FFD, path));
        if (enchantment != null || !trident || mode("tridentMode") != FFDConfig.FeatureMode.AUTO) return enchantment;
        // FFD 1.6.1 exposes provider selection for items/blocks only. Use the same
        // provider order and per-content handoff switch for enchantments.
        try {
            Object provider = invoke(FFDCompat.Feature.TRIDENT, "findEnchantmentProvider", new String[]{path});
            return provider == null ? null : (Enchantment) invoke(provider, "findEnchantment", new String[]{path});
        } catch (ReflectiveOperationException e) { throw new IllegalStateException("FFD enchantment provider API changed", e); }
    }

    private static Item localItem(String path) {
        ResourceLocation id = new ResourceLocation(FFD, path);
        Item blockItem = FFDItems.localBlockItem(id);
        if (blockItem != null) return blockItem;
        if (localItems == null) {
            localItems = new HashMap<>();
            try {
                for (Field field : FFDItems.class.getFields()) if (Modifier.isStatic(field.getModifiers())) {
                    if (Item.class.isAssignableFrom(field.getType())) remember(field.get(null));
                    else if (field.getType().isArray() && Item.class.isAssignableFrom(field.getType().getComponentType())) {
                        Object values = field.get(null);
                        if (values != null) for (int i = 0; i < Array.getLength(values); i++) remember(Array.get(values, i));
                    }
                }
            } catch (ReflectiveOperationException e) { throw new IllegalStateException("FFD local item API changed", e); }
        }
        return localItems.get(id);
    }
    private static void remember(Object value) {
        if (value instanceof Item && ((Item) value).getRegistryName() != null)
            localItems.put(((Item) value).getRegistryName(), (Item) value);
    }
    private static Object invoke(Object target, String method, String[] paths) throws ReflectiveOperationException {
        Method accessor = target.getClass().getDeclaredMethod(method, String[].class);
        accessor.setAccessible(true);
        return accessor.invoke(target, (Object) paths);
    }

    /** Validate R01 only for actual AS dependencies in AUTO with an installed supported provider. */
    public static void validateHandoffs() {
        Set<String> dependencies = new HashSet<>();
        for (com.google.gson.JsonElement entry : sculk.of.ixra.content.LegacyContent.read("ffd_dependencies.json").getAsJsonArray())
            dependencies.add(entry.getAsString());
        List<String> errors = new ArrayList<>();
        if (FFDConfig.autoCompatibilityToggles == null) return;
        for (String entry : FFDConfig.autoCompatibilityToggles) {
            int at = entry.lastIndexOf('@'), eq = entry.lastIndexOf('=');
            if (at < 1 || eq < at || !"false".equalsIgnoreCase(entry.substring(eq + 1).trim())) continue;
            String path = entry.substring(0, at).trim().toLowerCase(Locale.ROOT), mod = entry.substring(at + 1, eq).trim().toLowerCase(Locale.ROOT);
            if (FFDConfig.isAutoCompatibilityEnabled(path, mod)) continue;
            if (!dependencies.contains(path) || !Loader.isModLoaded(mod)) continue;
            if (path.startsWith("raw_") && (path.contains("gold") && rawDisabled("gold")
                    || path.contains("iron") && rawDisabled("iron")
                    || path.contains("copper") && !FFDConfig.isRawOreMaterialEnabled("copper"))) continue;
            try {
                Object binding = binding(path);
                if (binding == null) continue;
                Field mode = binding.getClass().getDeclaredField("mode"), feature = binding.getClass().getDeclaredField("feature");
                mode.setAccessible(true); feature.setAccessible(true);
                if (mode.get(binding) != FFDConfig.FeatureMode.AUTO) continue;
                Field providers = FFDCompat.Feature.class.getDeclaredField("providers"); providers.setAccessible(true);
                for (Object provider : (Object[]) providers.get(feature.get(binding))) {
                    Field namespace = provider.getClass().getDeclaredField("namespace"); namespace.setAccessible(true);
                    if (mod.equals(namespace.get(provider)) && provides(provider, path)) {
                        errors.add("R01 · features.autoCompatibilityToggles · " + entry + "：你需要将此配置改为true或auto（此列表项应改为 true）");
                        break;
                    }
                }
            } catch (ReflectiveOperationException e) { throw new IllegalStateException("FFD provider validation API changed", e); }
        }
        if (!errors.isEmpty()) fail(errors);
    }
    private static boolean provides(Object provider, String path) throws ReflectiveOperationException {
        List<String> paths = new ArrayList<>(); paths.add(path);
        Item item = localItem(path);
        Block block = FFDItems.localBlock(new ResourceLocation(FFD, path));
        if (item != null || block != null) {
            Method aliases = FFDItems.class.getDeclaredMethod("contentPaths", item != null ? Item.class : Block.class);
            aliases.setAccessible(true);
            paths.addAll(Arrays.asList((String[]) aliases.invoke(null, item != null ? item : block)));
        }
        Method expand = FFDCompat.class.getDeclaredMethod("contentPaths", String.class, String[].class);
        expand.setAccessible(true);
        String[] expanded = (String[]) expand.invoke(null, path, paths.toArray(new String[0]));
        return !((ItemStack) invoke(provider, "findItem", expanded)).isEmpty()
                || invoke(provider, "findBlock", expanded) != null
                || invoke(provider, "findEnchantment", expanded) != null
                || (Boolean) invoke(provider, "providesPendingRawOre", expanded);
    }
    private static Object binding(String path) throws ReflectiveOperationException {
        if ("loyalty".equals(path) || "riptide".equals(path)) {
            Method factory = FFDItems.class.getDeclaredMethod("binding", FFDConfig.FeatureMode.class, FFDCompat.Feature.class);
            factory.setAccessible(true); return factory.invoke(null, mode("tridentMode"), FFDCompat.Feature.TRIDENT);
        }
        Item local = localItem(path);
        Method method = FFDItems.class.getDeclaredMethod("itemBinding", Item.class); method.setAccessible(true);
        if (local != null) return method.invoke(null, local);
        Block block = FFDItems.localBlock(new ResourceLocation(FFD, path));
        method = FFDItems.class.getDeclaredMethod("blockBinding", Block.class); method.setAccessible(true);
        return block == null ? null : method.invoke(null, block);
    }
}
