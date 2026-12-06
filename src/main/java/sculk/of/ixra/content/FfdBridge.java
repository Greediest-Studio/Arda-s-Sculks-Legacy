package sculk.of.ixra.content;

import net.minecraft.block.SoundType;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

/** Registry/API integration with the required FFD installation, without packaging its classes. */
public final class FfdBridge {
    private FfdBridge() {}
    public static ItemStack resolve(String modernId) {
        try {
            return ((ItemStack) Class.forName("xy177.farmersfuturedelight.common.registry.FFDModernItemLookup")
                    .getMethod("resolve", String.class).invoke(null, modernId)).copy();
        } catch (ReflectiveOperationException e) { throw new IllegalStateException("FFD 1.6.1 modern item lookup is required", e); }
    }
    public static SoundType sound(String kind) {
        try { return (SoundType) SoundType.class.getField(kind).get(null); }
        catch (ReflectiveOperationException ignored) {
            try { return (SoundType) Class.forName("xy177.farmersfuturedelight.common.registry.FFDSounds").getField(kind).get(null); }
            catch (ReflectiveOperationException absent) { /* Some modern sound families have no public FFD constant. */ }
            String type = kind.toLowerCase(java.util.Locale.ROOT);
            SoundEvent[] events = new SoundEvent[5];
            String[] actions = {"break", "step", "place", "hit", "fall"};
            for (int i = 0; i < 5; i++) {
                events[i] = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("farmers_future_delight", "block." + type + "." + actions[i]));
                if (events[i] == null) return SoundType.STONE;
            }
            return new SoundType(1, 1, events[0], events[1], events[2], events[3], events[4]);
        }
    }
}
