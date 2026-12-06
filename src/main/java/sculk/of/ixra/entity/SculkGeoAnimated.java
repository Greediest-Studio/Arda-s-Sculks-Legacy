package sculk.of.ixra.entity;

import software.bernie.geckolib3.core.IAnimatable;
import software.bernie.geckolib3.core.manager.AnimationData;
import software.bernie.geckolib3.core.manager.AnimationFactory;

/** The upstream Geo mobs, with a separate GeckoLib instance for every entity. */
public interface SculkGeoAnimated extends SculkAnimated, IAnimatable {
    SculkGeoAnimation<?> getSculkAnimations();

    @Override
    default void registerControllers(AnimationData data) {
        getSculkAnimations().registerControllers(data);
    }

    @Override
    default AnimationFactory getFactory() {
        return getSculkAnimations().getFactory();
    }
}
