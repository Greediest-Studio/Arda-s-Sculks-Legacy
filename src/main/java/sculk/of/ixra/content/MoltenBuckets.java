package sculk.of.ixra.content;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;

/** Resolves disabled AS bucket items and their saved counterparts. */
public final class MoltenBuckets {
    private static final String IRON_BUCKET = "sculks_of_arda:molten_iron_bucket";
    private static final String SCULK_BUCKET = "sculks_of_arda:molten_sculk_bucket";
    private static final String RAW_IRON_BUCKET = "sculks_of_arda:bucket_filled_with_raw_iron";
    private static final String RAW_SCULK_BUCKET = "sculks_of_arda:bucket_filled_with_sculk";
    private static boolean ironEnabled;
    private static boolean sculkEnabled;

    private MoltenBuckets() { }

    public static void configure(Configuration settings) {
        ironEnabled = settings.getBoolean("useForgeMoltenIronBucket", "molten_compatibility", false,
                "Use the registered iron fluid in a Forge bucket and disable AS iron buckets and their production recipes. Restart required.");
        sculkEnabled = settings.getBoolean("useForgeSculkBucket", "molten_compatibility", false,
                "Use the registered sculk fluid in a Forge bucket and disable AS sculk buckets and their production recipes. Restart required.");
    }

    public static boolean disablesRawBucket(String id) {
        return ironEnabled && RAW_IRON_BUCKET.equals(id) || sculkEnabled && RAW_SCULK_BUCKET.equals(id);
    }

    public static boolean disablesItem(String id) {
        return disablesRawBucket(id) || ironEnabled && IRON_BUCKET.equals(id) || sculkEnabled && SCULK_BUCKET.equals(id);
    }

    public static ItemStack replacement(String id) {
        String fluidName;
        if (ironEnabled && IRON_BUCKET.equals(id)) fluidName = "iron";
        else if (sculkEnabled && SCULK_BUCKET.equals(id)) fluidName = "sculk";
        else return ItemStack.EMPTY;
        Fluid fluid = FluidRegistry.getFluid(fluidName);
        if (fluid == null) return ItemStack.EMPTY;
        if (!FluidRegistry.hasBucket(fluid)) FluidRegistry.addBucketForFluid(fluid);
        return FluidUtil.getFilledBucket(new FluidStack(fluid, Fluid.BUCKET_VOLUME));
    }

    static ItemStack savedReplacement(ResourceLocation id) {
        String name = id.toString();
        ItemStack bucket = replacement(name);
        return bucket.isEmpty() ? new ItemStack(Items.BUCKET) : bucket;
    }

    public static NBTTagCompound migrate(NBTTagCompound saved) {
        if (!ironEnabled && !sculkEnabled) return saved;
        String id = saved.getString("id");
        if (!disablesItem(id)) return saved;
        ItemStack replacement = savedReplacement(new ResourceLocation(id));
        NBTTagCompound result = saved.copy();
        if (replacement.hasTagCompound()) {
            NBTTagCompound tag = result.getCompoundTag("tag");
            tag.merge(replacement.getTagCompound());
            result.setTag("tag", tag);
        }
        result.setString("id", replacement.getItem().getRegistryName().toString());
        result.setShort("Damage", (short) replacement.getMetadata());
        result.removeTag("ForgeCaps");
        return result;
    }
}
