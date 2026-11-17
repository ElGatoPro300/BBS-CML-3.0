package mchorse.bbs_mod.modifiers.outlinegeometry;

import mchorse.bbs_mod.modifiers.effects.IOutlineGeometryModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.OutlineGeometryTarget;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.modifiers.runtime.LimbReach;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * An outline built as geometry in the world: a shell around the cubes of a form or of some of its limbs. The color is
 * one for the whole outline, as in the Visual outline: the main color, the six colors of the Faces mode, or the animated
 * rainbow, chosen by {@code color_mode}. The stack composes several of them through {@link OutlineGeometryTable}; drawing
 * is the renderer's business.
 *
 * <p>Every color is four float channels (0 to 1) because the modifier system keys floats: the main color and the color of
 * each of the six sides are animatable, and the panel edits each one through a color picker. The mode and the filters are
 * stored values.</p>
 */
public class OutlineGeometryModifier extends Modifier implements IOutlineGeometryModifier
{
    public static final String TEXTURE = "texture";

    private static final int SIDES = OutlineFace.values().length;
    private static final int CHANNELS = OutlineFace.CHANNELS.length;
    /** The ids of the transform of the gradient, in the order of the grid: the translation, the rotation, the pivot, each of x, y, z. */
    public static final String[] GRADIENT_TRANSFORM = {"gradient_tx", "gradient_ty", "gradient_tz", "gradient_rx", "gradient_ry", "gradient_rz", "gradient_px", "gradient_py", "gradient_pz"};
    /** The ids of the transform of the rainbow over the model, in the same order as the one of the gradient. */
    public static final String[] RAINBOW_TRANSFORM = {"rainbow_tx", "rainbow_ty", "rainbow_tz", "rainbow_rx", "rainbow_ry", "rainbow_rz", "rainbow_px", "rainbow_py", "rainbow_pz"};
    /** How many times the colors of the gradient repeat over the height of the form. */
    public static final String GRADIENT_SCALE = "gradient_scale";
    /** The parts of one color of the gradient: its four channels and its position. */
    public static final String[] GRADIENT_PARTS = {"r", "g", "b", "a", "pos"};
    private static final Pattern GRADIENT_PARAM = Pattern.compile("gradient_([1-9]|1[0-6])_(r|g|b|a|pos)");

    public final ValueFloat colorR = new ValueFloat("color_r", 1F, 0F, 1F);
    public final ValueFloat colorG = new ValueFloat("color_g", 1F, 0F, 1F);
    public final ValueFloat colorB = new ValueFloat("color_b", 1F, 0F, 1F);
    public final ValueFloat colorA = new ValueFloat("color_a", 1F, 0F, 1F);
    /** Width of the shell in model pixels. Animatable. */
    public final ValueFloat width = new ValueFloat("width", OutlineGeometryStyle.DEFAULT_WIDTH, 0F, OutlineGeometryStyle.MAX_WIDTH);
    public final ValueFloat rainbowSpeed = new ValueFloat("rainbow_speed", OutlineGeometryStyle.DEFAULT_SPEED, 0F, OutlineGeometryStyle.MAX_SPEED);
    public final ValueFloat rainbowScale = new ValueFloat("rainbow_scale", OutlineGeometryStyle.DEFAULT_SCALE, OutlineGeometryStyle.MIN_SCALE, OutlineGeometryStyle.MAX_SCALE);
    /** Whether the rainbow changes over the model; off, the whole outline has one color that changes with the time. Animatable (held between keys). */
    public final ValueBoolean rainbowGradient = new ValueBoolean("rainbow_gradient", false);
    /** Where the cycle of the rainbow starts, in cycles. Animatable. */
    public final ValueFloat rainbowPhase = new ValueFloat("rainbow_phase", 0F);
    /** Whether the rainbow runs on the clock of the frame (the tick of the modifier) instead of the wall clock. Animatable (held between keys). */
    public final ValueBoolean deterministic = new ValueBoolean("deterministic", true);
    /** The id of an {@link OutlineGeometryColorMode}. Stored, not keyed. */
    public final ValueString colorMode = new ValueString("color_mode", OutlineGeometryColorMode.SOLID.id);
    public final ValueFloat minBlock = new ValueFloat("min_block", OutlineGeometryStyle.DEFAULT_MIN_BLOCK, 0F, OutlineGeometryStyle.MAX_MIN_BLOCK);
    public final ValueBoolean omitInner = new ValueBoolean("omit_inner", false);
    public final ValueBoolean alphaMask = new ValueBoolean("alpha_mask", true);
    /** Whether a flat part (no thickness along an axis) gets walls along the edges of its outline. */
    public final ValueBoolean flatWalls = new ValueBoolean("flat_walls", true);
    /** The id of an {@link OutlineTextureMode}. Stored, not keyed. */
    public final ValueString textureMode = new ValueString("texture_mode", OutlineTextureMode.REPLACE.id);
    /** The share of the texture in the Mix mode. Animatable. */
    public final ValueFloat textureMix = new ValueFloat("texture_mix", OutlineGeometryStyle.DEFAULT_MIX, 0F, 1F);
    /** Whether the outline is luminous (not lit) or lit like the model. Stored, not keyed. */
    public final ValueBoolean luminous = new ValueBoolean("luminous", true);
    /** The intensity of the halo around the outline; 0 is off. Animatable. */
    public final ValueFloat glow = new ValueFloat("glow", OutlineGeometryStyle.DEFAULT_GLOW, OutlineGeometryStyle.MIN_GLOW, OutlineGeometryStyle.MAX_GLOW);
    /** How far the halo spreads. Animatable. */
    public final ValueFloat glowRadius = new ValueFloat("glow_radius", OutlineGeometryStyle.DEFAULT_GLOW_RADIUS, 0F, OutlineGeometryStyle.MAX_GLOW_RADIUS);
    /** How many colors the gradient has, from {@link OutlineGradient#MIN_STOPS} to {@link OutlineGradient#MAX_STOPS}. Stored, not keyed. */
    public final ValueInt gradientCount = new ValueInt("gradient_count", OutlineGradient.MIN_STOPS, OutlineGradient.MIN_STOPS, OutlineGradient.MAX_STOPS);
    /** The image of the outline, keyed like the texture tracks of the forms; {@code null} is the texture of the form. */
    public final ValueLink texture = new ValueLink(TEXTURE, null);

