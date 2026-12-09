package sculk.of.ixra.entity;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.init.Items;
import net.minecraft.item.ItemMonsterPlacer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.*;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.registry.EntityRegistry;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import sculk.of.ixra.SculksOfArdaMod;

public final class LegacyEntities {
    public static final Map<String, Class<? extends Entity>> TYPES = new LinkedHashMap<>();
    private static final Map<String, ResourceLocation> EGG_TARGETS = new LinkedHashMap<>();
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
        for (Map.Entry<String, Class<? extends Entity>> entry : TYPES.entrySet()) {
            if (!EntityLiving.class.isAssignableFrom(entry.getValue())) continue;
            String id = entry.getKey();
            String egg = (id.equals("sculk_boss_1_t") ? "sculk_golem" : id) + "_spawn_egg";
            EGG_TARGETS.put("sculks_of_arda:" + egg, new ResourceLocation("sculks_of_arda", id));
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
        for (ResourceLocation target : EGG_TARGETS.values()) EntityRegistry.registerEgg(target, 0x163B43, 0x40C3AE);
    }
    public static boolean isOldEgg(String name) { return EGG_TARGETS.containsKey(name); }
    public static ItemStack egg(String name) {
        ItemStack stack = new ItemStack(Items.SPAWN_EGG);
        ItemMonsterPlacer.applyEntityIdToItemStack(stack, EGG_TARGETS.get(name));
        return stack;
    }
    public static NBTTagCompound migrateEgg(NBTTagCompound saved) {
        ResourceLocation target = EGG_TARGETS.get(saved.getString("id"));
        if (target == null) return saved;
        NBTTagCompound result = saved.copy();
        NBTTagCompound tag = result.getCompoundTag("tag");
        NBTTagCompound entity = tag.getCompoundTag("EntityTag");
        entity.setString("id", target.toString());
        tag.setTag("EntityTag", entity);
        result.setTag("tag", tag);
        result.setString("id", "minecraft:spawn_egg");
        result.setShort("Damage", (short) 0);
        return result;
    }
    @SideOnly(Side.CLIENT) public static void registerRenderers() { sculk.of.ixra.client.entity.LegacyEntityRenderers.register(); }
    public static Entity create(String id, World world) {
        Class<? extends Entity> type = TYPES.get(id);
        if (type == null) return null;
        try { return type.getConstructor(World.class).newInstance(world); }
        catch (ReflectiveOperationException ex) { throw new IllegalStateException("Cannot create sculk entity " + id, ex); }
    }
}
