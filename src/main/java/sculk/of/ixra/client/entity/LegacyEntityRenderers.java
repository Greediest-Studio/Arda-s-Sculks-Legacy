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
        geo(SculkBoss1TEntity.class,"sculkgolembossreloaded","sculkbossstextureparlama",3.7F);
        geo(SculkCreeperEntity.class,"sculkcreeperanimation","sculkcreeper_glow",1);
        geo(SculkCreakingEntity.class,"sculkcreaking","sculkcrakingglow",1.1F);
        geo(SculkSkeletonEntity.class,"sculkskeleton","2skeletonsculkglow",1.1F);
        geo(SculkEndermanEntity.class,"sculkenderman","sculkendermanglowing",1);
        geo(AgileSlimeEntity.class,"sculkslime","agile_slime_glow",2.6F);
        geo(TinyAgileSlimeEntity.class,"sculkslime","agile_slime_glow",1.2F);
        geo(RadioactiveWardenEntity.class,"radioactivewarden","radioactivewardenglow",.8F);
        geo(ShadowHunterEntity.class,"shadowhunter","shadowhuntertextureglowing",1);
        RenderingRegistry.registerEntityRenderingHandler(SculkFoxEntity.class, manager->new LivingRenderer<>(manager,new FoxModel(),"snow_foxp",1));
        RenderingRegistry.registerEntityRenderingHandler(SculkFishEntity.class, manager->new LivingRenderer<>(manager,new FishModel(),"sculkfishglow",1));
        RenderingRegistry.registerEntityRenderingHandler(SculkGhostEntity.class, manager->new LivingRenderer<>(manager,new ModelBiped(0,0,64,64),"2sculkghost",.8F));
        RenderingRegistry.registerEntityRenderingHandler(SculkArrowEntity.class, ArrowRenderer::new);
    }
    private static <T extends EntityLiving> void geo(Class<T> type,String file,String glow,float size) {
        RenderingRegistry.registerEntityRenderingHandler(type,manager->new LivingRenderer<>(manager,new LegacyGeoModel(file),glow,size));
    }
    static ResourceLocation texture(String file){return new ResourceLocation("sculks_of_arda","textures/entities/"+file+".png");}
    @SubscribeEvent public static void models(ModelRegistryEvent event) {
        for(net.minecraft.item.Item egg:LegacyEntities.EGGS.values())ModelLoader.setCustomModelResourceLocation(egg,0,new net.minecraft.client.renderer.block.model.ModelResourceLocation(egg.getRegistryName(),"inventory"));
    }
    private static final class LivingRenderer<T extends EntityLiving> extends RenderLiving<T> {
        private final float size;
        private final ResourceLocation slimeGlow;
        private boolean glowEnabled = true;
        LivingRenderer(RenderManager manager,ModelBase model,String glow,float size) {
            super(manager,model,.5F);this.size=size;
            slimeGlow="agile_slime_glow".equals(glow)?texture(glow):null;
            if(glow!=null && slimeGlow==null)addLayer(new GlowLayer<>(this,glow));
            if("2sculkghost".equals(glow)){addLayer(new CutoutLayer<>(this,"sculkghostglow"));addLayer(new net.minecraft.client.renderer.entity.layers.LayerBipedArmor(this));}
        }
        @Override protected ResourceLocation getEntityTexture(T entity){return texture(((SculkAnimated)entity).getTexture());}
        @Override protected void preRenderCallback(T entity,float partial){GlStateManager.scale(size,size,size);}
        @Override protected float getDeathMaxRotation(T entity){return entity instanceof SculkGhostEntity?90:0;}
        @Override protected void renderModel(T entity,float swing,float amount,float age,float yaw,float pitch,float scale){
            if(entity instanceof SculkGhostEntity)return;
            if(!(getMainModel() instanceof LegacyGeoModel)){super.renderModel(entity,swing,amount,age,yaw,pitch,scale);return;}
            if(slimeGlow!=null && !renderOutlines){renderSlime(entity,swing,amount,age,yaw,pitch,scale);return;}
            // Source GeoEntityRenderer uses entityTranslucent. The slime's
            // shell must blend with its separately textured inner body.
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                    GlStateManager.SourceFactor.ONE,GlStateManager.DestFactor.ZERO);
            try {super.renderModel(entity,swing,amount,age,yaw,pitch,scale);}
            finally {GlStateManager.disableBlend();}
        }
        private void renderSlime(T entity,float swing,float amount,float age,float yaw,float pitch,float scale){
            LegacyGeoModel model=(LegacyGeoModel)getMainModel();
            boolean blend=GL11.glIsEnabled(GL11.GL_BLEND),depthWrite=GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
            int sourceRgb=GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB),destinationRgb=GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
            int sourceAlpha=GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA),destinationAlpha=GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
            try {
                GlStateManager.enableBlend();
                GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                        GlStateManager.SourceFactor.ONE,GlStateManager.DestFactor.ZERO);
                // The opaque core establishes self/world occlusion before its
                // emissive pass. Vanilla still applies invisibility and hurt tint.
                model.setRootFilter("inner");
                super.renderModel(entity,swing,amount,age,yaw,pitch,scale);
                if(glowEnabled && !entity.isInvisible())renderSlimeGlow(entity,swing,amount,age,yaw,pitch,scale);
                // A translucent shell cannot hide the core's later light pass.
                // Draw it last, testing existing depth without writing shell depth.
                model.setRootFilter("outer");
                GlStateManager.depthMask(false);
                GlStateManager.enableBlend();
                GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                        GlStateManager.SourceFactor.ONE,GlStateManager.DestFactor.ZERO);
                super.renderModel(entity,swing,amount,age,yaw,pitch,scale);
                // The glow atlas leaves the shell transparent; this pass lights
                // only the source outer root's repeated eye and mouth features.
                if(glowEnabled && !entity.isInvisible())renderSlimeGlow(entity,swing,amount,age,yaw,pitch,scale);
            } finally {
                model.setRootFilter(null);
                GlStateManager.depthMask(depthWrite);
                GlStateManager.tryBlendFuncSeparate(sourceRgb,destinationRgb,sourceAlpha,destinationAlpha);
                if(blend)GlStateManager.enableBlend();else GlStateManager.disableBlend();
            }
        }
        private void renderSlimeGlow(T entity,float swing,float amount,float age,float yaw,float pitch,float scale){
            float lightX=OpenGlHelper.lastBrightnessX,lightY=OpenGlHelper.lastBrightnessY;
            boolean alpha=GL11.glIsEnabled(GL11.GL_ALPHA_TEST),lighting=GL11.glIsEnabled(GL11.GL_LIGHTING);
            boolean blend=GL11.glIsEnabled(GL11.GL_BLEND),depthWrite=GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
            int boundTexture=GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            int sourceRgb=GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB),destinationRgb=GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
            int sourceAlpha=GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA),destinationAlpha=GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
            // Hurt's texture combiner belongs to the base material. Restore it
            // before the shell, just as RenderLivingBase does around normal layers.
            unsetBrightness();
            try {
                bindTexture(slimeGlow);
                GlStateManager.enableBlend();GlStateManager.disableAlpha();GlStateManager.disableLighting();
                GlStateManager.blendFunc(GlStateManager.SourceFactor.ONE,GlStateManager.DestFactor.ONE);
                GlStateManager.depthMask(false);
                OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit,240,240);
                GlStateManager.color(1,1,1,1);
                getMainModel().render(entity,swing,amount,age,yaw,pitch,scale);
            } finally {
                OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit,lightX,lightY);
                setDoRenderBrightness(entity,age-entity.ticksExisted);
                GlStateManager.bindTexture(boundTexture);
                GlStateManager.depthMask(depthWrite);
                GlStateManager.tryBlendFuncSeparate(sourceRgb,destinationRgb,sourceAlpha,destinationAlpha);
                if(alpha)GlStateManager.enableAlpha();else GlStateManager.disableAlpha();
                if(lighting)GlStateManager.enableLighting();else GlStateManager.disableLighting();
                if(blend)GlStateManager.enableBlend();else GlStateManager.disableBlend();
            }
        }
    }
    private static final class CutoutLayer<T extends EntityLiving> implements LayerRenderer<T>{
        final LivingRenderer<T> renderer;final ResourceLocation texture;
        CutoutLayer(LivingRenderer<T> renderer,String texture){this.renderer=renderer;this.texture=texture(texture);}
        @Override public void doRenderLayer(T entity,float swing,float amount,float partial,float age,float yaw,float pitch,float scale){renderer.bindTexture(texture);renderer.getMainModel().render(entity,swing,amount,age,yaw,pitch,scale);}
        @Override public boolean shouldCombineTextures(){return false;}
    }
    private static final class GlowLayer<T extends EntityLiving> implements LayerRenderer<T> {
        private final LivingRenderer<T> renderer;private final ResourceLocation glow;
        GlowLayer(LivingRenderer<T> renderer,String glow){this.renderer=renderer;this.glow=texture(glow);}
        @Override public void doRenderLayer(T entity,float swing,float amount,float partial,float age,float yaw,float pitch,float scale){
            if(!renderer.glowEnabled)return;
            renderer.bindTexture(glow);GlStateManager.enableBlend();GlStateManager.disableAlpha();GlStateManager.blendFunc(GlStateManager.SourceFactor.ONE,GlStateManager.DestFactor.ONE);
            GlStateManager.disableLighting();GlStateManager.depthMask(!entity.isInvisible());OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit,240,240);GlStateManager.color(1,1,1,1);
            try {renderer.getMainModel().render(entity,swing,amount,age,yaw,pitch,scale);}
            finally {
                int light=entity.getBrightnessForRender();OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit,light&65535,light>>16);
                GlStateManager.enableLighting();GlStateManager.disableBlend();GlStateManager.enableAlpha();GlStateManager.depthMask(true);
            }
        }
        @Override public boolean shouldCombineTextures(){return false;}
    }
    /** Exact Blockbench cube dimensions, UVs and animation from upstream Modelsculkfox. */
    private static final class FoxModel extends ModelBase {
        final ModelRenderer body,head,tail;final ModelRenderer[] legs=new ModelRenderer[4];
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
        @Override public void render(Entity entity,float swing,float amount,float age,float yaw,float pitch,float scale){
            head.rotateAngleY=yaw*.017453292F;head.rotateAngleX=pitch*.017453292F;
            legs[0].rotateAngleX=MathHelper.cos(swing*.6662F)*amount;legs[1].rotateAngleX=MathHelper.cos(swing*.6662F+(float)Math.PI)*amount;
            legs[2].rotateAngleX=-MathHelper.cos(swing)*amount;legs[3].rotateAngleX=MathHelper.cos(swing)*amount;
            body.render(scale);head.render(scale);tail.render(scale);for(ModelRenderer leg:legs)leg.render(scale);
        }
    }
    private static final class FishModel extends ModelBase {
        final ModelRenderer front,rear,head,left,right;
        FishModel(){
            textureWidth=32;textureHeight=32;
            front=part(0,0,-1.5F,-2.5F,0,3,5,8,0,20,-7.2F);rear=part(0,13,-1.5F,-2.5F,0,3,5,8,0,20,.8F);
            head=part(22,0,-1,-2,-3,2,4,3,0,20,-7.2F);rear.addChild(part(20,10,0,-2.5F,0,0,5,6,0,0,8));
            front.addChild(part(2,1,0,0,0,0,2,3,0,-4.5F,5));rear.addChild(part(0,2,0,0,0,0,2,4,0,-4.5F,-1));
            left=part(0,0,0,0,0,2,0,2,1.5F,21.5F,-7.2F);right=part(-4,0,-2,0,0,2,0,2,-1.5F,21.5F,-7.2F);left.rotateAngleZ=.7853982F;right.rotateAngleZ=-.7853982F;
        }
        ModelRenderer part(int u,int v,float x,float y,float z,int w,int h,int d,float px,float py,float pz){ModelRenderer part=new ModelRenderer(this,u,v);part.addBox(x,y,z,w,h,d);part.setRotationPoint(px,py,pz);return part;}
        @Override public void render(Entity entity,float swing,float amount,float age,float yaw,float pitch,float scale){rear.rotateAngleY=-(entity.isInWater()?1:1.3F)*.25F*MathHelper.sin((entity.isInWater()?1:1.7F)*age*.6F);front.render(scale);rear.render(scale);head.render(scale);left.render(scale);right.render(scale);}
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
            bindEntityTexture(arrow);GlStateManager.pushMatrix();GlStateManager.translate(x,y,z);
            GlStateManager.rotate(arrow.prevRotationYaw+(arrow.rotationYaw-arrow.prevRotationYaw)*partial-90,0,1,0);GlStateManager.rotate(90+arrow.prevRotationPitch+(arrow.rotationPitch-arrow.prevRotationPitch)*partial,0,0,1);
            GlStateManager.disableCull();body.render(.0625F);GlStateManager.enableCull();GlStateManager.popMatrix();super.doRender(arrow,x,y,z,yaw,partial);
        }
    }
}
