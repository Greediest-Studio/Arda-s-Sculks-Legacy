package sculk.of.ixra.content;

import com.google.gson.*;
import net.minecraft.block.Block;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import java.util.*;

/** Preserves all eleven upstream tabs, their icons and explicit display order. */
public final class LegacyTabs {
    private static final List<Tab> TABS = new ArrayList<>();
    static { for (JsonElement element : LegacyContent.read("tabs.json").getAsJsonArray()) TABS.add(new Tab(element.getAsJsonObject())); }
    private LegacyTabs() {}
    public static CreativeTabs primary() { return TABS.get(0); }
    public static void assign() {
        Set<Item> assigned = new HashSet<>();
        for (Tab tab : TABS) for (JsonElement element : tab.data.getAsJsonArray("items")) {
            Item item = LegacyContent.item(element.getAsString());
            if (item == Items.AIR) throw new IllegalStateException("Missing creative tab item " + element);
            if (assigned.add(item)) item.setCreativeTab(tab);
            Block block = Block.getBlockFromItem(item); if (block != net.minecraft.init.Blocks.AIR) block.setCreativeTab(tab);
        }
        // Only entries deliberately exposed by the source appear in search or the original tabs.
        for (Item item : LegacyContent.ITEMS.values()) if (!assigned.contains(item)) item.setCreativeTab(null);
        Item bulb = LegacyContent.item("compat_copper_bulb");
        for (Tab tab : TABS) if (tab.name.equals("ardas_sculks_machines")) { bulb.setCreativeTab(tab); tab.compatibility = bulb; }
    }
    private static final class Tab extends CreativeTabs {
        private final JsonObject data; private final String name; private Item compatibility;
        Tab(JsonObject data) { super("sculks_of_arda." + data.get("id").getAsString()); this.data = data; name = data.get("id").getAsString(); }
        @Override public ItemStack createIcon() { return new ItemStack(LegacyContent.item(data.get("icon").getAsString())); }
        @Override @SideOnly(Side.CLIENT) public String getTranslationKey() { return "item_group.sculks_of_arda." + name; }
        @Override @SideOnly(Side.CLIENT) public void displayAllRelevantItems(NonNullList<ItemStack> stacks) {
            for (JsonElement element : data.getAsJsonArray("items")) stacks.add(new ItemStack(LegacyContent.item(element.getAsString())));
            if (compatibility != null) stacks.add(new ItemStack(compatibility));
        }
    }
}
