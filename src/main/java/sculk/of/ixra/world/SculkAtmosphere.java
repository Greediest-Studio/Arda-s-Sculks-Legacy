package sculk.of.ixra.world;

import java.lang.reflect.Constructor;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleDragonBreath;
import net.minecraft.client.particle.IParticleFactory;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.SoundEvents;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import xy177.farmersfuturedelight.client.particle.ParticleNetherAsh;
import xy177.farmersfuturedelight.client.particle.ParticleSoulFlame;
import xy177.farmersfuturedelight.client.particle.ParticleSporeBlossom;
import xy177.farmersfuturedelight.core.FFDHeightHooks;
import xy177.farmersfuturedelight.common.FFDConfig;

@SideOnly(Side.CLIENT)
@Mod.EventBusSubscriber(modid = "sculks_of_arda", value = Side.CLIENT)
public final class SculkAtmosphere {
    private static final IParticleFactory DRAGON_BREATH = new ParticleDragonBreath.Factory();
    private static Constructor<?> sculkFactory;
    private static Object sculkSoul, sculkPop;
    private SculkAtmosphere() { }
    public static void furnace(World world, BlockPos pos, IBlockState state, Random random) {
        boolean active = false;
        EnumFacing facing = EnumFacing.NORTH;
        for (IProperty<?> property : state.getPropertyKeys()) {
            if (property.getName().equals("blockstate")) active = state.getValue(property).equals(1);
            if (property.getName().equals("facing")) facing = EnumFacing.byName(state.getValue(property).toString());
        }
        if (!active) return;
        float fuel = 1F;
        TileEntity tile = world.getTileEntity(pos);
        if (tile instanceof sculk.of.ixra.content.LegacyMachines.AlloyTile) {
            sculk.of.ixra.content.LegacyMachines.AlloyTile furnace = (sculk.of.ixra.content.LegacyMachines.AlloyTile) tile;
            if (furnace.maxBurn > 0) fuel = furnace.burn / (float) furnace.maxBurn;
        }
        double x = pos.getX() + .5D + facing.getXOffset() * .6D;
        double y = pos.getY() + .2D;
        double z = pos.getZ() + .5D + facing.getZOffset() * .6D;
        Minecraft.getMinecraft().effectRenderer.addEffect(new FurnaceFlame(world, x, y, z, fuel * .0625D));
        if (random.nextFloat() < .2F) world.playSound(x, y, z, SoundEvents.BLOCK_FURNACE_FIRE_CRACKLE, SoundCategory.BLOCKS, 1F, 1F, false);
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        Minecraft client = Minecraft.getMinecraft();
        if (event.phase != TickEvent.Phase.END || client.isGamePaused() || client.world == null || client.player == null
                || client.world.provider.getDimension() != LegacyWorld.DIMENSION_ID) return;
        Random random = client.world.rand;
        BlockPos center = new BlockPos(client.player);
        BlockPos.MutableBlockPos position = new BlockPos.MutableBlockPos();
        int minY = FFDHeightHooks.minY(client.world), maxY = FFDHeightHooks.maxYExclusive(client.world);
        // ClientLevel.animateTick in 1.21.1 samples both triangular volumes.
        // Concentrating samples near the player preserves the source's visible density.
        for (int index = 0; index < 667; index++) {
            tryAmbientParticle(client, center, position, random, 16, minY, maxY);
            tryAmbientParticle(client, center, position, random, 32, minY, maxY);
        }
    }