    /** The channels of the color of each side, {@link #CHANNELS} per side in the order of {@link OutlineFace}. Animatable. */
    private final ValueFloat[] faceChannels = new ValueFloat[SIDES * CHANNELS];
    /** The parts of each color of the gradient, {@link #GRADIENT_PARTS} per color. Animatable. */
    private final ValueFloat[] gradientParts = new ValueFloat[OutlineGradient.MAX_STOPS * GRADIENT_PARTS.length];
    /** The transform of the gradient, in the order of {@link #GRADIENT_TRANSFORM}. Animatable. */
    private final ValueFloat[] rainbowTransform = new ValueFloat[RAINBOW_TRANSFORM.length];
    /** How many times the colors of the gradient repeat over the height of the form. Animatable. */
    public final ValueFloat gradientScale = new ValueFloat(GRADIENT_SCALE, 1F, OutlineGradient.MIN_CYCLES, OutlineGradient.MAX_CYCLES);
    private final ValueFloat[] gradientTransform = new ValueFloat[GRADIENT_TRANSFORM.length];

    public OutlineGeometryModifier()
    {
        this.add(this.colorR);
        this.add(this.colorG);
        this.add(this.colorB);
        this.add(this.colorA);
        this.add(this.width);
        this.add(this.rainbowSpeed);
        this.add(this.rainbowScale);
        this.add(this.rainbowGradient);
        this.add(this.rainbowPhase);
        this.add(this.deterministic);
        this.add(this.colorMode);

        for (OutlineFace face : OutlineFace.values())
        {
            for (int channel = 0; channel < CHANNELS; channel++)
            {
                ValueFloat value = new ValueFloat(face.paramId(OutlineFace.CHANNELS[channel]), 1F, 0F, 1F);

                this.faceChannels[face.ordinal() * CHANNELS + channel] = value;
                this.add(value);
            }
        }

        this.add(this.minBlock);
        this.add(this.omitInner);
        this.add(this.alphaMask);
        this.add(this.flatWalls);
        this.add(this.textureMode);
        this.add(this.textureMix);
        this.add(this.texture);
        this.add(this.luminous);
        this.add(this.glow);
        this.add(this.glowRadius);
        this.add(this.gradientCount);

        for (int stop = 0; stop < OutlineGradient.MAX_STOPS; stop++)
        {
            int argb = OutlineGradient.DEFAULT_COLORS[stop];
            float[] defaults = {(argb >> 16 & 255) / 255F, (argb >> 8 & 255) / 255F, (argb & 255) / 255F, 1F, OutlineGradient.DEFAULT_POSITIONS[stop]};

            for (int part = 0; part < GRADIENT_PARTS.length; part++)
            {
                /* The position is not limited (it wraps); the channels are 0 to 1 */
                ValueFloat value = part == 4 ? new ValueFloat(gradientParamId(stop, part), defaults[part]) : new ValueFloat(gradientParamId(stop, part), defaults[part], 0F, 1F);

                this.gradientParts[stop * GRADIENT_PARTS.length + part] = value;
                this.add(value);
            }
        }

        for (int i = 0; i < GRADIENT_TRANSFORM.length; i++)
        {
            this.gradientTransform[i] = new ValueFloat(GRADIENT_TRANSFORM[i], 0F);
            this.add(this.gradientTransform[i]);
            this.rainbowTransform[i] = new ValueFloat(RAINBOW_TRANSFORM[i], 0F);
            this.add(this.rainbowTransform[i]);
        }

        this.add(this.gradientScale);
    }

