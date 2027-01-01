package mchorse.bbs_mod.modifiers.outlinegeometry;

import mchorse.bbs_mod.modifiers.outlinegradient.OutlineGradient;
import mchorse.bbs_mod.modifiers.outlinepercube.OutlinePerCube;
import mchorse.bbs_mod.resources.Link;

import java.util.ArrayList;
import java.util.List;

/**
 * How one Outline (Geometry) looks: the width of the shell, the color mode with its colors, and the filters that choose
 * which cubes get a shell. The numbers are clamped to what the renderer accepts, so an out of range or non-finite value
 * from a keyframe or a rule cannot reach it. Zero-UI.
 *
 * @param color        packed ARGB of the Solid mode, and the alpha of the Rainbow mode
 * @param width        width of the shell in model pixels, measured in the model (it thins with the distance)
 * @param mode         how the outline is colored
 * @param faces        the colors of the six sides, used by the Faces mode
 * @param rainbowSpeed speed of the rainbow, only used by the Rainbow mode
 * @param rainbowScale how stretched the rainbow is over the form, only used with the gradient
 * @param rainbowGradient whether the hue changes over the model (otherwise the whole outline has one color that changes with
 *                     the time)
 * @param rainbowPhase where the cycle of the rainbow starts, in cycles
 * @param tick         the clock of the modifier, in ticks, that moves the rainbow (the frame, not the wall clock); 0 outside the
 *                     Rainbow mode or off the frame clock, so two styles that look the same are equal whatever the time
 * @param deterministic whether the rainbow runs on the clock of the frame (the tick of the modifier: it stops when the timeline does
 *                     and an export is the same every time) instead of the wall clock; true outside the Rainbow mode
 * @param minBlock     a cube fully enclosed by larger ones gets no shell when its largest side is below this size in
 *                     model pixels; 0 turns the filter off
 * @param omitInner    leave out the faces of the shell that lie inside another shell (the joints between cubes)
 * @param alphaMask    leave out the parts of the shell over the transparent areas of the texture
 * @param textureMode  how the texture and the color combine
 * @param textureMix   the share of the texture in the Mix mode (0 the color, 1 the texture)
 * @param texture      the image of the outline, or {@code null} for the texture of the form
 * @param luminous     whether the outline is luminous (not lit, as an emissive paint) or lit like the model
 * @param glow         the intensity of the halo around the outline; 0 is off
 * @param glowRadius   how far the halo spreads
 * @param glowTint     the color the glow of the layer is tinted with (packed RGB; white for the glow of the outline alone), which a glow of a color
 *                     modifier on the form sets; the alpha is not used
 * @param gradient     the colors and the transform of the Gradient mode; the default one in the other modes, so two styles that look the
 *                     same are equal
 * @param walls        whether a flat part (a cuboid with no thickness along an axis) gets walls along the edges of its outline, as a cube would
 * @param perCube      how much of the outline shows over the form itself: 0 only its outer edge, 1 the outline of every cube over what is behind it,
 *                     in between the inner lines with that opacity (the outer edge is the same)
 */
