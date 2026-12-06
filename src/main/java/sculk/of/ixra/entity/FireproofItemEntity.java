package sculk.of.ixra.entity;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;

/** Persistence-safe dropped item for the source items marked fireResistant. */
public final class FireproofItemEntity extends EntityItem {
    public FireproofItemEntity(World world){super(world);isImmuneToFire=true;}
    @Override public boolean attackEntityFrom(DamageSource source,float amount){return !source.isFireDamage()&&super.attackEntityFrom(source,amount);}
}
