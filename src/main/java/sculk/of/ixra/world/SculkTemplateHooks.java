package sculk.of.ixra.world;

import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ResourceLocation;
import sculk.of.ixra.compat.FfdCompatibility;
import sculk.of.ixra.content.LegacyStructureItems;
import xy177.farmersfuturedelight.common.worldgen.FFDJigsawPlacement;

/** Called by the AS loader patch; other mods' templates keep FFD's behavior. */
public final class SculkTemplateHooks {
    private SculkTemplateHooks() { }

    public static IBlockState parseTemplateState(String encoded, ResourceLocation template) {
        return isOurs(template) ? WorldData.state(encoded) : FFDJigsawPlacement.parseFinalState(encoded);
    }

    public static NBTTagCompound prepareTemplateData(NBTTagCompound data, ResourceLocation template) {
        if (!isOurs(template)) return data;
        NBTTagList blocks = data.getTagList("blocks", 10);
        for (int index = 0; index < blocks.tagCount(); index++) {
            NBTTagCompound block = blocks.getCompoundTagAt(index);
            if (block.hasKey("nbt", 10)) prepareInventory(block.getCompoundTag("nbt"));
        }
        return data;
    }

    private static boolean isOurs(ResourceLocation template) {
        return template != null && "sculks_of_arda".equals(template.getNamespace());
    }

    private static void prepareInventory(NBTTagCompound tile) {
        NBTTagList items = tile.getTagList("Items", 10);
        for (int index = items.tagCount() - 1; index >= 0; index--) {
            NBTTagCompound entry = items.getCompoundTagAt(index);
            String original = entry.getString("id");
            int count = entry.hasKey("Count", 99) ? entry.getInteger("Count") : entry.getInteger("count");
            Integer explicitData = entry.hasKey("Damage", 99) ? (int) entry.getShort("Damage") : null;
            ItemStack stack = FfdCompatibility.resolveStack(original, count, explicitData);
            if (!stack.isEmpty() && entry.hasKey("tag", 10)) {
                NBTTagCompound tag = stack.hasTagCompound() ? stack.getTagCompound().copy() : new NBTTagCompound();
                tag.merge(entry.getCompoundTag("tag"));
                stack.setTagCompound(tag);
                LegacyStructureItems.migrate(stack);
            }
            if (stack.isEmpty()) items.removeTag(index);
            else {
                // Keep the source slot and any template-specific bookkeeping.
                NBTTagCompound result = entry.copy();
                result.removeTag("count");
                stack.writeToNBT(result);
                items.set(index, result);
            }
        }
    }
}