public record OutlineGeometryStyle(
    int color,
    float width,
    OutlineGeometryColorMode mode,
    OutlineFaceColors faces,
    float rainbowSpeed,
    float rainbowScale,
    boolean rainbowGradient,
    float rainbowPhase,
    float minBlock,
    boolean omitInner,
    boolean alphaMask,
    float tick,
    boolean deterministic,
    OutlineTextureMode textureMode,
    float textureMix,
    Link texture,
    boolean luminous,
    float glow,
    float glowRadius,
    int glowTint,
    OutlineGradient gradient,
    boolean walls,
    float perCube
)
{
    public static final int DEFAULT_COLOR = 0xFFFFFFFF;
    /** Half a model pixel: a clear line on a 16 pixel cube that does not swallow the detail of the texture. */
    public static final float DEFAULT_WIDTH = 0.5F;
    public static final float MAX_WIDTH = 8F;
    public static final float DEFAULT_SPEED = 1F;
    public static final float MAX_SPEED = 10F;
    public static final float DEFAULT_SCALE = 1F;
    public static final float MIN_SCALE = 0F;
    public static final float MAX_SCALE = 100F;
    public static final float DEFAULT_MIN_BLOCK = 0F;
    public static final float MAX_MIN_BLOCK = 16F;
    public static final float DEFAULT_MIX = 0.5F;
    public static final float DEFAULT_GLOW = 0F;
    public static final float MIN_GLOW = -1F;
    public static final float MAX_GLOW = 65504F;
    public static final float DEFAULT_GLOW_RADIUS = 8F;
    public static final float MAX_GLOW_RADIUS = 128F;

    /** The style of a new modifier. */
    public static final OutlineGeometryStyle DEFAULT = new OutlineGeometryStyle(
        DEFAULT_COLOR, DEFAULT_WIDTH, OutlineGeometryColorMode.SOLID, OutlineFaceColors.DEFAULT,
        DEFAULT_SPEED, DEFAULT_SCALE, false, 0F, DEFAULT_MIN_BLOCK, false, true, 0F, true, OutlineTextureMode.REPLACE, DEFAULT_MIX, null, true, DEFAULT_GLOW, DEFAULT_GLOW_RADIUS, 0xFFFFFF, OutlineGradient.DEFAULT, true, OutlinePerCube.AROUND_FORM
        );

    /** The same with the rainbow in its default form: one color for the whole outline that changes with the time, no phase. */
    public static OutlineGeometryStyle of(
        int color,
        float width,
        OutlineGeometryColorMode mode,
        OutlineFaceColors faces,
        float rainbowSpeed,
        float rainbowScale,
        float minBlock,
        boolean omitInner,
        boolean alphaMask
    )
    {
        return of(color, width, mode, faces, rainbowSpeed, rainbowScale, false, 0F, minBlock, omitInner, alphaMask);
    }

    /** The same at tick 0. */
    public static OutlineGeometryStyle of(
        int color,
        float width,
        OutlineGeometryColorMode mode,
        OutlineFaceColors faces,
        float rainbowSpeed,
        float rainbowScale,
        boolean rainbowGradient,
        float rainbowPhase,
        float minBlock,
        boolean omitInner,
        boolean alphaMask
    )
    {
        return of(color, width, mode, faces, rainbowSpeed, rainbowScale, rainbowGradient, rainbowPhase, minBlock, omitInner, alphaMask, 0F);
    }

    /** A style with every number brought into its range (a non-finite one falls back to its default). */
    public static OutlineGeometryStyle of(
        int color,
        float width,
        OutlineGeometryColorMode mode,
        OutlineFaceColors faces,
        float rainbowSpeed,
        float rainbowScale,
        boolean rainbowGradient,
        float rainbowPhase,
        float minBlock,
        boolean omitInner,
        boolean alphaMask,
        float tick
    )
    {
        return of(color, width, mode, faces, rainbowSpeed, rainbowScale, rainbowGradient, rainbowPhase, minBlock, omitInner, alphaMask, tick, true);
    }

    /** The same with the clock of the rainbow chosen, and the outline not textured. */
    public static OutlineGeometryStyle of(
        int color,
        float width,
        OutlineGeometryColorMode mode,
        OutlineFaceColors faces,
        float rainbowSpeed,
        float rainbowScale,
        boolean rainbowGradient,
        float rainbowPhase,
        float minBlock,
        boolean omitInner,
        boolean alphaMask,
        float tick,
        boolean deterministic
    )
    {
        return of(color, width, mode, faces, rainbowSpeed, rainbowScale, rainbowGradient, rainbowPhase, minBlock, omitInner, alphaMask, tick, deterministic, OutlineTextureMode.REPLACE, DEFAULT_MIX, null);
    }

    /** The same with the texture of the outline: how it combines with the color, the mix amount and the image; luminous. */
    public static OutlineGeometryStyle of(
        int color,
        float width,
        OutlineGeometryColorMode mode,
        OutlineFaceColors faces,
        float rainbowSpeed,
        float rainbowScale,
        boolean rainbowGradient,
        float rainbowPhase,
        float minBlock,
        boolean omitInner,
        boolean alphaMask,
        float tick,
        boolean deterministic,
        OutlineTextureMode textureMode,
        float textureMix,
        Link texture
    )
    {
        return of(color, width, mode, faces, rainbowSpeed, rainbowScale, rainbowGradient, rainbowPhase, minBlock, omitInner, alphaMask, tick, deterministic, textureMode, textureMix, texture, true);
    }

    /** The same with the outline luminous (not lit) or lit, and without a halo. */
    public static OutlineGeometryStyle of(
        int color,
        float width,
        OutlineGeometryColorMode mode,
        OutlineFaceColors faces,
        float rainbowSpeed,
        float rainbowScale,
        boolean rainbowGradient,
        float rainbowPhase,
        float minBlock,
        boolean omitInner,
        boolean alphaMask,
        float tick,
        boolean deterministic,
        OutlineTextureMode textureMode,
        float textureMix,
        Link texture,
        boolean luminous
    )
    {
        return of(color, width, mode, faces, rainbowSpeed, rainbowScale, rainbowGradient, rainbowPhase, minBlock, omitInner, alphaMask, tick, deterministic, textureMode, textureMix, texture, luminous, DEFAULT_GLOW, DEFAULT_GLOW_RADIUS);
    }

    /** The same with the halo: its intensity and how far it spreads, and the default gradient. */
    public static OutlineGeometryStyle of(
        int color,
        float width,
        OutlineGeometryColorMode mode,
        OutlineFaceColors faces,
        float rainbowSpeed,
        float rainbowScale,
        boolean rainbowGradient,
        float rainbowPhase,
        float minBlock,
        boolean omitInner,
        boolean alphaMask,
        float tick,
        boolean deterministic,
        OutlineTextureMode textureMode,
        float textureMix,
        Link texture,
        boolean luminous,
        float glow,
        float glowRadius
    )
    {
        return of(color, width, mode, faces, rainbowSpeed, rainbowScale, rainbowGradient, rainbowPhase, minBlock, omitInner, alphaMask, tick, deterministic, textureMode, textureMix, texture, luminous, glow, glowRadius, OutlineGradient.DEFAULT);
    }

    /** The same with the colors and the transform of the Gradient mode. */
    public static OutlineGeometryStyle of(
        int color,
        float width,
        OutlineGeometryColorMode mode,
        OutlineFaceColors faces,
        float rainbowSpeed,
        float rainbowScale,
        boolean rainbowGradient,
        float rainbowPhase,
        float minBlock,
        boolean omitInner,
        boolean alphaMask,
        float tick,
        boolean deterministic,
        OutlineTextureMode textureMode,
        float textureMix,
        Link texture,
        boolean luminous,
        float glow,
        float glowRadius,
        OutlineGradient gradient
    )
    {
        return of(color, width, mode, faces, rainbowSpeed, rainbowScale, rainbowGradient, rainbowPhase, minBlock, omitInner, alphaMask, tick, deterministic, textureMode, textureMix, texture, luminous, glow, glowRadius, gradient, true);
    }

    public static OutlineGeometryStyle of(
        int color,
        float width,
        OutlineGeometryColorMode mode,
        OutlineFaceColors faces,
        float rainbowSpeed,
        float rainbowScale,
        boolean rainbowGradient,
        float rainbowPhase,
        float minBlock,
        boolean omitInner,
        boolean alphaMask,
        float tick,
        boolean deterministic,
        OutlineTextureMode textureMode,
        float textureMix,
        Link texture,
        boolean luminous,
        float glow,
        float glowRadius,
        OutlineGradient gradient,
        boolean walls
    )
    {
        return new OutlineGeometryStyle(
            color,
            finite(width, DEFAULT_WIDTH, 0F, MAX_WIDTH),
            mode == null ? OutlineGeometryColorMode.SOLID : mode,
            faces == null ? OutlineFaceColors.DEFAULT : faces,
            finite(rainbowSpeed, DEFAULT_SPEED, 0F, MAX_SPEED),
            finite(rainbowScale, DEFAULT_SCALE, MIN_SCALE, MAX_SCALE),
            rainbowGradient,
            Float.isFinite(rainbowPhase) ? rainbowPhase : 0F,
            finite(minBlock, DEFAULT_MIN_BLOCK, 0F, MAX_MIN_BLOCK),
            omitInner,
            alphaMask,
            mode == OutlineGeometryColorMode.RAINBOW && deterministic && Float.isFinite(tick) ? tick : 0F,
            mode != OutlineGeometryColorMode.RAINBOW || deterministic,
            textureMode == null ? OutlineTextureMode.REPLACE : textureMode,
            finite(textureMix, DEFAULT_MIX, 0F, 1F),
            texture,
            luminous,
            finite(glow, DEFAULT_GLOW, MIN_GLOW, MAX_GLOW),
            finite(glowRadius, DEFAULT_GLOW_RADIUS, 0F, MAX_GLOW_RADIUS),
            0xFFFFFF,
            (mode == OutlineGeometryColorMode.GRADIENT || mode == OutlineGeometryColorMode.RAINBOW && rainbowGradient) && gradient != null ? gradient : OutlineGradient.DEFAULT,
            walls,
            OutlinePerCube.AROUND_FORM
        );
    }

    private static float finite(float value, float fallback, float min, float max)
    {
        return Float.isFinite(value) ? Math.max(min, Math.min(max, value)) : fallback;
    }

    /**
     * The same style for the layer a body part gets from the modifier of an ancestor form: its gradient (in the Gradient mode, or the Rainbow one that is a gradient) is laid along the height of
     * the owner, so it runs on from the base to the part. Any other mode has nothing to lay, and the style is the same.
     */
    public OutlineGeometryStyle withInheritedGradient()
    {
        if (this.mode != OutlineGeometryColorMode.GRADIENT && !(this.mode == OutlineGeometryColorMode.RAINBOW && this.rainbowGradient))
        {
            return this;
        }

        return new OutlineGeometryStyle(
            this.color, this.width, this.mode, this.faces,
            this.rainbowSpeed, this.rainbowScale, this.rainbowGradient, this.rainbowPhase, this.minBlock, this.omitInner, this.alphaMask, this.tick, this.deterministic,
            this.textureMode, this.textureMix, this.texture, this.luminous,
            this.glow, this.glowRadius, this.glowTint, this.gradient.asInherited(), this.walls, this.perCube
        );
    }

    /** The same style with the outline over the form itself shown this much (see {@link #perCube}); a value that is almost one of the two ends is that end. */
    public OutlineGeometryStyle withPerCube(float perCube)
    {
        float value = OutlinePerCube.snap(perCube);

        if (value == this.perCube)
        {
            return this;
        }

        return new OutlineGeometryStyle(
            this.color, this.width, this.mode, this.faces, this.rainbowSpeed, this.rainbowScale, this.rainbowGradient, this.rainbowPhase,
            this.minBlock, this.omitInner, this.alphaMask, this.tick, this.deterministic, this.textureMode, this.textureMix, this.texture, this.luminous,
            this.glow, this.glowRadius, this.glowTint, this.gradient, this.walls, value
        );
    }

    /** The same style with every alpha multiplied by an opacity (0 to 1): the outline of a copy that is fading. */
    public OutlineGeometryStyle withOpacity(float opacity)
    {
        return new OutlineGeometryStyle(
            OutlineFaceColors.fade(this.color, opacity), this.width, this.mode, this.faces.withOpacity(opacity),
            this.rainbowSpeed, this.rainbowScale, this.rainbowGradient, this.rainbowPhase, this.minBlock, this.omitInner, this.alphaMask, this.tick, this.deterministic,
            this.textureMode, this.textureMix, this.texture, this.luminous,
            this.glow, this.glowRadius, this.glowTint, this.gradient.withOpacity(opacity), this.walls, this.perCube
        );
    }

    /** The same with a glow of its own added to: the intensity is summed and the radius is the larger one (the radius of a layer with no glow is the new one). */
    public OutlineGeometryStyle withExtraGlow(float intensity, float radius, int tint)
    {
        OutlineGeometryStyle summed = of(
            this.color, this.width, this.mode, this.faces, this.rainbowSpeed, this.rainbowScale, this.rainbowGradient, this.rainbowPhase, this.minBlock, this.omitInner,
            this.alphaMask, this.tick, this.deterministic, this.textureMode, this.textureMix, this.texture, this.luminous,
            this.glow + intensity, this.glow <= 0F ? radius : Math.max(this.glowRadius, radius), this.gradient
        );
        float before = Math.max(0F, this.glow);
        float total = before + intensity;
        int mixed = 0;

        /* The tint is the average of the two, each weighted by its intensity */
        for (int shift = 0; shift < 24; shift += 8)
        {
            float channel = total <= 0F ? 255F : (before * (this.glowTint >> shift & 255) + intensity * (tint >> shift & 255)) / total;

            mixed |= Math.round(Math.max(0F, Math.min(255F, channel))) << shift;
        }

        return new OutlineGeometryStyle(
            summed.color, summed.width, summed.mode, summed.faces, summed.rainbowSpeed, summed.rainbowScale, summed.rainbowGradient, summed.rainbowPhase, summed.minBlock,
            summed.omitInner, summed.alphaMask, summed.tick, summed.deterministic, summed.textureMode, summed.textureMix, summed.texture, summed.luminous,
            summed.glow, summed.glowRadius, mixed, summed.gradient, this.walls, this.perCube
        );
    }

    /**
     * The colors of the outline as a gradient over the model, when it has one: the Gradient mode, or the rainbow that changes over the model, which
     * is a gradient of the six colors of the rainbow that repeats as many times over the height of the form as the scale says and runs with the clock.
     *
     * @param seconds the clock of the rainbow, in seconds
     * @return the gradient, or {@code null} when the colors do not change over the model
     */
    public OutlineGradient asGradient(float seconds)
    {
        if (this.mode == OutlineGeometryColorMode.GRADIENT)
        {
            return this.gradient;
        }

        if (this.mode != OutlineGeometryColorMode.RAINBOW || !this.rainbowGradient)
        {
            return null;
        }

        List<OutlineGradient.Stop> stops = new ArrayList<>();
        int alpha = this.color & 0xFF000000;

        for (int i = 0; i < 6; i++)
        {
            float hue = i / 6F;

            stops.add(new OutlineGradient.Stop(alpha | rainbow(hue, 0F) << 16 | rainbow(hue, 2F / 3F) << 8 | rainbow(hue, 1F / 3F), hue));
        }

        float shift = this.rainbowScale > 0F ? (seconds * this.rainbowSpeed * 0.25F - this.rainbowPhase) / this.rainbowScale : 0F;
        OutlineGradient moved = this.gradient;

        /* The transform of the rainbow is the one of the style; the clock moves it further along the gradient */
        OutlineGradient rainbow = OutlineGradient.of(stops, moved.tx(), moved.ty() + shift, moved.tz(), moved.rx(), moved.ry(), moved.rz(), moved.px(), moved.py(), moved.pz(), this.rainbowScale);

        return moved.inherited() ? rainbow.asInherited() : rainbow;
    }

    /** One channel of the rainbow, 0 to 255: the same function as the program of the shell. */
    private static int rainbow(float hue, float shift)
    {
        float x = hue + shift;
        float fraction = x - (float) Math.floor(x);

        return Math.round(Math.max(0F, Math.min(1F, Math.abs(fraction * 6F - 3F) - 1F)) * 255F);
    }

    /**
     * The same style with the colors taken out: one white color with the alpha of the first color, in the Solid mode. The first of the two draws
     * of a gradient that multiplies a texture under a shader pack (the texture lit by the pack), before the gradient multiplies it.
     */
    public OutlineGeometryStyle withoutColors()
    {
        return new OutlineGeometryStyle(
            this.baseColor() | 0x00FFFFFF, this.width, OutlineGeometryColorMode.SOLID, this.faces, this.rainbowSpeed, this.rainbowScale, this.rainbowGradient, this.rainbowPhase,
            this.minBlock, this.omitInner, this.alphaMask, this.tick, this.deterministic, this.textureMode, this.textureMix, this.texture, this.luminous,
            this.glow, this.glowRadius, this.glowTint, OutlineGradient.DEFAULT, this.walls, this.perCube
        );
    }

    /**
     * The same style with the texture left out (the color only). The first of the two draws of a texture that adds to the color, screens it
     * or mixes with it under a shader pack, which the texture then does over what that drew.
     */
    public OutlineGeometryStyle withoutTexture()
    {
        return new OutlineGeometryStyle(
            this.color, this.width, this.mode, this.faces, this.rainbowSpeed, this.rainbowScale, this.rainbowGradient, this.rainbowPhase,
            this.minBlock, this.omitInner, this.alphaMask, this.tick, this.deterministic, OutlineTextureMode.REPLACE, this.textureMix, this.texture, this.luminous,
            this.glow, this.glowRadius, this.glowTint, this.gradient, this.walls, this.perCube
        );
    }

    /** The same style with the texture only: one white color, in the Multiply mode, and no glow and not luminous. The second of those two draws. */
    public OutlineGeometryStyle textureOnly()
    {
        return new OutlineGeometryStyle(
            0xFFFFFFFF, this.width, OutlineGeometryColorMode.SOLID, this.faces, this.rainbowSpeed, this.rainbowScale, this.rainbowGradient, this.rainbowPhase,
            this.minBlock, this.omitInner, this.alphaMask, this.tick, this.deterministic, OutlineTextureMode.MULTIPLY, this.textureMix, this.texture, false,
            0F, this.glowRadius, 0xFFFFFF, OutlineGradient.DEFAULT, this.walls, this.perCube
        );
    }

    /**
     * The same style with only the colors: no texture, no glow, not luminous. The second of the two draws of a gradient that multiplies a
     * texture under a shader pack, which multiplies what the first one drew.
     */
    public OutlineGeometryStyle onlyColors()
    {
        return new OutlineGeometryStyle(
            this.color, this.width, this.mode, this.faces, this.rainbowSpeed, this.rainbowScale, this.rainbowGradient, this.rainbowPhase,
            this.minBlock, this.omitInner, this.alphaMask, this.tick, this.deterministic, OutlineTextureMode.REPLACE, this.textureMix, this.texture, false,
            0F, this.glowRadius, 0xFFFFFF, this.gradient, this.walls, this.perCube
        );
    }

    /** The color of the layers that show one color: the main one, or the first of the gradient in that mode. */
    public int baseColor()
    {
        return this.mode == OutlineGeometryColorMode.GRADIENT ? this.gradient.firstColor() : this.color;
    }

    /**
     * @return the alpha of the most see-through color it shows, never 0 for one that fades to nothing (a gradient): under 1 the shell lets what is
     *         behind it be seen, whatever the opacity of the form
     */
    public float lowestAlpha()
    {
        int lowest = 255;

        if (this.mode == OutlineGeometryColorMode.FACES)
        {
            for (OutlineFace face : OutlineFace.values())
            {
                int alpha = this.faces.get(face) >>> 24;

                /* A face with no color is not drawn */
                lowest = alpha == 0 ? lowest : Math.min(lowest, alpha);
            }
        }
        else if (this.mode == OutlineGeometryColorMode.GRADIENT)
        {
            for (OutlineGradient.Stop stop : this.gradient.stops())
            {
                lowest = Math.min(lowest, stop.argb() >>> 24);
            }
        }
        else
        {
            lowest = this.color >>> 24;
        }

        return Math.max(1, lowest) / 255F;
    }

    /** Whether it draws anything: some visible color in its mode, and not zero wide. */
    public boolean isVisible()
    {
        if (this.width <= 0F)
        {
            return false;
        }

        if (this.mode == OutlineGeometryColorMode.GRADIENT)
        {
            return this.gradient.isVisible();
        }

        return this.mode == OutlineGeometryColorMode.FACES ? this.faces.isVisible() : (this.color >>> 24) > 0;
    }
}
