package mchorse.bbs_mod.film.capture;

/** Where an entity was and where it looked, as plain numbers (last seen or at its death). */
public final class PoseState
{
    public double x;
    public double y;
    public double z;
    public float yaw;
    public float pitch;
    public float headYaw;
    public float bodyYaw;

    public void set(double x, double y, double z, float yaw, float pitch, float headYaw, float bodyYaw)
    {
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = pitch;
        this.headYaw = headYaw;
        this.bodyYaw = bodyYaw;
    }

    public void set(PoseState other)
    {
        this.set(other.x, other.y, other.z, other.yaw, other.pitch, other.headYaw, other.bodyYaw);
    }
}
