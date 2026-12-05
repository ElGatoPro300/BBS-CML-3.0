package mchorse.bbs_mod.utils.keyframes.texture;

/**
 * How a tween goes from one image to another. The texture track reads it from a keyframe and a Texture Transition from its
 * parameters; the generator only knows this.
 *
 * @param mode         one of {@link TextureTweenMode}
 * @param blockSize    the side of the blocks of texels that change together, from 1 to 64
 * @param flashColor   RGB
 * @param labEmission  how much of the glow of the flash goes to the LabPBR channel, from 0 to 1
 * @param seusEmission the same for the SEUS PBR channel; a format of {@link TextureTweenPbrFormat} is one or both at 1
 * @param originX      where the dissipation starts, from 0 to 1 across the box it is measured in on each axis; beyond them it
 *                     starts outside
 * @param flashHardness how sharp the glow along an edge is, from fading (0) to solid (1); its width stays
 * @param flashWidth   how wide that glow is, as a share of its normal width: 1 is the normal one, 0 none
 * @param shape        how the wave of a dissipation measures its way; {@code null} is the default, a sphere
 * @param silhouette   the outline a {@link TextureWaveShape#TEXTURE} wave grows as, or {@code null}
 */
public record TextureTweenStyle(
    int mode,
    boolean reverse,
    int blockSize,
    boolean flash,
    int flashColor,
    boolean pbrGlow,
    float pbrGlowStrength,
    float labEmission,
    float seusEmission,
    boolean replace,
    float originX,
    float originY,
    float originZ,
    float edgeHardness,
    float flashHardness,
    float flashWidth,
    TextureWaveShape shape,
    SilhouetteWave silhouette
)
{
    /* An origin can lie well outside the box: a body part may be above or beside the owner */
    public static final float ORIGIN_MIN = -2F;
    public static final float ORIGIN_MAX = 3F;
    public static final float FLASH_WIDTH_MAX = 4F;
    /* The numbers of a user stay between the two above; an origin taken from a replay may be much farther */
    private static final float ORIGIN_FAR = 1024F;

    public TextureTweenStyle
    {
        mode = TextureTweenMode.clamp(mode);
        blockSize = Math.max(1, Math.min(64, blockSize));
        flashColor &= 0xFFFFFF;
        pbrGlowStrength = Math.max(0F, Math.min(2F, pbrGlowStrength));
        labEmission = unit(labEmission);
        seusEmission = unit(seusEmission);
        originX = origin(originX);
        originY = origin(originY);
        originZ = origin(originZ);
        edgeHardness = unit(edgeHardness);
        flashHardness = unit(flashHardness);
        flashWidth = Math.max(0F, Math.min(FLASH_WIDTH_MAX, flashWidth));
        shape = shape == null ? TextureWaveShape.SPHERE : shape;
    }

    /** This style with blocks of another side. */
    public TextureTweenStyle withBlockSize(int side)
    {
        return side == this.blockSize ? this : new TextureTweenStyle(
            this.mode, this.reverse, side, this.flash, this.flashColor, this.pbrGlow, this.pbrGlowStrength,
            this.labEmission, this.seusEmission, this.replace, this.originX, this.originY, this.originZ, this.edgeHardness, this.flashHardness, this.flashWidth, this.shape, this.silhouette
        );
    }

    public TextureTweenStyle withOrigin(float x, float y, float z)
    {
        return new TextureTweenStyle(
            this.mode, this.reverse, this.blockSize, this.flash, this.flashColor, this.pbrGlow, this.pbrGlowStrength,
            this.labEmission, this.seusEmission, this.replace, x, y, z, this.edgeHardness, this.flashHardness, this.flashWidth, this.shape, this.silhouette
        );
    }

    /** The way the wave of a dissipation has to go to an offset from its origin (see {@link TextureWaveShape#distance}). */
    public float distance(float dx, float dy, float dz, float widthRatio, float depthRatio)
    {
        return this.silhouette != null
            ? this.silhouette.distance(dx, dy, dz, widthRatio, depthRatio)
            : this.shape.distance(dx, dy, dz, widthRatio, depthRatio);
    }

    /** A dissipation that leaves nothing of its first image instead of turning it into the second. */
    public boolean isForwardDissipation()
    {
        return this.mode == TextureTweenMode.DISSIPATION && !this.replace && !this.reverse;
    }

    /** A dissipation that brings its second image out of nothing. */
    public boolean isReverseDissipation()
    {
        return this.mode == TextureTweenMode.DISSIPATION && !this.replace && this.reverse;
    }

    private static float origin(float value)
    {
        return Math.max(-ORIGIN_FAR, Math.min(ORIGIN_FAR, value));
    }

    private static float unit(float value)
    {
        return Math.max(0F, Math.min(1F, value));
    }
}
