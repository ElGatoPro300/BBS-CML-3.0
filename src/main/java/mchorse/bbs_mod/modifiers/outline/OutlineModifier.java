package mchorse.bbs_mod.modifiers.outline;

import mchorse.bbs_mod.modifiers.effects.IOutlineModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.OutlineTarget;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierColor;
import mchorse.bbs_mod.modifiers.outlinegradient.OutlineGradient;
import mchorse.bbs_mod.modifiers.outlinegradient.OutlineGradientStops;
import mchorse.bbs_mod.modifiers.outlinepercube.OutlineCubeLines;
import mchorse.bbs_mod.modifiers.outlinepercube.OutlinePerCube;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.modifiers.runtime.LimbReach;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

/**
 * A silhouette outline traced around a form or around some of its limbs. It carries what the outline properties of a
 * model form carried (color, thickness, animated rainbow), with the scope and the limbs of the modifier system. The
 * stack composes several of them through {@link OutlineTable}; drawing is the renderer's business.
 *
 * <p>The color is four float channels (0 to 1) because the modifier system keys floats: each one is animatable and the
 * panel edits them through one color picker.</p>
 */
public class OutlineModifier extends Modifier implements IOutlineModifier
{
    /** As the Geometry gradient: bottom to top, and the colors once over the height of the form (the gradient lies on the box of the form). */
    public static final float DEFAULT_GRADIENT_ANGLE = 90F;
    public static final float DEFAULT_GRADIENT_SCALE = 1F;
    public static final String GRADIENT_ANGLE = "gradient_angle";
    public static final String GRADIENT_OFFSET = "gradient_offset";
    public static final String GRADIENT_SCALE = "gradient_scale";

    public final ValueFloat colorR = new ValueFloat("color_r", 1F, 0F, 1F);
    public final ValueFloat colorG = new ValueFloat("color_g", 1F, 0F, 1F);
    public final ValueFloat colorB = new ValueFloat("color_b", 1F, 0F, 1F);
    public final ValueFloat colorA = new ValueFloat("color_a", 1F, 0F, 1F);
    /** Thickness in pixels. Animatable. */
    public final ValueFloat thickness = new ValueFloat("thickness", OutlineStyle.DEFAULT_THICKNESS, 0F, OutlineStyle.MAX_THICKNESS);
    /** Whether the outline goes around the form (0) or around every cube (1). Animatable: its keys hold, and one that is told to interpolate fades the inner lines. */
    public final ValueFloat perCube = new ValueFloat(OutlinePerCube.PARAM, OutlinePerCube.AROUND_FORM, OutlinePerCube.AROUND_FORM, OutlinePerCube.AROUND_CUBES);
    /** Whether the outer layers of a model, and the fillers of its joints, have lines of their own when the outline goes around the cubes (see {@link OutlineCubeLines}). Stored, not keyed. */
    public final ValueBoolean cubeLayers = new ValueBoolean("cube_layers", false);
    public final ValueBoolean cubeFillers = new ValueBoolean("cube_fillers", false);
    /** Animated rainbow instead of the plain color. Animatable (held between keys). */
    public final ValueBoolean rainbow = new ValueBoolean("rainbow", false);
    public final ValueFloat rainbowSpeed = new ValueFloat("rainbow_speed", OutlineStyle.DEFAULT_SPEED, 0F, OutlineStyle.MAX_SPEED);
    public final ValueFloat rainbowScale = new ValueFloat("rainbow_scale", OutlineStyle.DEFAULT_SCALE, OutlineStyle.MIN_SCALE, OutlineStyle.MAX_SCALE);
    /** Whether the rainbow runs on the clock of the frame (the tick of the modifier) instead of the wall clock. Animatable (held between keys). */
    public final ValueBoolean deterministic = new ValueBoolean("deterministic", true);
    /** The id of an {@link OutlineColorMode}. Stored, not keyed. */
    public final ValueString colorMode = new ValueString("color_mode", OutlineColorMode.SOLID.id);
    /** The colors of the gradient (their count, stored, and their parts, animatable), shared with the Outline (Geometry). */
    public final OutlineGradientStops gradientStops;
    /** The direction of the axis of the gradient on the screen, in degrees. Animatable. */
    public final ValueFloat gradientAngle = new ValueFloat(GRADIENT_ANGLE, DEFAULT_GRADIENT_ANGLE);
    /** How far the colors are shifted along the axis, in cycles. Animatable. */
    public final ValueFloat gradientOffset = new ValueFloat(GRADIENT_OFFSET, 0F);
    /** How many times the colors repeat over the screen. Animatable. */
    public final ValueFloat gradientScale = new ValueFloat(GRADIENT_SCALE, DEFAULT_GRADIENT_SCALE, OutlineGradient.MIN_CYCLES, OutlineGradient.MAX_CYCLES);

