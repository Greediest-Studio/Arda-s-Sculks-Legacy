package sculk.of.ixra.compat;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonSerializationContext;
import java.util.Random;
import net.minecraft.item.ItemStack;
import net.minecraft.util.JsonUtils;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.storage.loot.LootContext;
import net.minecraft.world.storage.loot.LootTableList;
import net.minecraft.world.storage.loot.conditions.LootCondition;
import net.minecraft.world.storage.loot.functions.LootFunction;
import net.minecraft.world.storage.loot.functions.LootFunctionManager;

/** Loot adaptation is confined to AS tables, including its native treasure chest. */
public final class CompatibilityLoot {
    public static final ResourceLocation BURIED_TREASURE = new ResourceLocation("sculks_of_arda", "chests/buried_treasure");
    private static boolean initialized;
    private CompatibilityLoot() { }

    public static void init() {
        if (initialized) return;
        LootFunctionManager.registerFunction(new EffectiveItem.Serializer());
        LootTableList.register(BURIED_TREASURE);
        initialized = true;
    }

    /** Missing/disabled rewards are removed instead of returning a placeholder. */
    public static final class EffectiveItem extends LootFunction {
        private final String item;
        private EffectiveItem(LootCondition[] conditions, String item) {
            super(conditions);
            this.item = item;
        }

        @Override public ItemStack apply(ItemStack input, Random random, LootContext context) {
            if (input.isEmpty()) return ItemStack.EMPTY;
            return FfdCompatibility.resolveStack(item, input.getCount(), null);
        }

        public static final class Serializer extends LootFunction.Serializer<EffectiveItem> {
            public Serializer() {
                super(new ResourceLocation("sculks_of_arda", "effective_item"), EffectiveItem.class);
            }

            @Override public void serialize(JsonObject object, EffectiveItem function, JsonSerializationContext context) {
                object.addProperty("item", function.item);
            }

            @Override public EffectiveItem deserialize(JsonObject object, JsonDeserializationContext context, LootCondition[] conditions) {
                String item = JsonUtils.getString(object, "item");
                if (item.indexOf(':') < 0) item = "minecraft:" + item;
                return new EffectiveItem(conditions, item);
            }
        }
    }
}