    /** The id of one part (an index of {@link #GRADIENT_PARTS}) of one color of the gradient, counting the colors from 0. */
    public static String gradientParamId(int stop, int part)
    {
        return "gradient_" + (stop + 1) + "_" + GRADIENT_PARTS[part];
    }

    /**
     * Rearranges the stored colors of the gradient: slot {@code i} takes what slot {@code sourceOf[i]} held, or its default when that is
     * negative, and the gradient has {@code count} colors afterwards. The keys of the tracks are the caller's, since they are not stored here.
     *
     * @param sourceOf one entry for each of the eight slots
     */
    public void remapGradientStops(int[] sourceOf, int count)
    {
        int parts = GRADIENT_PARTS.length;
        float[][] before = new float[OutlineGradient.MAX_STOPS][parts];

        for (int stop = 0; stop < OutlineGradient.MAX_STOPS; stop++)
        {
            for (int part = 0; part < parts; part++)
            {
                before[stop][part] = this.gradientPart(stop, part).get();
            }
        }

        for (int stop = 0; stop < OutlineGradient.MAX_STOPS; stop++)
        {
            int source = stop < sourceOf.length ? sourceOf[stop] : stop;

            if (source == stop)
            {
                continue;
            }

            for (int part = 0; part < parts; part++)
            {
                this.gradientPart(stop, part).set(source >= 0 && source < OutlineGradient.MAX_STOPS ? before[source][part] : gradientDefault(stop, part));
            }
        }

        this.gradientCount.set(count);
    }

    /** What a part of a color of the gradient is for a new color (the ones of a new modifier). */
    public static float gradientDefault(int stop, int part)
    {
        int argb = OutlineGradient.DEFAULT_COLORS[stop];

        return part == 4 ? OutlineGradient.DEFAULT_POSITIONS[stop] : part == 3 ? 1F : (argb >> (16 - part * 8) & 255) / 255F;
    }

    /** The color (counting from 0) that a track of the gradient belongs to, or -1 for any other id. */
    public static int gradientStopOf(String paramId)
    {
        return paramId != null && GRADIENT_PARAM.matcher(paramId).matches() ? Integer.parseInt(paramId.substring("gradient_".length(), paramId.indexOf('_', "gradient_".length()))) - 1 : -1;
    }

    /** One stored part of one color of the gradient. */
    public ValueFloat gradientPart(int stop, int part)
    {
        return this.gradientParts[stop * GRADIENT_PARTS.length + part];
    }

    /** One stored number of the transform of the rainbow (an index of {@link #RAINBOW_TRANSFORM}). */
    public ValueFloat rainbowTransform(int index)
    {
        return this.rainbowTransform[index];
    }

    /** The transform of the rainbow over the model at a tick, keyed or driven by a rule: a gradient with the default colors, which only carries the transform. */
    private OutlineGradient resolveRainbowTransform(ModifierKeyframeContext keyContext, ModifierKeyframeMaps maps, float tick)
    {
        String id = this.instanceId.get();
        float[] t = new float[RAINBOW_TRANSFORM.length];

        for (int i = 0; i < t.length; i++)
        {
            t[i] = ModifierParamResolver.resolveFloatHost(keyContext, maps, id, RAINBOW_TRANSFORM[i], tick, this.rainbowTransform(i).get());
        }

        return OutlineGradient.of(null, t[0], t[1], t[2], t[3], t[4], t[5], t[6], t[7], t[8]);
    }

    /** One stored number of the transform of the gradient (an index of {@link #GRADIENT_TRANSFORM}). */
    public ValueFloat gradientTransform(int index)
    {
        return this.gradientTransform[index];
    }

