package mchorse.bbs_mod.modifiers.overlay;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.texture.TextureLayer;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTransition;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenMode;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenPbrFormat;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenStyle;

/**
 * A Texture Overlay whose tracks do not jump from one key to the next: between two keys of a track the image is made by a
 * transition. How it goes is a set of parameters of the modifier, keyed and reachable by rules.
 */
public class TransitionTextureModifier extends OverlayTextureModifier
{
    /** The index of a {@link TransitionTextureMode}. Between two keys, one way of going fades into the other. */
    public final ValueFloat mode = new ValueFloat("mode", (float) TransitionTextureMode.COLOR.ordinal(), 0F, TransitionTextureMode.OPTIONS.size() - 1F);
    /** Whether the blocks of a pixel dissolve change in the opposite order. */
    public final ValueBoolean reverse = new ValueBoolean("reverse", false);
    public final ValueFloat blockSize = new ValueFloat("block_size", 1F, 1F, 64F);
    public final ValueBoolean flash = new ValueBoolean("flash", false);
    public final ValueFloat flashR = new ValueFloat("flash_r", 1F, 0F, 1F);
    public final ValueFloat flashG = new ValueFloat("flash_g", 1F, 0F, 1F);
    public final ValueFloat flashB = new ValueFloat("flash_b", 1F, 0F, 1F);
    public final ValueBoolean pbrGlow = new ValueBoolean("pbr_glow", false);
    public final ValueFloat pbrGlowStrength = new ValueFloat("pbr_glow_strength", 1F, 0F, 2F);
    /** One of {@link TextureTweenPbrFormat}. Between two keys, the glow moves from one channel to the other. */
    public final ValueFloat pbrFormat = new ValueFloat("pbr_format", (float) TextureTweenPbrFormat.BOTH, 0F, (float) TextureTweenPbrFormat.BOTH);

    public TransitionTextureModifier()
    {
        this.add(this.mode);
        this.add(this.reverse);
        this.add(this.blockSize);
        this.add(this.flash);
        this.add(this.flashR);
        this.add(this.flashG);
        this.add(this.flashB);
        this.add(this.pbrGlow);
        this.add(this.pbrGlowStrength);
        this.add(this.pbrFormat);
    }

    /**
     * How a transition goes at a tick: one way, or two while the keys of the mode lead from one to the other.
     *
     * @param into the way {@code style} is fading into, or {@code null}
     * @param mix  how far into it, from 0 to {@link TextureLayer#FULL}
     */
    public record Styles(TextureTweenStyle style, TextureTweenStyle into, int mix)
    {
        /** Whether any of the two makes something between the keys of a track. */
        private boolean tweens()
        {
            return tweens(this.style) || (this.into != null && tweens(this.into));
        }

