package sculk.of.ixra.client.entity;

import net.minecraft.client.model.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.entity.layers.LayerRenderer;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.fml.client.registry.RenderingRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import sculk.of.ixra.entity.*;

@Mod.EventBusSubscriber(modid="sculks_of_arda", value=Side.CLIENT)
public final class LegacyEntityRenderers {
    private LegacyEntityRenderers() { }
    public static void register() {
        RenderingRegistry.registerEntityRenderingHandler(FireproofItemEntity.class,manager->new RenderEntityItem(manager,net.minecraft.client.Minecraft.getMinecraft().getRenderItem()));
        geo(SculkBoss1TEntity.class,"sculkgolembossreloaded",3.7F);
        geo(SculkCreeperEntity.class,"sculkcreeperanimation",1);
        geo(SculkCreakingEntity.class,"sculkcreaking",1.1F);
        geo(SculkSkeletonEntity.class,"sculkskeleton",1.1F);
        geo(SculkEndermanEntity.class,"sculkenderman",1);
        geo(AgileSlimeEntity.class,"sculkslime",2.6F);
        geo(TinyAgileSlimeEntity.class,"sculkslime",1.2F);
        geo(RadioactiveWardenEntity.class,"radioactivewarden",.8F);
        geo(ShadowHunterEntity.class,"shadowhunter",1);
        RenderingRegistry.registerEntityRenderingHandler(SculkFoxEntity.class, manager->new LivingRenderer<>(manager,new FoxModel(),1));
        RenderingRegistry.registerEntityRenderingHandler(SculkFishEntity.class, manager->new LivingRenderer<>(manager,FfdSculkAnimations.createSalmonModel(),1));
        RenderingRegistry.registerEntityRenderingHandler(SculkGhostEntity.class, manager->new LivingRenderer<>(manager,new GhostModel(),.8F));
        RenderingRegistry.registerEntityRenderingHandler(SculkArrowEntity.class, ArrowRenderer::new);
    }
    private static <T extends EntityLiving & SculkGeoAnimated> void geo(Class<T> type,String file,float size) {
        RenderingRegistry.registerEntityRenderingHandler(type,manager->new SculkGeckoRenderer<>(manager,file,size));
    }
    static ResourceLocation texture(String file){return new ResourceLocation("sculks_of_arda","textures/entities/"+file+".png");}
    @SubscribeEvent public static void models(ModelRegistryEvent event) {
        for(net.minecraft.item.Item egg:LegacyEntities.EGGS.values())ModelLoader.setCustomModelResourceLocation(egg,0,new net.minecraft.client.renderer.block.model.ModelResourceLocation(egg.getRegistryName(),"inventory"));
    }
    private static final class LivingRenderer<T extends EntityLiving> extends RenderLiving<T> {
        private final float size;
        private boolean bodyEmissionEnabled = true;
        LivingRenderer(RenderManager manager,ModelBase model,float size) {
            super(manager,model,.5F);this.size=size;
            if(model instanceof ModelBiped){
                // HumanoidMobRenderer supplies these before the source ghost's armor layer.
                addLayer(new net.minecraft.client.renderer.entity.layers.LayerCustomHead(((ModelBiped)model).bipedHead));
                addLayer(new net.minecraft.client.renderer.entity.layers.LayerElytra(this));
                addLayer(new net.minecraft.client.renderer.entity.layers.LayerHeldItem(this));
                addLayer(new net.minecraft.client.renderer.entity.layers.LayerBipedArmor(this));
            }
            // Brightness correction uses the base texture; no separate glow
            // masks or additive source-texture overlays are rendered.
            addLayer(new ShaderBodyLayer<>(this));
        }
        @Override protected ResourceLocation getEntityTexture(T entity){return texture(((SculkAnimated)entity).getTexture());}
        private void bindBaseTexture(T entity){bindEntityTexture(entity);}
        private boolean outlined(){return renderOutlines;}
        @Override public void doRender(T entity,double x,double y,double z,float yaw,float partial){
            float lightX=OpenGlHelper.lastBrightnessX,lightY=OpenGlHelper.lastBrightnessY;
            float displayX=lightX;
            if(entity.world.provider instanceof sculk.core.world.SculkWorldProvider){
                displayX=Math.max(displayX,sculk.of.ixra.world.LegacyWorld.MINIMUM_ENTITY_BLOCK_LIGHT*16F);
                // Entity shaders may bypass Minecraft's night-vision lightmap.
                // Retain that real player effect in this skyless dimension;
                // without it the base material still follows ordinary light.
                net.minecraft.client.Minecraft client=net.minecraft.client.Minecraft.getMinecraft();
                if(client.player!=null&&client.player.isPotionActive(net.minecraft.init.MobEffects.NIGHT_VISION)){
                    net.minecraft.potion.PotionEffect vision=client.player.getActivePotionEffect(net.minecraft.init.MobEffects.NIGHT_VISION);
                    float strength=vision==null||vision.getDuration()>200?1F:.7F+MathHelper.sin((vision.getDuration()-partial)*(float)Math.PI*.2F)*.3F;
                    displayX=Math.max(displayX,strength*240F);
                }
            }
            try{
                OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit,displayX,lightY);
                super.doRender(entity,x,y,z,yaw,partial);
            }finally{OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit,lightX,lightY);}
        }
        @Override protected void preRenderCallback(T entity,float partial){GlStateManager.scale(size,size,size);}
        @Override protected float getDeathMaxRotation(T entity){return 90F;}
        @Override protected void applyRotations(T entity,float age,float yaw,float partial){
            super.applyRotations(entity,age,yaw,partial);
            if(entity instanceof SculkFishEntity){
                float amplitude=entity.isInWater()?1F:1.3F,speed=entity.isInWater()?1F:1.7F;
                GlStateManager.rotate(amplitude*4.3F*MathHelper.sin(speed*.6F*age),0,1,0);
                if(!entity.isInWater()){GlStateManager.translate(.2F,.1F,0);GlStateManager.rotate(90,0,0,1);}
            }
        }
    }
    /** Upstream HumanoidModel uses the player atlas, including separate left limbs. */
    private static final class GhostModel extends ModelBiped {
        GhostModel(){
            super(0,0,64,64);
            bipedLeftArm=new ModelRenderer(this,32,48);
            bipedLeftArm.addBox(-1,-2,-2,4,12,4);
            bipedLeftArm.setRotationPoint(5,2,0);
            bipedLeftLeg=new ModelRenderer(this,16,48);
            bipedLeftLeg.addBox(-2,0,-2,4,12,4);
            bipedLeftLeg.setRotationPoint(1.9F,12,0);
        }
        @Override public void render(Entity entity,float swing,float amount,float age,float yaw,float pitch,float scale){
            GlStateManager.pushMatrix();
            try{
                // Modern HumanoidModel carries crouching in its part pivots.
                // Cancel ModelBiped's additional whole-body crouch translation.
                if(!isChild&&entity.isSneaking())GlStateManager.translate(0,-.2F,0);
                super.render(entity,swing,amount,age,yaw,pitch,scale);
            }finally{GlStateManager.popMatrix();}
        }
        @Override public void setRotationAngles(float swing,float amount,float age,float yaw,float pitch,float scale,Entity entity){
            // The native attack/idle/walk equations are shared with HumanoidModel.
            // Retain its modern leg offsets rather than the old biped's straight legs.
            super.setRotationAngles(swing,amount,age,yaw,pitch,scale,entity);
            if(!isRiding){
                bipedRightLeg.rotateAngleY=.005F;bipedRightLeg.rotateAngleZ=.005F;
                bipedLeftLeg.rotateAngleY=-.005F;bipedLeftLeg.rotateAngleZ=-.005F;
            }
            if(isSneak){
                bipedRightLeg.rotationPointY=12.2F;bipedLeftLeg.rotationPointY=12.2F;
                bipedHead.rotationPointY=4.2F;bipedBody.rotationPointY=3.2F;
                bipedRightArm.rotationPointY=5.2F;bipedLeftArm.rotationPointY=5.2F;
            }else{
                bipedRightLeg.rotationPointZ=0;bipedLeftLeg.rotationPointZ=0;
                bipedBody.rotationPointY=0;bipedRightArm.rotationPointY=2;bipedLeftArm.rotationPointY=2;
            }
            copyModelAngles(bipedHead,bipedHeadwear);
        }
    }
    /** Preserve the successful base-texture brightness correction on shader setups. */
    private static final class ShaderBodyLayer<T extends EntityLiving> implements LayerRenderer<T>{
        private final LivingRenderer<T> renderer;
        private final java.nio.FloatBuffer color=org.lwjgl.BufferUtils.createFloatBuffer(16);
        ShaderBodyLayer(LivingRenderer<T> renderer){this.renderer=renderer;}
        @Override public void doRenderLayer(T entity,float swing,float amount,float partial,float age,float yaw,float pitch,float scale){
            float strength=sculk.of.ixra.world.LegacyWorld.SHADER_ENTITY_EMISSIVE_STRENGTH;
            if(strength<=0F||!renderer.bodyEmissionEnabled||entity.isInvisible()||renderer.outlined()||!ShaderEmissivePass.available())return;
            float lightX=OpenGlHelper.lastBrightnessX,lightY=OpenGlHelper.lastBrightnessY;
            color.clear();
            GL11.glGetFloat(GL11.GL_CURRENT_COLOR,color);
            boolean alpha=GL11.glIsEnabled(GL11.GL_ALPHA_TEST),lighting=GL11.glIsEnabled(GL11.GL_LIGHTING);
            boolean blend=GL11.glIsEnabled(GL11.GL_BLEND),depth=GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
            int sourceRgb=GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB),destinationRgb=GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
            int sourceAlpha=GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA),destinationAlpha=GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
            try(ShaderEmissivePass ignored=ShaderEmissivePass.begin()){
                renderer.bindBaseTexture(entity);
                GlStateManager.enableBlend();GlStateManager.disableAlpha();GlStateManager.disableLighting();GlStateManager.depthMask(false);
                GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.ONE,GlStateManager.DestFactor.ONE,
                        GlStateManager.SourceFactor.ZERO,GlStateManager.DestFactor.ONE);
                OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit,240,240);
                GlStateManager.color(strength,entity.hurtTime>0?strength*.35F:strength,entity.hurtTime>0?strength*.35F:strength,1F);
                renderer.getMainModel().render(entity,swing,amount,age,yaw,pitch,scale);
            }finally{
                OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit,lightX,lightY);
                GlStateManager.color(color.get(0),color.get(1),color.get(2),color.get(3));GlStateManager.depthMask(depth);
                GlStateManager.tryBlendFuncSeparate(sourceRgb,destinationRgb,sourceAlpha,destinationAlpha);
                if(alpha)GlStateManager.enableAlpha();else GlStateManager.disableAlpha();
                if(lighting)GlStateManager.enableLighting();else GlStateManager.disableLighting();
                if(blend)GlStateManager.enableBlend();else GlStateManager.disableBlend();
            }
        }
        @Override public boolean shouldCombineTextures(){return false;}
    }
    /** Exact Blockbench cube dimensions, UVs and animation from upstream Modelsculkfox. */
    private static final class FoxModel extends ModelBase {
        final ModelRenderer body,head,tail;final ModelRenderer[] legs=new ModelRenderer[4];
        private float partial;
        FoxModel(){
            textureWidth=48;textureHeight=32;
            body=part(24,15,-3,-3,-3,6,11,6,0,16,0);body.rotateAngleX=1.5708F;
            head=part(1,5,-4,-2,-6,8,6,6,0,16,-3);
            head.setTextureOffset(8,1).addBox(-4,-4,-5,2,2,1);head.setTextureOffset(15,1).addBox(2,-4,-5,2,2,1);head.setTextureOffset(6,18).addBox(-2,2,-9,4,2,3);
            legs[0]=part(13,24,-.005F,0,-1,2,6,2,-3,18,6);legs[1]=part(4,24,.005F,0,-1,2,6,2,1,18,6);
            legs[2]=part(13,24,-.005F,0,-1,2,6,2,-3,18,-1);legs[3]=part(4,24,.005F,0,-1,2,6,2,1,18,-1);
            tail=part(30,0,-2,1,-2.25F,4,9,5,0,16,7);tail.rotateAngleX=1.5708F;
        }
        ModelRenderer part(int u,int v,float x,float y,float z,int w,int h,int d,float px,float py,float pz){ModelRenderer part=new ModelRenderer(this,u,v);part.addBox(x,y,z,w,h,d);part.setRotationPoint(px,py,pz);return part;}
        @Override public void setLivingAnimations(net.minecraft.entity.EntityLivingBase entity,float swing,float amount,float partial){this.partial=partial;}
        @Override public void setRotationAngles(float swing,float amount,float age,float yaw,float pitch,float scale,Entity entity){
            FfdSculkAnimations.copyFoxPose((EntityLiving)entity,head,body,tail,legs,swing,amount,age,yaw,pitch,partial);
        }
        @Override public void render(Entity entity,float swing,float amount,float age,float yaw,float pitch,float scale){
            setRotationAngles(swing,amount,age,yaw,pitch,scale,entity);
            body.render(scale);head.render(scale);tail.render(scale);for(ModelRenderer leg:legs)leg.render(scale);
        }
    }
    private static final class ArrowRenderer extends Render<SculkArrowEntity>{
        final ModelRenderer body;
        ArrowRenderer(RenderManager manager){
            super(manager);ModelBase model=new ModelBase(){};model.textureWidth=32;model.textureHeight=32;body=new ModelRenderer(model,0,0);
            body.addBox(-8,-2.5F,0,16,5,0);body.addBox(-7,-2.5F,-2.5F,0,5,5);body.setTextureOffset(-5,0).addBox(-8,0,-2.5F,16,0,5);
            body.setRotationPoint(0,21.5F,0);body.rotateAngleX=3.1416F;body.rotateAngleZ=-1.5708F;
        }
        @Override protected ResourceLocation getEntityTexture(SculkArrowEntity arrow){return texture("arrow");}
        @Override public void doRender(SculkArrowEntity arrow,double x,double y,double z,float yaw,float partial){
            boolean culling=GL11.glIsEnabled(GL11.GL_CULL_FACE);
            bindEntityTexture(arrow);GlStateManager.pushMatrix();
            try{
                GlStateManager.translate(x,y,z);
                GlStateManager.rotate(arrow.prevRotationYaw+(arrow.rotationYaw-arrow.prevRotationYaw)*partial-90,0,1,0);GlStateManager.rotate(90+arrow.prevRotationPitch+(arrow.rotationPitch-arrow.prevRotationPitch)*partial,0,0,1);
                GlStateManager.disableCull();body.render(.0625F);
            }finally{if(culling)GlStateManager.enableCull();else GlStateManager.disableCull();GlStateManager.popMatrix();}
            super.doRender(arrow,x,y,z,yaw,partial);
        }
    }
}
