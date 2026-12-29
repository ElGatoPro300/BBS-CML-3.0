#version 150

uniform sampler2D u_sampler;
/* The picture before the first step, and how much of the result covers it: less than 0 while there are steps left */
uniform sampler2D u_original;
uniform float u_strength;

/* The brightness of the pixels that move goes from x to y */
uniform vec2 u_range;
uniform int u_step;
uniform int u_vertical;
uniform int u_reverse;
uniform int u_mode;
uniform int u_invert;

out vec4 fragColor;

float getLight(vec3 color)
{
    return dot(color, vec3(0.299, 0.587, 0.114));
}

float getKey(vec3 color)
{
    float high = max(color.r, max(color.g, color.b));
    float range = high - min(color.r, min(color.g, color.b));

    if (u_mode == 0)
    {
        return getLight(color);
    }

    if (u_mode == 2)
    {
        return high > 0.0 ? range / high : 0.0;
    }

    if (range <= 0.0)
    {
        return 0.0;
    }

    float hue = high == color.r ? (color.g - color.b) / range : high == color.g ? 2.0 + (color.b - color.r) / range : 4.0 + (color.r - color.g) / range;

    return fract(hue / 6.0 + 1.0);
}

bool moves(vec3 color)
{
    float light = getLight(color);

    return (light >= u_range.x && light <= u_range.y) != (u_invert == 1);
}

/* Each step compares pairs of pixels, and the next step the other pairs: little by little the pixels go to their place */
void main()
{
    ivec2 at = ivec2(gl_FragCoord.xy);
    vec4 own = texelFetch(u_sampler, at, 0);

    if (u_strength >= 0.0)
    {
        fragColor = mix(texelFetch(u_original, at, 0), own, clamp(u_strength, 0.0, 1.0));

        return;
    }

    ivec2 size = textureSize(u_sampler, 0);
    int along = u_vertical == 1 ? at.y : at.x;
    bool first = ((along + u_step) & 1) == 0;
    int other = first ? along + 1 : along - 1;

    fragColor = own;

    if (other < 0 || other >= (u_vertical == 1 ? size.y : size.x))
    {
        return;
    }

    vec4 pair = texelFetch(u_sampler, u_vertical == 1 ? ivec2(at.x, other) : ivec2(other, at.y), 0);

    if (moves(own.rgb) && moves(pair.rgb))
    {
        float before = getKey(first ? own.rgb : pair.rgb);
        float after = getKey(first ? pair.rgb : own.rgb);

        if (u_reverse == 1 ? before < after : before > after)
        {
            fragColor = pair;
        }
    }
}
