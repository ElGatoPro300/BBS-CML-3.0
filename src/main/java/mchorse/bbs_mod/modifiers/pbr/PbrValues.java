package mchorse.bbs_mod.modifiers.pbr;

import mchorse.bbs_mod.utils.MathUtils;

/**
 * Immutable snapshot of synthetic PBR channel values (0..1 each) and target packing format.
 * All zeros means neutral (no synthetic override; file-based {@code _s}/{@code _n} maps apply).
 */
public record PbrValues(float smoothness, float metallic, float sss, float emission, float relief, PbrFormat format)
{
    public static final PbrValues EMPTY = new PbrValues(0F, 0F, 0F, 0F, 0F, PbrFormat.LAB_PBR);

    public PbrValues
    {
        format = format == null ? PbrFormat.LAB_PBR : format;
    }

    public PbrValues(float smoothness, float metallic, float sss, float emission, float relief)
    {
        this(smoothness, metallic, sss, emission, relief, PbrFormat.LAB_PBR);
    }

    public static PbrValues of(float smoothness, float metallic, float sss, float emission, float relief)
    {
        return of(smoothness, metallic, sss, emission, relief, PbrFormat.LAB_PBR);
    }

    public static PbrValues of(float smoothness, float metallic, float sss, float emission, float relief, PbrFormat format)
    {
        PbrFormat resolvedFormat = format == null ? PbrFormat.LAB_PBR : format;
        float s = MathUtils.clamp(smoothness, 0F, 1F);
        float m = MathUtils.clamp(metallic, 0F, 1F);
        float sub = resolvedFormat == PbrFormat.SEUS_PBR ? 0F : MathUtils.clamp(sss, 0F, 1F);
        float e = MathUtils.clamp(emission, 0F, 1F);
        float r = MathUtils.clamp(relief, 0F, 1F);

        if (s <= 0F && m <= 0F && sub <= 0F && e <= 0F && r <= 0F)
        {
            return EMPTY;
        }

        return new PbrValues(s, m, sub, e, r, resolvedFormat);
    }

    public boolean isNeutral()
    {
        return this.smoothness <= 0F && this.metallic <= 0F && this.sss <= 0F
            && this.emission <= 0F && this.relief <= 0F;
    }

    public PbrValues weighted(float weight)
    {
        float w = MathUtils.clamp(weight, 0F, 1F);

        if (w <= 0F || this.isNeutral())
        {
            return EMPTY;
        }

        if (w >= 1F)
        {
            return this;
        }

        return of(this.smoothness * w, this.metallic * w, this.sss * w, this.emission * w, this.relief * w, this.format);
    }

    /**
     * Composes this layer over {@code base} in stack order: non-zero channels replace earlier ones
     * while zero channels leave earlier stack layers intact.
     */
    public PbrValues composeOver(PbrValues base)
    {
        if (base == null || base.isNeutral())
        {
            return this;
        }

        if (this.isNeutral())
        {
            return base;
        }

        return new PbrValues(
            this.smoothness > 0F ? this.smoothness : base.smoothness,
            this.metallic > 0F ? this.metallic : base.metallic,
            this.sss > 0F ? this.sss : base.sss,
            this.emission > 0F ? this.emission : base.emission,
            this.relief > 0F ? this.relief : base.relief,
            this.format
        );
    }

    public String quantizedKey()
    {
        return this.format.id
            + ":" + Math.round(this.smoothness * 255F)
            + ":" + Math.round(this.metallic * 255F)
            + ":" + Math.round(this.sss * 255F)
            + ":" + Math.round(this.emission * 255F)
            + ":" + Math.round(this.relief * 255F);
    }
}
