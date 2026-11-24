#version 150

uniform sampler2D Sampler0;
/* The distance of the neighbours looked at, in pixels (jump flooding: it halves from one pass to the next) */
uniform int Jump;

out vec4 fragColor;

/* One pass of jump flooding: the nearest opaque texel of the nine pixels a jump away, the nearest by the distance of the largest of the two axes (a
   square, not a circle, so the grown outline has square corners). */
void main()
{
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    ivec2 size = textureSize(Sampler0, 0);
    vec2 center = vec2(pixel);
    vec2 best = vec2(-1.0);
    float bestDistance = 1.0e30;

    for (int dy = -1; dy <= 1; dy++)
    {
        for (int dx = -1; dx <= 1; dx++)
        {
            ivec2 at = pixel + ivec2(dx, dy) * Jump;

            if (at.x < 0 || at.y < 0 || at.x >= size.x || at.y >= size.y)
            {
                continue;
            }

            vec4 seed = texelFetch(Sampler0, at, 0);

            if (seed.x < 0.0)
            {
                continue;
            }

            float distance = max(abs(seed.x - center.x), abs(seed.y - center.y));

            if (distance < bestDistance)
            {
                bestDistance = distance;
                best = seed.xy;
            }
        }
    }

    fragColor = best.x < 0.0 ? vec4(-1.0, -1.0, 0.0, 0.0) : vec4(best, 0.0, 1.0);
}