    private static void tryAmbientParticle(Minecraft client, BlockPos center, BlockPos.MutableBlockPos position,
                                          Random random, int radius, int minY, int maxY) {
        int x = center.getX() + random.nextInt(radius) - random.nextInt(radius);
        int y = center.getY() + random.nextInt(radius) - random.nextInt(radius);
        int z = center.getZ() + random.nextInt(radius) - random.nextInt(radius);
        if (y < minY || y >= maxY || client.world.getChunkProvider().getLoadedChunk(x >> 4, z >> 4) == null) return;
        position.setPos(x, y, z);
        if (client.world.getBlockState(position).isFullCube()) return;
        Biome biome = sculk.core.world.SculkVerticalBiomes.biomeAt(client.world,position);
        if (!(biome instanceof SculkBiome)) return;
        SculkBiome sculk = (SculkBiome) biome;
        boolean fallingSpore=sculk.ambientParticle.equals("minecraft:falling_spore_blossom");
        if(fallingSpore&&(!FFDConfig.sporeBlossomParticlesEnabled||FFDConfig.sporeBlossomParticleDensity<=0
                ||random.nextInt(Math.max(1,FFDConfig.sporeBlossomParticleFrequency))!=0))return;
        if (random.nextFloat() >= sculk.ambientParticleProbability) return;
        double particleX = x + random.nextDouble(), particleY = y + random.nextDouble(), particleZ = z + random.nextDouble();
        // Modern SCULK_CHARGE_POP overrides the particle limiter. Other source
        // ambient particles obey the camera's 32-block range and quality setting.
        if (!sculk.ambientParticle.equals("minecraft:sculk_charge_pop")) {
            if (client.gameSettings.particleSetting == 2 || client.getRenderViewEntity() == null
                    || client.getRenderViewEntity().getDistanceSq(particleX, particleY, particleZ) > 1024D
                    || client.gameSettings.particleSetting == 1 && random.nextInt(3) == 0) return;
        }
        int count=fallingSpore?FFDConfig.sporeBlossomParticleDensity:1;
        for(int index=0;index<count;index++){
            Particle particle = createAmbientParticle(client.world, sculk.ambientParticle,
                    index==0?particleX:x+random.nextDouble(),index==0?particleY:y+random.nextDouble(),index==0?particleZ:z+random.nextDouble());
            if (particle != null) client.effectRenderer.addEffect(particle);
        }
    }

    static Particle createAmbientParticle(World world, String type, double x, double y, double z) {
        switch (type) {
            case "minecraft:ash": return ParticleNetherAsh.create(world, x, y, z, false);
            case "minecraft:soul_fire_flame": return ParticleSoulFlame.create(world, x, y, z);
            case "minecraft:falling_spore_blossom":
                if(!FFDConfig.sporeBlossomParticlesEnabled||FFDConfig.sporeBlossomParticleDensity<=0)return null;
                return ParticleSporeBlossom.create(world, x, y, z, false);
            case "minecraft:dragon_breath": return DRAGON_BREATH.createParticle(EnumParticleTypes.DRAGON_BREATH.getParticleID(), world, x, y, z, 0, 0, 0);
            case "minecraft:sculk_soul":
            case "minecraft:sculk_charge_pop":
                try {
                    // FFD exposes these exact modern particles through a private
                    // constructor. Resolve once, preserving its sprite, size and lifetime.
                    if (sculkFactory == null) {
                        Class<?> particleClass = Class.forName("xy177.farmersfuturedelight.client.particle.ParticleSculk");
                        Class<?> kindClass = Class.forName(particleClass.getName() + "$Kind");
                        sculkFactory = particleClass.getDeclaredConstructor(World.class, kindClass,
                                double.class, double.class, double.class, double.class, double.class, double.class, float.class);
                        sculkFactory.setAccessible(true);
                        for (Object kind : kindClass.getEnumConstants()) {
                            if (((Enum<?>) kind).name().equals("SOUL")) sculkSoul = kind;
                            if (((Enum<?>) kind).name().equals("POP")) sculkPop = kind;
                        }
                    }
                    return (Particle) sculkFactory.newInstance(world, type.equals("minecraft:sculk_soul") ? sculkSoul : sculkPop,
                            x, y, z, 0D, 0D, 0D, 0F);
                } catch (ReflectiveOperationException exception) {
                    throw new IllegalStateException("FFD sculk particle API changed", exception);
                }
            default: throw new IllegalArgumentException("Unsupported AS biome particle " + type);
        }
    }
    private static final class FurnaceFlame extends Particle {
        FurnaceFlame(World world, double x, double y, double z, double speed) {
            super(world, x, y, z, 0, 0, 0);
            motionX = motionZ = 0D; motionY = speed;
            particleMaxAge = 12 + rand.nextInt(13);
            canCollide = false;
            setParticleTexture(Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite("farmers_future_delight:particle/soul_fire_flame"));
        }
        @Override public int getFXLayer() { return 1; }
        @Override public int getBrightnessForRender(float partialTicks) { return 240; }
    }
}
