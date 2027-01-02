package mchorse.bbs_mod.forms.renderers.mob;

/** Optional in-water override for mob form rendering (implemented on {@code Entity} by {@code EntityWaterMixin}). */
public interface EntityWaterOverride
{
    Boolean bbs$getWaterOverride();

    void bbs$setWaterOverride(Boolean touchingWater);
}
