package mchorse.bbs_mod.modifiers.glint;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;

import java.util.List;

/**
 * The variables of the Glint modifier: every animatable parameter but the image (a rule has no way to write a link),
 * with the defaults of an enchanted item. A name reuses the label its parameter already has elsewhere; the
 * descriptions are the ones of the glint (under {@code bbs.ui.forms.editors.modifiers.var.glint.*}).
 */
public final class GlintVariables
{
    private static final String PREFIX = "bbs.ui.forms.editors.modifiers.var.glint.";
    private static final String COLOR_PREFIX = "bbs.ui.forms.editors.modifiers.var.color.";

    public static final List<ExposedVariable> ALL = List.of(
        variable("intensity", ValueType.FLOAT, GlintStyle.DEFAULT_INTENSITY, COLOR_PREFIX + "intensity", PREFIX + "intensity.description"),
        variable("speed", ValueType.FLOAT, GlintStyle.DEFAULT_SPEED, "bbs.ui.forms.editors.modifiers.var.shake.speed", PREFIX + "speed.description"),
        variable("scale", ValueType.FLOAT, GlintStyle.DEFAULT_SCALE, "bbs.ui.transforms.scale", PREFIX + "scale.description"),
        variable("angle", ValueType.FLOAT, GlintStyle.DEFAULT_ANGLE, "bbs.ui.camera.panels.angle", PREFIX + "angle.description"),
        variable("phase", ValueType.FLOAT, 0D, "bbs.ui.forms.editors.modifiers.var.shake.phase", PREFIX + "phase.description"),
        variable("color_r", ValueType.FLOAT, 1D, COLOR_PREFIX + "color_r", COLOR_PREFIX + "channel.description"),
        variable("color_g", ValueType.FLOAT, 1D, COLOR_PREFIX + "color_g", COLOR_PREFIX + "channel.description"),
        variable("color_b", ValueType.FLOAT, 1D, COLOR_PREFIX + "color_b", COLOR_PREFIX + "channel.description"),
        variable("color_a", ValueType.FLOAT, 1D, "bbs.ui.forms.editors.modifiers.var.outline.color_a", COLOR_PREFIX + "channel.description"),
        variable("hue", ValueType.FLOAT, 0D, COLOR_PREFIX + "hue", PREFIX + "hue.description"),
        variable("rainbow", ValueType.BOOL, 0D, "bbs.ui.forms.editors.modifiers.var.outline.rainbow", PREFIX + "rainbow.description"),
        variable("rainbow_speed", ValueType.FLOAT, GlintStyle.DEFAULT_RAINBOW_SPEED, "bbs.ui.forms.editors.modifiers.var.outline.rainbow_speed", PREFIX + "rainbow_speed.description"),
        variable("deterministic", ValueType.BOOL, 0D, "bbs.ui.camera.panels.deterministic", PREFIX + "deterministic.description"),
        variable("darkness", ValueType.FLOAT, GlintStyle.DEFAULT_DARKNESS, PREFIX + "darkness", PREFIX + "darkness.description"),
        ExposedVariable.envelope(),
        variable("enabled", ValueType.BOOL, 1D, "bbs.ui.forms.editors.modifiers.enabled", COLOR_PREFIX + "enabled.description")
    );

    private GlintVariables()
    {}

    private static ExposedVariable variable(String id, ValueType type, double defaultValue, String nameKey, String descriptionKey)
    {
        return ExposedVariable.instance(id, type, defaultValue, nameKey, descriptionKey);
    }
}
