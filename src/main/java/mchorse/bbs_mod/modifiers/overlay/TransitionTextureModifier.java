package mchorse.bbs_mod.modifiers.overlay;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver;
import mchorse.bbs_mod.modifiers.keyframes.ModifierLinks;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.texture.PoseSnapshot;
import mchorse.bbs_mod.utils.keyframes.texture.SilhouetteWave;
import mchorse.bbs_mod.utils.keyframes.texture.SurfaceTarget;
import mchorse.bbs_mod.utils.keyframes.texture.TextureLayer;
import mchorse.bbs_mod.utils.keyframes.texture.TextureSurface;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTransition;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenBridge;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenMode;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenPbrFormat;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenStyle;
import mchorse.bbs_mod.utils.keyframes.texture.TextureWaveShape;
import mchorse.bbs_mod.utils.keyframes.texture.WaveDepth;
import mchorse.bbs_mod.utils.keyframes.texture.WaveSilhouette;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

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

    /** Whether a dissipation turns each block into the next image instead of leaving it empty. */
    public final ValueBoolean replace = new ValueBoolean("replace", false);
    /*
     * Where the wave of a dissipation starts, in the box of the model of the owner at rest, which every body part that is a model
     * shares (a form without one has its own wave over the plane of its image); outside of 0 to 1 it starts outside the box
     */
    public final ValueFloat originX = new ValueFloat("origin_x", 0.5F, TextureTweenStyle.ORIGIN_MIN, TextureTweenStyle.ORIGIN_MAX);
    public final ValueFloat originY = new ValueFloat("origin_y", 0.5F, TextureTweenStyle.ORIGIN_MIN, TextureTweenStyle.ORIGIN_MAX);
    public final ValueFloat originZ = new ValueFloat("origin_z", 0.5F, TextureTweenStyle.ORIGIN_MIN, TextureTweenStyle.ORIGIN_MAX);
    /** How sharp the edge of a dissipation is, from soft (0) to pixel-hard (1). */
    public final ValueFloat edgeHardness = new ValueFloat("edge_hardness", 0F, 0F, 1F);

    /** How sharp the glow along the edge of a dissolve or a dissipation is, from fading (0) to solid (1). */
    public final ValueFloat flashHardness = new ValueFloat("flash_hardness", 0F, 0F, 1F);

    /** How wide that glow is, as a share of its normal width: 1 is the normal one, 0 none. */
    public final ValueFloat flashWidth = new ValueFloat("flash_width", 1F, 0F, TextureTweenStyle.FLASH_WIDTH_MAX);

    /** The index of a {@link TextureWaveShape}. Held from key to key: a wave does not morph from one shape into another. */
    public final ValueFloat waveShape = new ValueFloat("wave_shape", (float) TextureWaveShape.SPHERE.ordinal(), 0F, TextureWaveShape.values().length - 1F);

    /** The image whose outline a {@link TextureWaveShape#TEXTURE} wave grows as; keyed as a track of links, held. */
    public final ValueLink waveTexture = new ValueLink("wave_texture", null);
    /** The index of a {@link WaveDepth}, held from key to key. */
    public final ValueFloat waveDepth = new ValueFloat("wave_depth", (float) WaveDepth.PRISM.ordinal(), 0F, WaveDepth.values().length - 1F);
    /** In degrees, counterclockwise as seen from the front. */
    public final ValueFloat waveRotation = new ValueFloat("wave_rotation", 0F, -3600F, 3600F);
    public final ValueFloat waveWidth = new ValueFloat("wave_width", 1F, SilhouetteWave.MIN_STRETCH, 4F);
    public final ValueFloat waveHeight = new ValueFloat("wave_height", 1F, SilhouetteWave.MIN_STRETCH, 4F);

    /*
     * Keyed only: a key that is on takes the layout of the body parts for the shared wave from the film at its tick, until the
     * next key; one that is off goes back to the rest layout
     */
    public final ValueBoolean poseSnapshot = new ValueBoolean("pose_snapshot", false);

    /** Where the origin comes from: 0 the numbers, 1 the position of a replay of the film. */
    public final ValueFloat originSource = new ValueFloat("origin_source", 0F, 0F, 1F);
    /*
     * The uid of the replay the wave starts from (see Replay#uid). Keyed, between two keys the position goes from one replay
     * to the other. Without a film or a replay the numbers are used.
     */
    public final ValueString originReplay = new ValueString("origin_replay", "");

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
        this.add(this.replace);
        this.add(this.originX);
        this.add(this.originY);
        this.add(this.originZ);
        this.add(this.edgeHardness);
        this.add(this.flashHardness);
        this.add(this.flashWidth);
        this.add(this.waveShape);
        this.add(this.waveTexture);
        this.add(this.waveDepth);
        this.add(this.waveRotation);
        this.add(this.waveWidth);
        this.add(this.waveHeight);
        this.add(this.poseSnapshot);
        this.add(this.originSource);
        this.add(this.originReplay);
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
        private boolean dissipates()
        {
            return this.style.mode() == TextureTweenMode.DISSIPATION || (this.into != null && this.into.mode() == TextureTweenMode.DISSIPATION);
        }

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
    public TrackReader reader(ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick, Form root, List<String> paths)
    {
        Styles styles = this.fromReplay(this.styles(context, maps, tick), context, maps, tick, root, paths);
        TrackReader plain = super.reader(context, maps, tick, root, paths);
        Map<String, TextureSurface> surfaces = styles.dissipates() ? this.surfaces(maps, root, paths, styles.style(), this.snapshotAt(maps, root, tick)) : Map.of();

        return (path, node, opacity, useBelow) ->
        {
            TextureSurface surface = surfaces.get(ModifierKeyframePaths.extractTextureTrackTarget(path));

            if (surface == null)
            {
                surface = TextureSurface.plane();
            }

            int block = this.blockOf(maps, path, tick, styles.style().blockSize());
            KeyframeChannel<Link> channel = (KeyframeChannel<Link>) maps.get(path);
            TransitionWindow window = TransitionWindow.at(channel, tick);

            if (styles.tweens() && window != null && window.between())
            {
                int step = TextureTransition.stepOf(window.progress());

                if (runs(styles, window, step))
                {
                    /* What a side with no tween shows: the track as an overlay reads it */
                    Link cut = OverlayTextureTracks.sample(context, maps, path, tick);
                    TextureTransition transition = side(styles.style().withBlockSize(block), window, step, cut, surface);

                    if (styles.into() != null)
                    {
                        transition = transition.into(side(styles.into().withBlockSize(block), window, step, cut, surface), styles.mix());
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

            return plain.read(path, node, opacity, useBelow);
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
        KeyframeChannel<?> channel = maps.get(ModifierKeyframePaths.blockTrackPath(id, target.formId()));

        if (channel == null || channel.isEmpty())
        {
            return shared;
        }

        double keyed = ((Number) channel.interpolate(tick)).doubleValue();
        ModifierOverrides overrides = maps.getEvaluationOverrides();

        return (int) Math.round(overrides == null ? keyed : overrides.apply(id, "block_size", ValueType.INT, keyed));
    }

    /**
     * Whether texels have to be made at a step between two keys. A dissipation that replaces nothing runs even between two keys
     * of one image, and one of its ends is empty instead of an image.
     */
    private static boolean runs(Styles styles, TransitionWindow window, int step)
    {
        TextureTweenStyle style = styles.style();

        if (styles.into() == null && style.isForwardDissipation())
        {
            return step > 0 && window.from() != null;
        }

        if (styles.into() == null && style.isReverseDissipation())
        {
            return step < TextureTransition.STEPS && window.to() != null;
        }

        return window.changes() && step > 0 && step < TextureTransition.STEPS;
    }

    /**
     * What the wave of this pass crosses, for every texture with keys: they share one origin and one reach, so they end together.
     */
    private Map<String, TextureSurface> surfaces(ModifierKeyframeMaps maps, Form root, List<String> paths, TextureTweenStyle style, PoseSnapshot snapshot)
    {
        return TextureTweenBridge.surfaces(root, targets(maps, paths), style, snapshot);
    }

    /** What a wave has to cross: every texture with keys. */
    private static List<SurfaceTarget> targets(ModifierKeyframeMaps maps, List<String> paths)
    {
        List<SurfaceTarget> targets = new ArrayList<>();

        for (String path : paths)
        {
            KeyframeChannel<?> channel = maps.get(path);
            String id = ModifierKeyframePaths.extractTextureTrackTarget(path);
            OverlayTextureTracks.Target target = OverlayTextureTracks.parse(id);

            if (channel != null && !channel.isEmpty() && target != null)
            {
                String material = target.material().isEmpty() ? "" : OverlayTextureTracks.materialName(target.material());

                targets.add(new SurfaceTarget(id, target.chain(), material, TransitionWindow.firstImage(channel)));
            }
        }

        return targets;
    }

    /** The styles with the origin moved to the replay it comes from, when it does and there is one. */
    private Styles fromReplay(Styles styles, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick, Form root, List<String> paths)
    {
        Replay owner = root == null || !styles.dissipates() ? null : root.modifierPlayback.getReplay();
        String id = this.instanceId.get();

        if (owner == null || ModifierParamResolver.resolveInt(context, maps, maps.getEvaluationOverrides(), id, this.originSource.getId(), tick, Math.round(this.originSource.get())) != 1)
        {
            return styles;
        }

        String path = ModifierKeyframePaths.path(id, this.originReplay.getId());
        ModifierKeyframeResolver.StringBlend replay = ModifierKeyframeResolver.resolveStringBlend(context, maps, path, tick, this.originReplay.get());
        Vector3f offset = ReplayOrigin.offset(owner, replay.from(), replay.to(), replay.mix(), tick);
        Vector3f origin = offset == null ? null : TextureTweenBridge.originInBox(root, targets(maps, paths), offset);

        if (origin == null)
        {
            return styles;
        }

        /* In steps of a twentieth of the box, so a replay that moves makes a bounded number of waves */
        float x = Math.round(origin.x * 20F) / 20F;
        float y = Math.round(origin.y * 20F) / 20F;
        float z = Math.round(origin.z * 20F) / 20F;

        return new Styles(styles.style().withOrigin(x, y, z), styles.into() == null ? null : styles.into().withOrigin(x, y, z), styles.mix());
    }

    /** The snapshot the wave of a film pass is on at a tick, or {@code null} for the rest layout. */
    private PoseSnapshot snapshotAt(ModifierKeyframeMaps maps, Form root, float tick)
    {
        Replay replay = root == null ? null : root.modifierPlayback.getReplay();
        String id = this.instanceId.get();
        KeyframeChannel<?> channel = replay == null ? null
            : maps.get(ModifierKeyframePaths.path(id, this.poseSnapshot.getId()));

        if (channel == null)
        {
            return null;
        }

        Keyframe<?> held = null;

        for (Keyframe<?> key : channel.getKeyframes())
        {
            if (key.getTick() <= tick)
            {
                held = key;
            }
        }

        if (held == null)
        {
            return null;
        }

        double on = Boolean.TRUE.equals(held.getValue()) ? 1D : 0D;
        ModifierOverrides rules = maps.getEvaluationOverrides();

        if (rules != null)
        {
            on = rules.apply(id, this.poseSnapshot.getId(), ValueType.BOOL, on);
        }

        return on >= 0.5D ? new PoseSnapshot(replay, held.getTick()) : null;
    }

    private static TextureTransition side(TextureTweenStyle style, TransitionWindow window, int step, Link cut, TextureSurface surface)
    {
        if (style.mode() != TextureTweenMode.DIRECT_REPLACEMENT)
        {
            TextureTransition made = new TextureTransition(window.from(), window.to(), step, style);

            /* Only a dissipation looks at the surface: the other modes share their textures between models */
            return style.mode() == TextureTweenMode.DISSIPATION ? made.over(surface) : made;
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

        TextureWaveShape shape = this.shapeAt(context, maps, tick);

        return new TextureTweenStyle(
            TransitionTextureMode.fromIndex(mode).tweenMode,
            this.keyedFlag(context, maps, "reverse", tick, this.reverse.get()),
            ModifierParamResolver.resolveInt(context, maps, maps.getEvaluationOverrides(), id, "block_size", tick, Math.round(this.blockSize.get())),
            this.keyedFlag(context, maps, "flash", tick, this.flash.get()),
            color,
            this.keyedFlag(context, maps, "pbr_glow", tick, this.pbrGlow.get()),
            this.keyedFloat(context, maps, "pbr_glow_strength", tick, this.pbrGlowStrength.get()),
            lab,
            seus,
            this.keyedFlag(context, maps, "replace", tick, this.replace.get()),
            this.origin(context, maps, "origin_x", tick, this.originX.get()),
            this.origin(context, maps, "origin_y", tick, this.originY.get()),
            this.origin(context, maps, "origin_z", tick, this.originZ.get()),
            this.keyedFloat(context, maps, "edge_hardness", tick, this.edgeHardness.get()),
            this.keyedFloat(context, maps, "flash_hardness", tick, this.flashHardness.get()),
            this.keyedFloat(context, maps, "flash_width", tick, this.flashWidth.get()),
            shape,
            shape == TextureWaveShape.TEXTURE ? this.silhouetteAt(context, maps, tick) : null);
    }

    /** The shape of the nearer key: the one behind while the keys hold, as they do unless another interpolation is picked. */
    private TextureWaveShape shapeAt(ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        ModifierKeyframeResolver.ChoiceBlend shape = this.choice(context, maps, "wave_shape", tick, this.waveShape.get(), TextureWaveShape.values().length);

        return TextureWaveShape.fromIndex(shape.mix() < 0.5F ? shape.from() : shape.to());
    }

    /**
     * The outline a custom wave grows as, turned and stretched in whole degrees and hundredths, so a moving one makes a bounded
     * number of waves.
     *
     * @return {@code null} with no image that can be read, which leaves a sphere
     */
    private SilhouetteWave silhouetteAt(ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        Link image = ModifierParamResolver.resolveLink(context, maps, this.instanceId.get(), "wave_texture", tick, this.waveTexture.get());
        WaveSilhouette outline = TextureTweenBridge.silhouette(ModifierLinks.normalize(image));

        if (outline == null)
        {
            return null;
        }

        ModifierKeyframeResolver.ChoiceBlend depth = this.choice(context, maps, "wave_depth", tick, this.waveDepth.get(), WaveDepth.values().length);

        return new SilhouetteWave(
            outline,
            Math.round(this.keyedFloat(context, maps, "wave_rotation", tick, this.waveRotation.get())),
            Math.round(this.keyedFloat(context, maps, "wave_width", tick, this.waveWidth.get()) * 100F) / 100F,
            Math.round(this.keyedFloat(context, maps, "wave_height", tick, this.waveHeight.get()) * 100F) / 100F,
            WaveDepth.fromIndex(depth.mix() < 0.5F ? depth.from() : depth.to())
        );
    }

    /** An origin in hundredths, so a moving one makes a bounded number of waves. */
    private float origin(ModifierKeyframeContext context, ModifierKeyframeMaps maps, String param, float tick, float stored)
    {
        return Math.round(this.keyedFloat(context, maps, param, tick, stored) * 100F) / 100F;
    }

    private int channel(ModifierKeyframeContext context, ModifierKeyframeMaps maps, String param, float tick, float stored)
    {
        float value = this.keyedFloat(context, maps, param, tick, stored);

        return Math.round(Math.max(0F, Math.min(1F, value)) * 255F);
    }

    /** A choice among options between its keys, with what the rules write over both ends. */
    private ModifierKeyframeResolver.ChoiceBlend choice(ModifierKeyframeContext context, ModifierKeyframeMaps maps, String param, float tick, float stored, int options)
    {
        String id = this.instanceId.get();
        String path = ModifierKeyframePaths.path(id, param);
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
