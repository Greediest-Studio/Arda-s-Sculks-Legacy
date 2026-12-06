package sculk.of.ixra.client.entity;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.input.Keyboard;
import sculk.of.ixra.combat.LegacyCombat;

public final class LegacyCombatClient {
    private static final KeyBinding SONIC=new KeyBinding("key.sculks_of_arda.sonic_boom_button",Keyboard.KEY_R,"key.categories.gameplay");
    private static final KeyBinding FEELINGS=new KeyBinding("key.sculks_of_arda.warden_feelings_button",Keyboard.KEY_H,"key.categories.gameplay");
    private LegacyCombatClient(){ }
    public static void register(){ClientRegistry.registerKeyBinding(SONIC);ClientRegistry.registerKeyBinding(FEELINGS);MinecraftForge.EVENT_BUS.register(new LegacyCombatClient());}
    @SubscribeEvent public void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END)return;
        Minecraft mc=Minecraft.getMinecraft();
        if(mc.player==null||mc.currentScreen!=null)return;
        while(SONIC.isPressed())LegacyCombat.NETWORK.sendToServer(new LegacyCombat.AbilityMessage(0));
        while(FEELINGS.isPressed())LegacyCombat.NETWORK.sendToServer(new LegacyCombat.AbilityMessage(1));
    }
    @SubscribeEvent public void overlay(RenderGameOverlayEvent.Post event){
        Minecraft mc=Minecraft.getMinecraft();
        if(event.getType()!=RenderGameOverlayEvent.ElementType.ALL||mc.player==null||!mc.player.isPotionActive(LegacyCombat.WARDEN_POWER))return;
        int width=event.getResolution().getScaledWidth(),height=event.getResolution().getScaledHeight();
        GlStateManager.disableDepth();GlStateManager.depthMask(false);GlStateManager.enableBlend();GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,GlStateManager.SourceFactor.ONE,GlStateManager.DestFactor.ZERO);GlStateManager.color(1,1,1,1);
        mc.getTextureManager().bindTexture(new ResourceLocation("sculks_of_arda","textures/screens/wardenvision4.png"));Gui.drawModalRectWithCustomSizedTexture(0,0,0,0,width,height,width,height);
        GlStateManager.depthMask(true);GlStateManager.enableDepth();GlStateManager.disableBlend();GlStateManager.color(1,1,1,1);
    }
}
