package sculk.of.ixra.client.entity;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelVillager;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.entity.layers.*;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.block.BlockBed;
import net.minecraft.block.state.IBlockState;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import sculk.of.ixra.content.LegacyVillagers;
import xy177.farmersfuturedelight.common.FFDConfig;

/** Uses FFD's modern villager UV layout so the original transparent profession skin fits. */
@Mod.EventBusSubscriber(modid="sculks_of_arda",value=Side.CLIENT)
public final class LegacyVillagerRenderer extends RenderLiving<EntityVillager> {
    private static LegacyVillagerRenderer adult,baby;
    private static final String[] BADGES={"stone","iron","gold","emerald","diamond"};
    private static final String CLIENT_STATE="farmers_future_delight:villager_client_state";
    private LegacyVillagerRenderer(RenderManager manager,boolean baby){
        super(manager,model(baby),baby?.25F:.5F);
        addLayer(new LayerCustomHead(((ModelVillager)getMainModel()).villagerHead));
        addLayer(new LayerRenderer<EntityVillager>(){
            @Override public void doRenderLayer(EntityVillager villager,float swing,float amount,float partial,float age,float yaw,float pitch,float scale){
                if(villager.isChild()||villager.isInvisible())return;
                GlStateManager.enablePolygonOffset();
                try{
                    GlStateManager.doPolygonOffset(0,-1);bindTexture(new ResourceLocation("sculks_of_arda","textures/entity/villager/profession/dark_villager.png"));
                    getMainModel().render(villager,swing,amount,age,yaw,pitch,scale);
                    if(!FFDConfig.modernVillagerSystem)return;
                    int level=Math.max(1,Math.min(5,villager.getEntityData().getCompoundTag(CLIENT_STATE).getInteger("level")));
                    GlStateManager.doPolygonOffset(0,-2);bindTexture(new ResourceLocation("farmers_future_delight","textures/entity/villager/profession_level/"+BADGES[level-1]+".png"));
                    getMainModel().render(villager,swing,amount,age,yaw,pitch,scale);
                }finally{GlStateManager.doPolygonOffset(0,0);GlStateManager.disablePolygonOffset();}
            }
            @Override public boolean shouldCombineTextures(){return true;}
        });
    }
    private static ModelVillager model(boolean baby){
        try{return (ModelVillager)Class.forName("xy177.farmersfuturedelight.client.render.ModelModernVillager").getConstructor(boolean.class).newInstance(baby);}
        catch(ReflectiveOperationException error){throw new IllegalStateException("FFD modern villager model is required",error);}
    }
    @SubscribeEvent(priority=EventPriority.LOW) public static void render(RenderLivingEvent.Pre<?> event){
        if(!(event.getEntity() instanceof EntityVillager)||event.getRenderer().getClass()!=RenderVillager.class)return;
        EntityVillager villager=(EntityVillager)event.getEntity();if(villager.getProfessionForge()!=LegacyVillagers.DARK_VILLAGER)return;
        if(villager.isChild()&&!FFDConfig.modernBabyModels)return;
        if(villager.isChild()){if(baby==null)baby=new LegacyVillagerRenderer(Minecraft.getMinecraft().getRenderManager(),true);}
        else if(adult==null)adult=new LegacyVillagerRenderer(Minecraft.getMinecraft().getRenderManager(),false);
        event.setCanceled(true);(villager.isChild()?baby:adult).doRender(villager,event.getX(),event.getY(),event.getZ(),villager.rotationYaw,event.getPartialRenderTick());
    }
    @Override protected ResourceLocation getEntityTexture(EntityVillager villager){return new ResourceLocation("farmers_future_delight","textures/entity/villager/"+(villager.isChild()?"villager_baby":"villager")+".png");}
    @Override protected void preRenderCallback(EntityVillager villager,float partial){if(!villager.isChild())GlStateManager.scale(.9375F,.9375F,.9375F);}
    @Override protected void applyRotations(EntityVillager villager,float age,float yaw,float partial){
        net.minecraft.nbt.NBTTagCompound state=villager.getEntityData().getCompoundTag(CLIENT_STATE);
        if(!FFDConfig.modernVillagerSystem||!state.getBoolean("sleeping")||villager.deathTime>0){super.applyRotations(villager,age,yaw,partial);return;}
        IBlockState bed=villager.world.getBlockState(BlockPos.fromLong(state.getLong("home")));
        EnumFacing facing=bed.getBlock() instanceof BlockBed?bed.getValue(BlockBed.FACING):EnumFacing.NORTH;
        float head=(villager.isChild()?.81F:1.62F)-.1F;GlStateManager.translate(-facing.getXOffset()*head,0,-facing.getZOffset()*head);
        GlStateManager.rotate(facing==EnumFacing.SOUTH?90:facing==EnumFacing.WEST?0:facing==EnumFacing.NORTH?270:180,0,1,0);GlStateManager.rotate(90,0,0,1);GlStateManager.rotate(270,0,1,0);
    }
}
