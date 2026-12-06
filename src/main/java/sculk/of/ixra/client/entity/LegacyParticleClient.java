package sculk.of.ixra.client.entity;

import java.lang.reflect.Constructor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.world.World;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import sculk.of.ixra.combat.LegacyParticles;

@Mod.EventBusSubscriber(modid="sculks_of_arda",value=Side.CLIENT)
public final class LegacyParticleClient {
    private static final ResourceLocation RADIOACTIVE=new ResourceLocation("sculks_of_arda","particle/radioactive_sonic_boom");
    private static Constructor<?> ffdSonic;
    private static Object sonicKind;
    private LegacyParticleClient(){ }
    @SubscribeEvent public static void stitch(TextureStitchEvent.Pre event){event.getMap().registerSprite(RADIOACTIVE);}
    public static void receive(LegacyParticles.Message message){
        Minecraft mc=Minecraft.getMinecraft();if(mc.world==null||mc.world.provider.getDimension()!=message.dimension)return;
        Particle particle;
        if(message.radioactive)particle=new RadioactiveSonic(mc.world,message.x,message.y,message.z);
        else{
            try{
                if(ffdSonic==null){
                    Class<?> type=Class.forName("xy177.farmersfuturedelight.client.particle.ParticleSculk"),kind=Class.forName(type.getName()+"$Kind");
                    for(Object value:kind.getEnumConstants())if(value.toString().equals("SONIC"))sonicKind=value;
                    ffdSonic=type.getDeclaredConstructor(World.class,kind,double.class,double.class,double.class,double.class,double.class,double.class,float.class);ffdSonic.setAccessible(true);
                }
                particle=(Particle)ffdSonic.newInstance(mc.world,sonicKind,message.x,message.y,message.z,0D,0D,0D,0F);
            }catch(ReflectiveOperationException error){throw new IllegalStateException("FFD sonic particle implementation is required",error);}
        }
        mc.effectRenderer.addEffect(particle);
    }
    private static final class RadioactiveSonic extends Particle{
        RadioactiveSonic(World world,double x,double y,double z){
            super(world,x,y,z);setSize(.6F,.6F);particleScale*=5;particleMaxAge=8;particleGravity=0;motionX=motionY=motionZ=0;
            setParticleTexture(Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(RADIOACTIVE.toString()));
        }
        @Override public int getFXLayer(){return 1;}
        @Override public int getBrightnessForRender(float partial){return 15728880;}
    }
}
