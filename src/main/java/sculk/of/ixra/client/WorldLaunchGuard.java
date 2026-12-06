package sculk.of.ixra.client;

import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.storage.ISaveFormat;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import sculk.of.ixra.SculksOfArdaMod;
import sculk.of.ixra.world.LegacyWorld;
import xy177.farmersfuturedelight.core.FFDHeightHooks;

/** Reject a selected unsupported world before Minecraft creates a save handler or server. */
@SideOnly(Side.CLIENT)
public final class WorldLaunchGuard {
    private WorldLaunchGuard() { }

    public static boolean allowLaunch(Minecraft minecraft, String folder, @Nullable WorldSettings settings) {
        WorldType type;
        try { type = selectedType(minecraft.getSaveLoader(), folder, settings); }
        catch (RuntimeException exception) {
            showError(minecraft, "无法读取所选世界的信息。\n" + configurationMessage(null));
            return false;
        }
        if (type != null && (FFDHeightHooks.WORLD_TYPE_NAME.equals(type.getName()) || LegacyWorld.hasDeepCavesDimension())) return true;
        showError(minecraft, configurationMessage(type));
        return false;
    }

    /** ISaveFormat.getWorldInfo reads level metadata without constructing a write-capable SaveHandler. */
    @Nullable
    public static WorldType selectedType(ISaveFormat saves, String folder, @Nullable WorldSettings settings) {
        if (settings != null) return settings.getTerrainType();
        WorldInfo info = saves.getWorldInfo(folder);
        return info == null ? null : info.getTerrainType();
    }

    private static String configurationMessage(@Nullable WorldType type) {
        return "W02 · 此世界需要 FFD 洞穴与山崖世界类型，或有效的 FFD 深洞维度。\n"
                + "你需要将此配置改为true或auto\n"
                + "config/farmers_future_delight/deep_caves/enabled.cfg：general.enabled=true\n"
                + "FFD worldgen.deepCavesDimensionId 必须是空闲且已注册的深洞编号。\n"
                + "AS world.ffdDeepCavesDimensionId=0 可跟随 FFD；当前编号：" + LegacyWorld.FFD_DEEP_CAVES_DIMENSION_ID + "。\n"
                + "所选世界类型：" + (type == null ? "无法读取" : type.getName()) + "。也可返回并选择 FFD 洞穴与山崖世界类型。";
    }

    private static void showError(Minecraft minecraft, String message) {
        if (SculksOfArdaMod.LOGGER != null) SculksOfArdaMod.LOGGER.error(message);
        Runnable display = () -> minecraft.displayGuiScreen(new WorldCompatibilityScreen(message));
        if (minecraft.isCallingFromMinecraftThread()) display.run();
        else minecraft.addScheduledTask(display);
    }
}
