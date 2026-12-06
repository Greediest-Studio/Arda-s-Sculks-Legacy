package sculk.of.ixra.content;

import net.minecraft.block.Block;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.IBlockState;
import java.lang.reflect.*;
import xy177.farmersfuturedelight.common.FFDConfig;

/** FFD handles fluid simulation and rendering; these custom blocks retain their own metadata. */
public final class LegacyWaterlogging {
    public static final PropertyBool WATERLOGGED = PropertyBool.create("waterlogged");
    private static Method renderBlock;
    private LegacyWaterlogging() {}
    public static void preInit() {
        if(!FFDConfig.isWaterloggingEnabled())return;
        try {
            Class<?> api = Class.forName("xy177.farmersfuturedelight.api.WaterloggedBlockApi");
            Class<?> adapter = Class.forName(api.getName() + "$Adapter");
            renderBlock = api.getMethod("registerRenderedBlock", Block.class);
            Object bridge = Proxy.newProxyInstance(adapter.getClassLoader(), new Class<?>[]{adapter}, (proxy, method, arguments) -> {
                if (method.getName().equals("toString")) return "ArdasSculksWaterlogging";
                if (method.getName().equals("hashCode")) return System.identityHashCode(proxy);
                if (method.getName().equals("equals")) return proxy == arguments[0];
                IBlockState state = (IBlockState) arguments[0];
                switch (method.getName()) {
                    case "matches": return state.getPropertyKeys().contains(WATERLOGGED);
                    case "isWaterlogged": return state.getValue(WATERLOGGED);
                    case "withWaterlogged":
                        boolean wet = (Boolean) arguments[1];
                        if (wet && state.getBlock() instanceof LegacyBlocks.Slab && state.getValue(LegacyBlocks.Slab.TYPE) == LegacyBlocks.SlabType.DOUBLE) return null;
                        return state.withProperty(WATERLOGGED, wet);
                    default: throw new UnsupportedOperationException(method.getName());
                }
            });
            api.getMethod("registerAdapter", adapter).invoke(null, bridge);
        } catch (ReflectiveOperationException failure) { throw new IllegalStateException("FFD waterlogging API is required", failure); }
    }
    public static void register(Block block) {
        if (!FFDConfig.isWaterloggingEnabled() || !block.getDefaultState().getPropertyKeys().contains(WATERLOGGED)) return;
        try { renderBlock.invoke(null, block); }
        catch (ReflectiveOperationException failure) { throw new IllegalStateException("Cannot register water rendering for " + block, failure); }
    }
}
