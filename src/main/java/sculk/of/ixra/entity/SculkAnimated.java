package sculk.of.ixra.entity;

/** Server-synchronised texture and procedure animation, shared by the legacy renderers. */
public interface SculkAnimated {
    String getTexture();
    void setTexture(String texture);
    String getAnimation();
    void setAnimation(String animation);
    /** Trigger a new occurrence of a procedure animation even when its name has not changed. */
    default void restartAnimation(String animation) {
        setAnimation("empty");
        setAnimation(animation);
    }
    int getAnimationTick();
}
