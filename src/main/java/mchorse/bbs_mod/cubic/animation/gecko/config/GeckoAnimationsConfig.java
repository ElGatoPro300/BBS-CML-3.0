package mchorse.bbs_mod.cubic.animation.gecko.config;

import mchorse.bbs_mod.data.IMapSerializable;
import mchorse.bbs_mod.data.types.MapType;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/** The Gecko module of an actions config: the bones that move procedurally and how fast the states fade. */
public class GeckoAnimationsConfig implements IMapSerializable
{
    /** The key the module takes in the actions map, next to the actions themselves. */
    public static final String DATA_KEY = "gecko_animations";

    public boolean enabled;
    public float transitionSpeed = 0.35F;
    public float previewWheelSpeed = 1F;
    public final Map<String, GeckoLimbAnimationConfig> limbs = new HashMap<>();

    /** Whether the module holds nothing, so that it does not have to be written (a disabled module keeps its bones, so that turning it off does not lose them). */
    public boolean isDefault()
    {
        return !this.enabled && this.limbs.isEmpty();
    }

    /** Whether the module moves any bone. */
    public boolean isActive()
    {
        return this.enabled && !this.limbs.isEmpty();
    }

    public void copy(GeckoAnimationsConfig config)
    {
        this.enabled = config.enabled;
        this.transitionSpeed = config.transitionSpeed;
        this.previewWheelSpeed = config.previewWheelSpeed;
        this.limbs.clear();

        for (Map.Entry<String, GeckoLimbAnimationConfig> entry : config.limbs.entrySet())
        {
            this.limbs.put(entry.getKey(), entry.getValue().copy());
        }
    }

    @Override
    public void toData(MapType data)
    {
        MapType limbData = new MapType();

        data.putBool("enabled", this.enabled);
        data.putFloat("transition_speed", this.transitionSpeed);
        data.putFloat("preview_wheel_speed", this.previewWheelSpeed);

        for (Map.Entry<String, GeckoLimbAnimationConfig> entry : this.limbs.entrySet())
        {
            if (!entry.getValue().isEmpty())
            {
                limbData.put(entry.getKey(), entry.getValue().toData());
            }
        }

        if (!limbData.isEmpty())
        {
            data.put("limbs", limbData);
        }
    }

    @Override
    public void fromData(MapType data)
    {
        this.enabled = data.getBool("enabled");
        this.transitionSpeed = data.getFloat("transition_speed", 0.35F);
        this.previewWheelSpeed = data.getFloat("preview_wheel_speed", 1F);
        this.limbs.clear();

        MapType limbData = data.getMap("limbs");

        for (String key : limbData.keys())
        {
            if (limbData.get(key).isMap())
            {
                GeckoLimbAnimationConfig config = new GeckoLimbAnimationConfig();

                config.fromData(limbData.getMap(key));
                this.limbs.put(key, config);
            }
        }
    }

    @Override
    public boolean equals(Object obj)
    {
        if (this == obj)
        {
            return true;
        }

        if (!(obj instanceof GeckoAnimationsConfig config))
        {
            return false;
        }

        return this.enabled == config.enabled
            && Float.compare(this.transitionSpeed, config.transitionSpeed) == 0
            && Float.compare(this.previewWheelSpeed, config.previewWheelSpeed) == 0
            && Objects.equals(this.limbs, config.limbs);
    }

    @Override
    public int hashCode()
    {
        return Objects.hash(this.enabled, this.transitionSpeed, this.previewWheelSpeed, this.limbs);
    }
}
