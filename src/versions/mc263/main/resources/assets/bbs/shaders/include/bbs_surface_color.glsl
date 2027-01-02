#ifndef BBS_BBS_SURFACE_COLOR_GLSL
#define BBS_BBS_SURFACE_COLOR_GLSL

/* One RGB/alpha contract for texture and geometry-aware surface passes. */
/* flatMix (0 to 1) is only read by the glow: 0 the color multiplies the colors of the form, 1 it is the color that is drawn, as a flat one. */
vec4 bbsApplySurfaceColor(vec4 source, vec4 tint, int mode, float weight, float flatMix)
{
    if (mode == 1)
    {
        float strength = clamp(tint.a, -1.0, 1.0);
        vec3 painted = strength >= 0.0 ? mix(source.rgb, tint.rgb, strength)
            : source.rgb * (1.0 + strength) * mix(vec3(1.0), tint.rgb, -strength);
        return vec4(mix(source.rgb, painted, weight), source.a);
    }
    /* A redraw that has no weight here draws nothing, so it does not write or blend at all */
    if (weight <= 0.0)
    {
        discard;
    }
    if (mode == 2)
    {
        return vec4(mix(source.rgb * tint.rgb, tint.rgb, clamp(flatMix, 0.0, 1.0)), source.a * weight * clamp(abs(tint.a), 0.0, 1.0));
    }
    /* A luminous paint: the flat colour of the tint, as opaque as its intensity says. */
    if (mode == 3)
    {
        return vec4(tint.rgb, source.a * weight * clamp(tint.a, 0.0, 1.0));
    }
    return source;
}
#endif
