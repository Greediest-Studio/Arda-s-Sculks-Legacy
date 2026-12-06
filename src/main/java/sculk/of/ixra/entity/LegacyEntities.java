package sculk.of.ixra.entity;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.EntityRegistry;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import sculk.of.ixra.SculksOfArdaMod;

@Mod.EventBusSubscriber(modid = "sculks_of_arda")
public final class LegacyEntities {
    public static final Map<String, Class<? extends Entity>> TYPES = new LinkedHashMap<>();
    public static final Map<String, Item> EGGS = new LinkedHashMap<>();
    static {
        TYPES.put("sculk_fox", SculkFoxEntity.class);
        TYPES.put("sculk_boss_1_t", SculkBoss1TEntity.class);
        TYPES.put("sculk_arrow", SculkArrowEntity.class);
        TYPES.put("sculk_creeper", SculkCreeperEntity.class);
        TYPES.put("sculk_skeleton", SculkSkeletonEntity.class);
        TYPES.put("sculk_creaking", SculkCreakingEntity.class);
        TYPES.put("sculk_fish", SculkFishEntity.class);
        TYPES.put("sculk_ghost", SculkGhostEntity.class);
        TYPES.put("agile_slime", AgileSlimeEntity.class);
        TYPES.put("radioactive_warden", RadioactiveWardenEntity.class);
        TYPES.put("tiny_agile_slime", TinyAgileSlimeEntity.class);
        TYPES.put("shadow_hunter", ShadowHunterEntity.class);
        TYPES.put("sculk_enderman", SculkEndermanEntity.class);
        for (String id : TYPES.keySet()) if (!id.equals("sculk_arrow") && !id.equals("tiny_agile_slime")) {
            String egg = (id.equals("sculk_boss_1_t") ? "sculk_golem" : id) + "_spawn_egg";
            EGGS.put(egg, new SpawnItem(id).setRegistryName("sculks_of_arda", egg).setTranslationKey("sculks_of_arda."+egg).setCreativeTab(CreativeTabs.MISC));
        }
    }
    private LegacyEntities() { }
    public static void register() {
        int index = 0;
        for (Map.Entry<String, Class<? extends Entity>> type : TYPES.entrySet()) {
            int range = type.getKey().equals("shadow_hunter") ? 1000 : type.getKey().equals("radioactive_warden") ? 150 : 64;
            EntityRegistry.registerModEntity(new ResourceLocation("sculks_of_arda", type.getKey()), type.getValue(), "sculks_of_arda."+type.getKey(), index++, SculksOfArdaMod.INSTANCE, range, type.getKey().equals("sculk_arrow") ? 1 : 3, true);
        }
        EntityRegistry.registerModEntity(new ResourceLocation("sculks_of_arda","fireproof_item"),FireproofItemEntity.class,"sculks_of_arda.fireproof_item",index,SculksOfArdaMod.INSTANCE,64,20,true);
    }
    @SubscribeEvent public static void items(RegistryEvent.Register<Item> event) { for (Item egg : EGGS.values()) event.getRegistry().register(egg); }
    @SideOnly(Side.CLIENT) public static void registerRenderers() { sculk.of.ixra.client.entity.LegacyEntityRenderers.register(); }
    public static Entity create(String id, World world) {
        Class<? extends Entity> type = TYPES.get(id);
        if (type == null) return null;
        try { return type.getConstructor(World.class).newInstance(world); }
        catch (ReflectiveOperationException ex) { throw new IllegalStateException("Cannot create sculk entity " + id, ex); }
    }
    private static final class SpawnItem extends Item {
        private final String type;
        SpawnItem(String type) { this.type = type; }
        @Override public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing face, float x, float y, float z) {
            BlockPos spawn = pos.offset(face);
            if (!player.canPlayerEdit(spawn, face, player.getHeldItem(hand))) return EnumActionResult.FAIL;
            if (!world.isRemote) {
                Entity entity = create(type, world);
                entity.setLocationAndAngles(spawn.getX()+.5, spawn.getY(), spawn.getZ()+.5, world.rand.nextFloat()*360, 0);
                if (entity instanceof EntityLiving) ((EntityLiving)entity).onInitialSpawn(world.getDifficultyForLocation(spawn), null);
                ItemStack held = player.getHeldItem(hand);
                if (held.hasDisplayName()) entity.setCustomNameTag(held.getDisplayName());
                if (world.spawnEntity(entity) && !player.capabilities.isCreativeMode) held.shrink(1);
            }
            return EnumActionResult.SUCCESS;
        }
    }
}
