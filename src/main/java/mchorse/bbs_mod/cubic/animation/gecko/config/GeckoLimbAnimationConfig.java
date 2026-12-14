package mchorse.bbs_mod.cubic.animation.gecko.config;

import mchorse.bbs_mod.cubic.animation.gecko.model.GeckoAnimationState;
import mchorse.bbs_mod.data.IMapSerializable;
import mchorse.bbs_mod.data.types.MapType;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/** What one bone does by itself: the procedural motions it follows and the wheel it spins like. */
public class GeckoLimbAnimationConfig implements IMapSerializable
{
    public boolean swinging;
    public boolean swiping;
    public boolean lookX;
    public boolean lookY;
    public boolean idle;
    public boolean invert;
    public boolean wheel;
    public String wheelAxis = "x";
    public float wheelSpeed = 1F;
    /** The animation each state names, kept as the file wrote it (the states play procedurally, the names are only stored). */
    public final Map<GeckoAnimationState, String> animations = new EnumMap<>(GeckoAnimationState.class);

    public GeckoLimbAnimationConfig()
    {
        this.resetAnimations();
    }

    public boolean isEmpty()
    {
        return !this.swiping && !this.swinging && !this.lookX && !this.lookY && !this.idle && !this.invert && !this.wheel;
    }

    public GeckoLimbAnimationConfig copy()
    {
        GeckoLimbAnimationConfig config = new GeckoLimbAnimationConfig();

        config.swinging = this.swinging;
        config.swiping = this.swiping;
        config.lookX = this.lookX;
        config.lookY = this.lookY;
        config.idle = this.idle;
        config.invert = this.invert;
        config.wheel = this.wheel;
        config.wheelAxis = this.wheelAxis;
        config.wheelSpeed = this.wheelSpeed;
        config.animations.putAll(this.animations);

        return config;
    }

    @Override
    public void toData(MapType data)
    {
        data.putBool("swinging", this.swinging);
        data.putBool("swiping", this.swiping);
        data.putBool("look_x", this.lookX);
        data.putBool("look_y", this.lookY);
        data.putBool("idle", this.idle);
        data.putBool("invert", this.invert);
        data.putBool("wheel", this.wheel);
        data.putString("wheel_axis", this.wheelAxis);
        data.putFloat("wheel_speed", this.wheelSpeed);

        for (GeckoAnimationState state : GeckoAnimationState.values())
        {
            data.putString(state.id + "_animation", this.animations.get(state));
        }
    }

    @Override
    public void fromData(MapType data)
    {
        this.swinging = data.getBool("swinging");
        this.swiping = data.getBool("swiping");
        this.lookX = data.getBool("look_x");
        this.lookY = data.getBool("look_y");
        this.idle = data.getBool("idle");
        this.invert = data.getBool("invert");
        this.wheel = data.getBool("wheel");
        this.wheelAxis = data.getString("wheel_axis", "x");
        this.wheelSpeed = data.getFloat("wheel_speed", 1F);

        for (GeckoAnimationState state : GeckoAnimationState.values())
        {
            this.animations.put(state, data.getString(state.id + "_animation", state.id));
        }
    }

    private void resetAnimations()
    {
        for (GeckoAnimationState state : GeckoAnimationState.values())
        {
            this.animations.put(state, state.id);
        }
    }

    @Override
    public boolean equals(Object obj)
    {
        if (this == obj)
        {
            return true;
        }

        if (!(obj instanceof GeckoLimbAnimationConfig config))
        {
            return false;
        }

        return this.swinging == config.swinging
            && this.swiping == config.swiping
            && this.lookX == config.lookX
            && this.lookY == config.lookY
            && this.idle == config.idle
            && this.invert == config.invert
            && this.wheel == config.wheel
            && Float.compare(this.wheelSpeed, config.wheelSpeed) == 0
            && Objects.equals(this.wheelAxis, config.wheelAxis)
            && Objects.equals(this.animations, config.animations);
    }

    @Override
    public int hashCode()
    {
        return Objects.hash(this.swinging, this.swiping, this.lookX, this.lookY, this.idle, this.invert, this.wheel, this.wheelAxis, this.wheelSpeed, this.animations);
    }
}