    public OutlineModifier()
    {
        this.add(this.colorR);
        this.add(this.colorG);
        this.add(this.colorB);
        this.add(this.colorA);
        this.add(this.thickness);
        this.add(this.perCube);
        this.add(this.cubeLayers);
        this.add(this.cubeFillers);
        this.add(this.rainbow);
        this.add(this.rainbowSpeed);
        this.add(this.rainbowScale);
        this.add(this.deterministic);
        this.add(this.colorMode);
        this.gradientStops = new OutlineGradientStops(this::add);
        this.add(this.gradientAngle);
        this.add(this.gradientOffset);
        this.add(this.gradientScale);
    }

    public OutlineColorMode getColorMode()
    {
        return OutlineColorMode.byId(this.colorMode.get());
    }

    /** The custom gradient at a tick (keyed or driven by a rule), or the empty one when the outline is not in the gradient mode. */
    private OutlineScreenGradient resolveGradient(ModifierKeyframeContext keyContext, ModifierKeyframeMaps maps, float tick)
    {
        if (this.getColorMode() != OutlineColorMode.GRADIENT)
        {
            return OutlineScreenGradient.NONE;
        }

        String id = this.instanceId.get();

        return OutlineScreenGradient.of(
            this.gradientStops.resolve(id, keyContext, maps, tick),
            /* The scale is in half cycles, as in the Geometry outline: with the two default colors at 0 and 0.5, a scale of 1 shows them once */
            this.keyedFloat(keyContext, maps, GRADIENT_SCALE, tick, this.gradientScale.get()) * 0.5F,
            this.keyedFloat(keyContext, maps, GRADIENT_ANGLE, tick, this.gradientAngle.get()),
            this.keyedFloat(keyContext, maps, GRADIENT_OFFSET, tick, this.gradientOffset.get()));
    }

    @Override
    public Link getType()
    {
        return OutlineModifierType.ID;
    }

    /** The stored color, packed ARGB. */
    public int getColor()
    {
        return ModifierColor.pack(this.colorR, this.colorG, this.colorB, this.colorA);
    }

    public void setColor(int argb)
    {
        ModifierColor.set(argb, this.colorR, this.colorG, this.colorB, this.colorA);
    }

    /**
     * The style at a tick: the keyed values (with the Variables rules in force on the host) for the animatable
     * parameters, the stored value for the rest. A rule may still override the packed color as a whole.
     */
    public OutlineStyle style(ModifierKeyframeContext keyContext, ModifierKeyframeMaps maps, float tick)
    {
        String id = this.instanceId.get();
        ModifierOverrides overrides = maps == null ? null : maps.getEvaluationOverrides();
        int keyed = this.keyedColor(keyContext, maps, "color_", tick, this.colorR, this.colorG, this.colorB, this.colorA);

        return OutlineStyle.of(
            ModifierParamResolver.resolveColor(overrides, id, "color", keyed),
            this.keyedFloat(keyContext, maps, "thickness", tick, this.thickness.get()),
            this.keyedFlag(keyContext, maps, "rainbow", tick, this.rainbow.get()),
            this.keyedFloat(keyContext, maps, "rainbow_speed", tick, this.rainbowSpeed.get()),
            this.keyedFloat(keyContext, maps, "rainbow_scale", tick, this.rainbowScale.get()),
            tick,
            this.keyedFlag(keyContext, maps, "deterministic", tick, this.deterministic.get()),
            this.resolveGradient(keyContext, maps, tick)
        ).withCubes(OutlineCubeLines.of(this.keyedFloat(keyContext, maps, OutlinePerCube.PARAM, tick, this.perCube.get()), this.cubeLayers.get(), this.cubeFillers.get()));
    }

    @Override
    public void contributeOutline(OutlineTarget target, ModifierEnv env)
    {
        boolean enabled = !this.isMuted() && this.keyedFlag(env, "enabled", this.enabled.get());

        if (!enabled)
        {
            return;
        }

        LimbReach reach = LimbReach.of(this, env, target.prefix());

        if (reach.isNone())
        {
            return;
        }

        target.table().contribute(this.style(env.keyContext(), env.maps(), env.tick()), reach.limbs(), reach.whole(), this.renderLayers.reach(), this.renderLayers.output.get(), this.instanceId.get());
    }
}
