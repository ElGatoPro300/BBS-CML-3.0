/* One RGB/alpha contract for texture and geometry-aware surface passes. */
vec4 bbsApplySurfaceColor(vec4 source, vec4 tint, int mode, float weight)
{
    if (mode == 1)
    {
        float strength = clamp(tint.a, -1.0, 1.0);
        vec3 painted = strength >= 0.0 ? mix(source.rgb, tint.rgb, strength)
            : source.rgb * mix(vec3(1.0), tint.rgb, -strength);
        return vec4(mix(source.rgb, painted, weight), source.a);
    }
    /* A redraw that has no weight here draws nothing, so it does not write or blend at all */
    if (weight <= 0.0)
    {
        discard;
    }
    if (mode == 2)
    {
        return vec4(source.rgb * tint.rgb, source.a * weight * clamp(abs(tint.a), 0.0, 1.0));
    }
    /* A luminous paint: the flat colour of the tint, as opaque as its intensity says. */
    if (mode == 3)
    {
        return vec4(tint.rgb, source.a * weight * clamp(tint.a, 0.0, 1.0));
    }
    return source;
}