        private static boolean tweens(TextureTweenStyle style)
        {
            return style.mode() != TextureTweenMode.DIRECT_REPLACEMENT;
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public TrackReader reader(ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        Styles styles = this.styles(context, maps, tick);
        TrackReader plain = super.reader(context, maps, tick);

        return (path, opacity, useBelow) ->
        {
            int block = this.blockOf(maps, path, tick, styles.style().blockSize());
            KeyframeChannel<Link> channel = (KeyframeChannel<Link>) maps.get(path);
            TransitionWindow window = TransitionWindow.at(channel, tick);

            if (styles.tweens() && window != null && window.between())
            {
                int step = TextureTransition.stepOf(window.progress());

                if (window.changes() && step > 0 && step < TextureTransition.STEPS)
                {
                    /* What a side with no tween shows: the track as an overlay reads it */
                    Link cut = OverlayTextureTracks.sample(context, maps, path, tick);
                    TextureTransition transition = side(styles.style().withBlockSize(block), window, step, cut);

                    if (styles.into() != null)
                    {
                        transition = transition.into(side(styles.into().withBlockSize(block), window, step, cut), styles.mix());
                    }

                    return new TextureLayer(null, opacity, useBelow, transition);
                }

                Link image = step >= TextureTransition.STEPS ? window.to() : window.from();

                return image == null ? null : new TextureLayer(image, opacity, useBelow);
            }

            if (TransitionWindow.isGone(channel, tick, (at) -> this.styles(context, maps, at).style()))
            {
                /* Gone is transparent: over what is below it shows that, in its place it hides it */
                return useBelow ? null : new TextureLayer(null, opacity, false, new TextureTransition(null, null, 0, styles.style()));
            }

            return plain.read(path, opacity, useBelow);
        };
    }

    /**
     * The pixel block of the form a texture track belongs to: the keys of the block track of the form, with what the rules write
     * over the block size, or {@code shared}, the one of the modifier, while the form has none. Textures of other resolutions
     * need other blocks to look alike.
     */
    private int blockOf(ModifierKeyframeMaps maps, String path, float tick, int shared)
    {
        OverlayTextureTracks.Target target = OverlayTextureTracks.parse(ModifierKeyframePaths.extractTextureTrackTarget(path));

        if (target == null)
        {
            return shared;
        }

        String id = this.instanceId.get();
        KeyframeChannel<?> channel = maps.get(ModifierKeyframePaths.blockTrackPath(id, maps.getActiveBank(id), target.formId()));

        if (channel == null || channel.isEmpty())
        {
            return shared;
        }

        double keyed = ((Number) channel.interpolate(tick)).doubleValue();
        ModifierOverrides overrides = maps.getEvaluationOverrides();

        return (int) Math.round(overrides == null ? keyed : overrides.apply(id, "block_size", ValueType.INT, keyed));
    }

    private static TextureTransition side(TextureTweenStyle style, TransitionWindow window, int step, Link cut)
    {
        if (style.mode() != TextureTweenMode.DIRECT_REPLACEMENT)
        {
            return new TextureTransition(window.from(), window.to(), step, style);
        }

        /* The other image only tells the size of a transparent side */
        return new TextureTransition(cut, window.to() != null ? window.to() : window.from(), step, style);
    }

    /** How a transition goes at a tick: the keyed or stored parameters, with what the rules write over them. */
    public Styles styles(ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        ModifierKeyframeResolver.ChoiceBlend mode = this.choice(context, maps, "mode", tick, this.mode.get(), TransitionTextureMode.OPTIONS.size());
        ModifierKeyframeResolver.ChoiceBlend format = this.choice(context, maps, "pbr_format", tick, this.pbrFormat.get(), TextureTweenPbrFormat.BOTH + 1);
        float lab = emission(TextureTweenPbrFormat.writesLabPbr(format.from()), TextureTweenPbrFormat.writesLabPbr(format.to()), format.mix());
        float seus = emission(TextureTweenPbrFormat.writesSeusPbr(format.from()), TextureTweenPbrFormat.writesSeusPbr(format.to()), format.mix());
        int mix = TextureLayer.opacityOf(mode.mix());
        TextureTweenStyle from = this.style(context, maps, tick, mix >= TextureLayer.FULL ? mode.to() : mode.from(), lab, seus);

        if (mode.from() == mode.to() || mix <= 0 || mix >= TextureLayer.FULL)
        {
            return new Styles(from, null, 0);
        }

        return new Styles(from, this.style(context, maps, tick, mode.to(), lab, seus), mix);
    }

    private TextureTweenStyle style(ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick, int mode, float lab, float seus)
    {
        String id = this.instanceId.get();
        int color = channel(context, maps, "flash_r", tick, this.flashR.get()) << 16
            | channel(context, maps, "flash_g", tick, this.flashG.get()) << 8
            | channel(context, maps, "flash_b", tick, this.flashB.get());

        return new TextureTweenStyle(
            TransitionTextureMode.fromIndex(mode).tweenMode,
            ModifierParamResolver.resolveBooleanHost(context, maps, id, "reverse", tick, this.reverse.get()),
            ModifierParamResolver.resolveInt(context, maps, maps.getEvaluationOverrides(), id, "block_size", tick, Math.round(this.blockSize.get())),
            ModifierParamResolver.resolveBooleanHost(context, maps, id, "flash", tick, this.flash.get()),
            color,
            ModifierParamResolver.resolveBooleanHost(context, maps, id, "pbr_glow", tick, this.pbrGlow.get()),
            ModifierParamResolver.resolveFloatHost(context, maps, id, "pbr_glow_strength", tick, this.pbrGlowStrength.get()),
            lab,
            seus,
            /* The dissipation, which these are for, is not one of the transitions yet */
            false, 0.5F, 0.5F, 0.5F, 0F
        );
    }

    private int channel(ModifierKeyframeContext context, ModifierKeyframeMaps maps, String param, float tick, float stored)
    {
        float value = ModifierParamResolver.resolveFloatHost(context, maps, this.instanceId.get(), param, tick, stored);

        return Math.round(Math.max(0F, Math.min(1F, value)) * 255F);
    }

    /** A choice among options between its keys, with what the rules write over both ends. */
    private ModifierKeyframeResolver.ChoiceBlend choice(ModifierKeyframeContext context, ModifierKeyframeMaps maps, String param, float tick, float stored, int options)
    {
        String id = this.instanceId.get();
        String path = ModifierKeyframePaths.path(id, maps.getActiveBank(id), param);
        ModifierKeyframeResolver.ChoiceBlend keyed = ModifierKeyframeResolver.resolveChoiceBlend(context, maps, path, tick, Math.round(stored));

        return new ModifierKeyframeResolver.ChoiceBlend(
            this.ruled(maps.getEvaluationOverrides(), param, keyed.from(), options),
            this.ruled(maps.getEvaluationOverrides(), param, keyed.to(), options),
            keyed.mix()
        );
    }

    private int ruled(ModifierOverrides overrides, String param, int option, int options)
    {
        int value = overrides == null ? option : (int) overrides.apply(this.instanceId.get(), param, ValueType.ENUM, option, options);

        return Math.max(0, Math.min(options - 1, value));
    }

    /** The share of the glow a channel takes on the way from a format to another, in whole steps. */
    private static float emission(boolean from, boolean to, float mix)
    {
        float start = from ? 1F : 0F;
        float share = start + ((to ? 1F : 0F) - start) * mix;

        return Math.round(share * 255F) / 255F;
    }

    @Override
    public Link getType()
    {
        return TransitionTextureModifierType.ID;
    }
}
