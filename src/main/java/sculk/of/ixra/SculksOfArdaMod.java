package sculk.of.ixra;

import net.minecraftforge.fml.common.*;
import net.minecraftforge.fml.common.event.*;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import org.apache.logging.log4j.Logger;
import sculk.of.ixra.combat.LegacyCombat;
import sculk.of.ixra.compat.FfdCompatibility;
import sculk.of.ixra.compat.CompatibilityLoot;
import sculk.of.ixra.content.*;
import sculk.of.ixra.entity.LegacyEntities;
import sculk.of.ixra.proxy.CommonProxy;
import sculk.of.ixra.world.LegacyWorld;

import java.io.File;

@Mod(modid = SculksOfArdaMod.MODID, name = "Arda's Sculks Legacy", version = SculksOfArdaMod.VERSION,
        acceptedMinecraftVersions = "[1.12.2]",
        // The published 3.0.31 jar still reports 3.0.30 in its @Mod annotation.
        dependencies = "required-after:forge@[14.23.5.2859,);required-after:sculk_core@[1.0.0,2.0.0);required-after:farmers_future_delight@[1.6.1,);required-after:geckolib3@[3.0.30,4.0.0);after:jei")
public final class SculksOfArdaMod {
    static { net.minecraftforge.fluids.FluidRegistry.enableUniversalBucket(); }
    public static final String MODID = "sculks_of_arda";
    public static final String VERSION = BuildInfo.VERSION;
    @Mod.Instance(MODID) public static SculksOfArdaMod INSTANCE;
    @SidedProxy(clientSide = "sculk.of.ixra.proxy.ClientProxy", serverSide = "sculk.of.ixra.proxy.CommonProxy")
    public static CommonProxy PROXY;
    public static Logger LOGGER;

    @Mod.EventHandler public void preInit(FMLPreInitializationEvent event) {
        LOGGER = event.getModLog();
        software.bernie.geckolib3.GeckoLib.initialize();
        FfdCompatibility.preInit();
        CompatibilityLoot.init();
        LegacyMachines.register();
        LegacyEntities.register();
        LegacyCombat.register();
        LegacyWaterlogging.preInit();
        LegacyWorld.preInit(new File(event.getModConfigurationDirectory(), "sculks_of_arda.cfg"));
        NetworkRegistry.INSTANCE.registerGuiHandler(this, new LegacyGuiHandler());
        PROXY.preInit();
    }
    @Mod.EventHandler public void init(FMLInitializationEvent event) {
        sculk.core.api.SculkPortalActivators.register(new net.minecraft.util.ResourceLocation(MODID,"sculk_world"),
                stack -> stack.getItem()==LegacyContent.item("sculk_world"), (player,stack) -> stack.damageItem(1,player));
        LegacyOreDictionary.init();
        FfdCompatibility.validateHandoffs();
        sculk.of.ixra.compat.FutureMcBlastingBridge.init();
        LegacyWorld.init(); PROXY.init();
    }
    @Mod.EventHandler public void postInit(FMLPostInitializationEvent event) {
        LegacyRecipes.init();
        LegacyVillagers.init();
        LegacyFlowerEffects.init();
        LegacyTabs.assign();
        LOGGER.info("Loaded {} AS blocks and {} AS items with FFD {}", LegacyContent.BLOCKS.size(), LegacyContent.ITEMS.size(), Loader.instance().getIndexedModList().get("farmers_future_delight").getVersion());
    }
    @Mod.EventHandler public void serverStarting(FMLServerStartingEvent event) { LegacyWorld.serverStarting(event); }
}
