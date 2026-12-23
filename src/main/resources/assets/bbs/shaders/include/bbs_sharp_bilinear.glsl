/* Sharp-bilinear UV resampling for pixel-art UI at fractional GUI scales.
 * Keeps texel centers crisp while linearly filtering only across the subpixel boundary. */
vec2 bbsSharpBilinearUv(vec2 uv, vec2 texSize)
{
    vec2 texel = uv * texSize;
    vec2 boxSize = clamp(fwidth(texel) * 0.75, vec2(1e-5), vec2(1.0));
    vec2 tx = texel - 0.5 * boxSize;
    vec2 txOffset = clamp((fract(tx) - (vec2(1.0) - boxSize)) / boxSize, vec2(0.0), vec2(1.0));

    return (floor(tx) + 0.5 + txOffset) / texSize;
}