    /** The gradient at a tick: the shown colors and the transform, keyed or driven by a rule. */
    private OutlineGradient resolveGradient(ModifierKeyframeContext keyContext, ModifierKeyframeMaps maps, float tick)
    {
        String id = this.instanceId.get();
        List<OutlineGradient.Stop> stops = new ArrayList<>();
        int count = Math.max(OutlineGradient.MIN_STOPS, Math.min(OutlineGradient.MAX_STOPS, this.gradientCount.get()));

        for (int stop = 0; stop < count; stop++)
        {
            float[] values = new float[GRADIENT_PARTS.length];

            for (int part = 0; part < values.length; part++)
            {
                values[part] = ModifierParamResolver.resolveFloatHost(keyContext, maps, id, gradientParamId(stop, part), tick, this.gradientPart(stop, part).get());
            }

            stops.add(new OutlineGradient.Stop(pack(values[0], values[1], values[2], values[3]), values[4]));
        }

        float[] transform = new float[GRADIENT_TRANSFORM.length];

        for (int i = 0; i < transform.length; i++)
        {
            transform[i] = ModifierParamResolver.resolveFloatHost(keyContext, maps, id, GRADIENT_TRANSFORM[i], tick, this.gradientTransform(i).get());
        }

        return OutlineGradient.of(
            stops, transform[0], transform[1], transform[2], transform[3], transform[4], transform[5], transform[6], transform[7], transform[8],
            /* The scale is in half cycles: with the two default colors at 0 and 0.5, a scale of 1 shows them once from bottom to top */
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, GRADIENT_SCALE, tick, this.gradientScale.get()) * 0.5F
        );
    }

    /** The stored colors of the gradient, packed ARGB, as many as it has. */
    public int getGradientColor(int stop)
    {
        return pack(
            this.gradientPart(stop, 0).get(), this.gradientPart(stop, 1).get(),
            this.gradientPart(stop, 2).get(), this.gradientPart(stop, 3).get()
        );
    }

    public void setGradientColor(int stop, int argb)
    {
        this.gradientPart(stop, 3).set((argb >>> 24 & 255) / 255F);
        this.gradientPart(stop, 0).set((argb >> 16 & 255) / 255F);
        this.gradientPart(stop, 1).set((argb >> 8 & 255) / 255F);
        this.gradientPart(stop, 2).set((argb & 255) / 255F);
    }

    @Override
    public Link getType()
    {
        return OutlineGeometryModifierType.ID;
    }

    /** One stored channel (0 red, 1 green, 2 blue, 3 alpha) of the color of a side. */
    public ValueFloat faceChannel(OutlineFace face, int channel)
    {
        return this.faceChannels[face.ordinal() * CHANNELS + channel];
    }

    /** The stored main color, packed ARGB. */
    public int getColor()
    {
        return pack(this.colorR.get(), this.colorG.get(), this.colorB.get(), this.colorA.get());
    }

    public void setColor(int argb)
    {
        this.colorA.set((argb >>> 24 & 255) / 255F);
        this.colorR.set((argb >> 16 & 255) / 255F);
        this.colorG.set((argb >> 8 & 255) / 255F);
        this.colorB.set((argb & 255) / 255F);
    }

    /** The stored color of one side, packed ARGB. */
    public int getFaceColor(OutlineFace face)
    {
        return pack(
            this.faceChannel(face, 0).get(), this.faceChannel(face, 1).get(),
            this.faceChannel(face, 2).get(), this.faceChannel(face, 3).get()
        );
    }

    public void setFaceColor(OutlineFace face, int argb)
    {
        this.faceChannel(face, 3).set((argb >>> 24 & 255) / 255F);
        this.faceChannel(face, 0).set((argb >> 16 & 255) / 255F);
        this.faceChannel(face, 1).set((argb >> 8 & 255) / 255F);
        this.faceChannel(face, 2).set((argb & 255) / 255F);
    }

    /** The stored colors of the six sides. */
    public OutlineFaceColors getFaceColors()
    {
        return new OutlineFaceColors(
            this.getFaceColor(OutlineFace.FRONT), this.getFaceColor(OutlineFace.RIGHT), this.getFaceColor(OutlineFace.BACK),
            this.getFaceColor(OutlineFace.LEFT), this.getFaceColor(OutlineFace.TOP), this.getFaceColor(OutlineFace.BOTTOM)
        );
    }

    public void setFaceColors(OutlineFaceColors faces)
    {
        for (OutlineFace face : OutlineFace.values())
        {
            this.setFaceColor(face, faces.get(face));
        }
    }

    public OutlineGeometryColorMode getColorMode()
    {
        return OutlineGeometryColorMode.byId(this.colorMode.get());
    }

    public OutlineTextureMode getTextureMode()
    {
        return OutlineTextureMode.byId(this.textureMode.get());
    }

    private static int pack(float r, float g, float b, float a)
    {
        return channel(a) << 24 | channel(r) << 16 | channel(g) << 8 | channel(b);
    }

    private static int channel(float value)
    {
        return Math.round(Math.max(0F, Math.min(1F, value)) * 255F);
    }

    /** The color of one side at a tick: its four channels, keyed or driven by a rule, packed. */
    private int resolveFace(OutlineFace face, ModifierKeyframeContext keyContext, ModifierKeyframeMaps maps, float tick)
    {
        String id = this.instanceId.get();
        float[] channels = new float[CHANNELS];

        for (int channel = 0; channel < CHANNELS; channel++)
        {
            channels[channel] = ModifierParamResolver.resolveFloatHost(
                keyContext, maps, id, face.paramId(OutlineFace.CHANNELS[channel]), tick, this.faceChannel(face, channel).get()
            );
        }

        return pack(channels[0], channels[1], channels[2], channels[3]);
    }

    /**
     * The style at a tick: the keyed values (with the Variables rules in force on the host) for the animatable
     * parameters, the stored value for the rest. A rule may still override the packed main color as a whole.
     */
    public OutlineGeometryStyle style(ModifierKeyframeContext keyContext, ModifierKeyframeMaps maps, float tick)
    {
        String id = this.instanceId.get();
        ModifierOverrides overrides = maps == null ? null : maps.getEvaluationOverrides();
        int keyed = pack(
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "color_r", tick, this.colorR.get()),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "color_g", tick, this.colorG.get()),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "color_b", tick, this.colorB.get()),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "color_a", tick, this.colorA.get())
        );
        OutlineFaceColors faces = new OutlineFaceColors(
            this.resolveFace(OutlineFace.FRONT, keyContext, maps, tick),
            this.resolveFace(OutlineFace.RIGHT, keyContext, maps, tick),
            this.resolveFace(OutlineFace.BACK, keyContext, maps, tick),
            this.resolveFace(OutlineFace.LEFT, keyContext, maps, tick),
            this.resolveFace(OutlineFace.TOP, keyContext, maps, tick),
            this.resolveFace(OutlineFace.BOTTOM, keyContext, maps, tick)
        );

        return OutlineGeometryStyle.of(
            ModifierParamResolver.resolveColor(overrides, id, "color", keyed),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "width", tick, this.width.get()),
            this.getColorMode(),
            faces,
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "rainbow_speed", tick, this.rainbowSpeed.get()),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "rainbow_scale", tick, this.rainbowScale.get()),
            ModifierParamResolver.resolveBooleanHost(keyContext, maps, id, "rainbow_gradient", tick, this.rainbowGradient.get()),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "rainbow_phase", tick, this.rainbowPhase.get()),
            this.minBlock.get(),
            this.omitInner.get(),
            this.alphaMask.get(),
            tick,
            ModifierParamResolver.resolveBooleanHost(keyContext, maps, id, "deterministic", tick, this.deterministic.get()),
            this.getTextureMode(),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "texture_mix", tick, this.textureMix.get()),
            ModifierParamResolver.resolveLink(keyContext, maps, id, TEXTURE, tick, this.texture.get()),
            this.luminous.get(),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "glow", tick, this.glow.get()),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "glow_radius", tick, this.glowRadius.get()),
            this.getColorMode() == OutlineGeometryColorMode.GRADIENT ? this.resolveGradient(keyContext, maps, tick)
                : this.getColorMode() == OutlineGeometryColorMode.RAINBOW ? this.resolveRainbowTransform(keyContext, maps, tick) : OutlineGradient.DEFAULT,
            this.flatWalls.get()
        );
    }

    @Override
    public void contributeOutlineGeometry(OutlineGeometryTarget target, ModifierEnv env)
    {
        boolean enabled = !this.isMuted() && ModifierParamResolver.resolveBooleanHost(
            env.keyContext(), env.maps(), this.instanceId.get(), "enabled", env.tick(), this.enabled.get()
        );

        if (!enabled)
        {
            return;
        }

        LimbReach reach = LimbReach.of(this, env, target.prefix());

        if (reach.isNone())
        {
            return;
        }

        OutlineGeometryStyle style = this.style(env.keyContext(), env.maps(), env.tick());

        /* A body part that the modifier of an ancestor reaches lays the gradient along the height of that owner, so it goes on from the base */
        target.table().contribute(target.prefix().isEmpty() ? style : style.withInheritedGradient(), reach.limbs(), reach.whole(), this.renderLayers.included.get());
    }
}
