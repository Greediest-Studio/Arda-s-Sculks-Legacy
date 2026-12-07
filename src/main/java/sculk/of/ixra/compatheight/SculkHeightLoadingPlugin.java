package sculk.of.ixra.compatheight;
import java.util.Map;
import net.minecraftforge.fml.relauncher.IFMLLoadingPlugin;
/** AS-only template and world-selection guards. Shared height/population belong to Core. */
@IFMLLoadingPlugin.Name("Arda Sculk Content Compatibility")
@IFMLLoadingPlugin.MCVersion("1.12.2")
@IFMLLoadingPlugin.SortingIndex(1002)
@IFMLLoadingPlugin.TransformerExclusions("sculk.of.ixra.compatheight.")
public final class SculkHeightLoadingPlugin implements IFMLLoadingPlugin {
    public String[] getASMTransformerClass() { return new String[]{"sculk.of.ixra.compatheight.SculkTemplateTransformer", "sculk.of.ixra.compatheight.SculkWorldLaunchTransformer", "sculk.of.ixra.compatheight.SculkTileWorkTransformer"}; }
    public String getModContainerClass() { return null; }
    public String getSetupClass() { return null; }
    public void injectData(Map<String,Object> data) { }
    public String getAccessTransformerClass() { return null; }
}
