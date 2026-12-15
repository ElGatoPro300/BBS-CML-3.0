package mchorse.bbs_mod.cubic.animation.gecko.model;

/** The motion of the entity for one frame, in plain numbers so the rules do not depend on the game. */
public class GeckoAnimationContext
{
    public float handSwing;
    public float age;
    public float yaw;
    public float pitch;
    public float limbSpeed;
    public float limbPhase;
    public float movementCoefficient = 1F;
    public float forwardSpeed;
    public float horizontalSpeed;
    public float verticalSpeed;
    public boolean onGround;
    public boolean riding;
    public boolean sprinting;
    public boolean swimming;
    public boolean fallFlying;
    public boolean usingRiptide;
    /** Whether the entity is the stand-in of an editor preview, which has no real movement and spins its wheels by itself. */
    public boolean preview;
    public float previewWheelSpeed = 1F;
}
