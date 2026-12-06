package sculk.of.ixra.compat;

import net.minecraft.block.Block;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.ResourceLocation;
import xy177.farmersfuturedelight.common.FFDConfig;
import xy177.farmersfuturedelight.common.registry.FFDItems;
import xy177.farmersfuturedelight.common.worldgen.FFDJigsawPlacement;

/** The material substitutions chosen for AS world data and AS templates. */
public final class CompatibilityStates {
    private CompatibilityStates() { }

    public static IBlockState overrideState(String encoded) {
        int opening = encoded.indexOf('[');
        ResourceLocation id = new ResourceLocation(opening < 0 ? encoded : encoded.substring(0, opening));
        if (!"minecraft".equals(id.getNamespace()) && !"farmers_future_delight".equals(id.getNamespace())) return null;
        String path = id.getPath();
        if ("chain".equals(path)) path = "iron_chain";
        IBlockState replacement = null;
        if ("raw_iron_block".equals(path) && (FfdCompatibility.isDisabled("rawOreMode") || !FFDConfig.isRawOreMaterialEnabled("iron")))
            replacement = Blocks.IRON_ORE.getDefaultState();
        else if ("raw_gold_block".equals(path) && (FfdCompatibility.isDisabled("rawOreMode") || !FFDConfig.isRawOreMaterialEnabled("gold")))
            replacement = Blocks.GOLD_ORE.getDefaultState();
        else if ("raw_copper_block".equals(path) && (FfdCompatibility.isDisabled("copperMode") || !FFDConfig.isRawOreMaterialEnabled("copper")))
            replacement = Blocks.STONE.getDefaultState();
        else if (path.contains("copper") && FfdCompatibility.isDisabled("copperMode")) replacement = Blocks.STONE.getDefaultState();
        else if ("calcite".equals(path) && FfdCompatibility.isDisabled("amethystMode")) replacement = Blocks.AIR.getDefaultState();
        else if (("soul_fire".equals(path) || "soul_soil".equals(path) || "soul_lantern".equals(path))
                && FfdCompatibility.isDisabled("soulFireMode")) replacement = Blocks.AIR.getDefaultState();
        else if ("iron_chain".equals(path) && FfdCompatibility.isDisabled("ironChainMode")) replacement = Blocks.IRON_BARS.getDefaultState();
        else if (("candle".equals(path) || path.endsWith("_candle")) && FfdCompatibility.isDisabled("candleMode")) replacement = Blocks.AIR.getDefaultState();
        else if ("lodestone".equals(path) && FfdCompatibility.isDisabled("lodestoneMode")) replacement = Blocks.AIR.getDefaultState();
        else if ("ancient_debris".equals(path) && FfdCompatibility.isDisabled("netheriteMode")) replacement = Blocks.STONE.getDefaultState();
        else if ("barrel".equals(path) && FfdCompatibility.isDisabled("barrelMode")) replacement = Blocks.CHEST.getDefaultState();
        else if ("stonecutter".equals(path) && FfdCompatibility.isDisabled("stonecutterMode")) replacement = Blocks.CRAFTING_TABLE.getDefaultState();
        else if ("blast_furnace".equals(path) && FfdCompatibility.isDisabled("blastFurnaceMode"))
            replacement = (encoded.contains("lit=true") ? Blocks.LIT_FURNACE : Blocks.FURNACE).getDefaultState();
        if (replacement != null) return copyProperties(replacement, encoded, opening);

        ResourceLocation local = new ResourceLocation("farmers_future_delight", path);
        // Vanilla's existing IDs (notably stone_slab) retain their native parser.
        if ("minecraft".equals(id.getNamespace()) && Block.REGISTRY.containsKey(id)) return null;
        if (FFDItems.localBlock(local) == null) return null;
        String resolved = local + (opening < 0 ? "" : encoded.substring(opening));
        // FFD's parser performs the effective-provider selection and property
        // translation. Do not replace that selection with an arbitrary registry match.
        return FFDJigsawPlacement.parseFinalState(resolved);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static IBlockState copyProperties(IBlockState replacement, String encoded, int opening) {
        if (opening < 0 || !encoded.endsWith("]")) return replacement;
        for (String assignment : encoded.substring(opening + 1, encoded.length() - 1).split(",")) {
            String[] pair = assignment.split("=", 2);
            if (pair.length != 2) continue;
            for (IProperty property : replacement.getPropertyKeys()) if (property.getName().equals(pair[0])) {
                com.google.common.base.Optional parsed = property.parseValue(pair[1]);
                if (parsed.isPresent()) replacement = replacement.withProperty(property, (Comparable) parsed.get());
                break;
            }
        }
        return replacement;
    }
}
