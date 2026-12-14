package mchorse.bbs_mod.cubic.animation.gecko.validation;

import mchorse.bbs_mod.cubic.animation.gecko.config.GeckoAnimationsConfig;
import mchorse.bbs_mod.cubic.animation.gecko.config.GeckoLimbAnimationConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Brings a config into the ranges the runtime expects and tells what is wrong with one that is out of them. */
public final class GeckoAnimationValidator
{
    public static final float MAX_PREVIEW_WHEEL_SPEED = 8F;
    public static final float MAX_WHEEL_SPEED = 100F;
    private static final float DEFAULT_TRANSITION_SPEED = 0.35F;
    private static final Set<String> AXES = Set.of("x", "y", "z");

    public GeckoAnimationsConfig sanitize(GeckoAnimationsConfig input)
    {
        GeckoAnimationsConfig config = new GeckoAnimationsConfig();

        if (input == null)
        {
            return config;
        }

        config.copy(input);
        config.transitionSpeed = this.normalize(config.transitionSpeed, DEFAULT_TRANSITION_SPEED, 1F);
        config.previewWheelSpeed = this.normalize(config.previewWheelSpeed, 1F, MAX_PREVIEW_WHEEL_SPEED);
        config.limbs.entrySet().removeIf(entry -> entry.getKey() == null || entry.getKey().isBlank() || entry.getValue() == null || entry.getValue().isEmpty());

        for (GeckoLimbAnimationConfig limb : config.limbs.values())
        {
            String axis = limb.wheelAxis == null ? "" : limb.wheelAxis.trim().toLowerCase();

            limb.wheelAxis = AXES.contains(axis) ? axis : "x";
            limb.wheelSpeed = this.normalize(limb.wheelSpeed, 1F, MAX_WHEEL_SPEED);
        }

        return config;
    }

    public List<String> validate(GeckoAnimationsConfig config, Set<String> bones)
    {
        List<String> errors = new ArrayList<>();

        if (config == null)
        {
            errors.add("Gecko animations config is null");

            return errors;
        }

        if (!this.inRange(config.transitionSpeed, 1F))
        {
            errors.add("Gecko transition_speed must be between 0 and 1");
        }

        if (!this.inRange(config.previewWheelSpeed, MAX_PREVIEW_WHEEL_SPEED))
        {
            errors.add("Gecko preview_wheel_speed must be between 0 and " + MAX_PREVIEW_WHEEL_SPEED);
        }

        for (Map.Entry<String, GeckoLimbAnimationConfig> entry : config.limbs.entrySet())
        {
            String limbId = entry.getKey();
            GeckoLimbAnimationConfig limb = entry.getValue();

            if (limbId == null || limbId.isBlank() || limb == null)
            {
                errors.add("Limb config is missing: " + limbId);

                continue;
            }

            if (!bones.isEmpty() && !bones.contains(limbId))
            {
                errors.add("Limb id is not present in model: " + limbId);
            }

            if (!AXES.contains(limb.wheelAxis == null ? "" : limb.wheelAxis.trim().toLowerCase()))
            {
                errors.add("Wheel axis is invalid for " + limbId + ": " + limb.wheelAxis);
            }

            if (!this.inRange(limb.wheelSpeed, MAX_WHEEL_SPEED))
            {
                errors.add("Wheel speed is invalid for " + limbId + ": " + limb.wheelSpeed);
            }
        }

        return errors;
    }

    private boolean inRange(float value, float max)
    {
        return !Float.isNaN(value) && !Float.isInfinite(value) && value >= 0F && value <= max;
    }

    private float normalize(float value, float fallback, float max)
    {
        if (Float.isNaN(value) || Float.isInfinite(value))
        {
            return fallback;
        }

        return Math.max(0F, Math.min(max, value));
    }
}
