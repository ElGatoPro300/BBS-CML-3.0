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
    /** The id of an {@link OutlineTextureMode}. Stored, not keyed. */
    public final ValueString textureMode = new ValueString("texture_mode", OutlineTextureMode.REPLACE.id);
    /** The share of the texture in the Mix mode. Animatable. */
    public final ValueFloat textureMix = new ValueFloat("texture_mix", OutlineGeometryStyle.DEFAULT_MIX, 0F, 1F);
    /** Whether the outline is luminous (not lit) or lit like the model. Stored, not keyed. */
    public final ValueBoolean luminous = new ValueBoolean("luminous", true);
    /** The intensity of the halo around the outline; 0 is off. Animatable. */
    public final ValueFloat glow = new ValueFloat("glow", OutlineGeometryStyle.DEFAULT_GLOW, OutlineGeometryStyle.MIN_GLOW, OutlineGeometryStyle.MAX_GLOW);
    /** The color of the glow. Animatable. */
    public final ValueFloat glowR = new ValueFloat("glow_r", 1F, 0F, 1F);
    public final ValueFloat glowG = new ValueFloat("glow_g", 1F, 0F, 1F);
    public final ValueFloat glowB = new ValueFloat("glow_b", 1F, 0F, 1F);
    /** How far the halo spreads. Animatable. */
    public final ValueFloat glowRadius = new ValueFloat("glow_radius", OutlineGeometryStyle.DEFAULT_GLOW_RADIUS, 0F, OutlineGeometryStyle.MAX_GLOW_RADIUS);
    /** The image of the outline, keyed like the texture tracks of the forms; {@code null} is the texture of the form. */
    public final ValueLink texture = new ValueLink(TEXTURE, null);

    /** The channels of the color of each side, {@link #CHANNELS} per side in the order of {@link OutlineFace}. Animatable. */
    private final ValueFloat[] faceChannels = new ValueFloat[SIDES * CHANNELS];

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
        this.add(this.textureMode);
        this.add(this.textureMix);
        this.add(this.texture);
        this.add(this.luminous);
        this.add(this.glowR);
        this.add(this.glowG);
        this.add(this.glowB);
        this.add(this.glow);
        this.add(this.glowRadius);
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
            pack(
                ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "glow_r", tick, this.glowR.get()),
                ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "glow_g", tick, this.glowG.get()),
                ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "glow_b", tick, this.glowB.get()),
                1F
            )
        );
    }

    @Override
    public void contributeOutlineGeometry(OutlineGeometryTarget target, ModifierEnv env)
    {
        boolean enabled = !this.muted.get() && ModifierParamResolver.resolveBooleanHost(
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

        target.table().contribute(this.style(env.keyContext(), env.maps(), env.tick()), reach.limbs(), reach.whole());
    }
}
