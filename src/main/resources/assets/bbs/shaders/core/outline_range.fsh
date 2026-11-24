#version 330
#extension GL_ARB_separate_shader_objects : require

#include <bbs:bbs_outline_flat_pass.glsl>

uniform sampler2D Sampler0;
/* The image the field was made from: the color of the nearest opaque texel is the color of the outline where it is textured */
uniform sampler2D Sampler1;

layout(location = 0) out vec4 fragColor;

/* The level the programs cut at */
const float THRESHOLD = 0.1;

/* The field as a coverage: white, with an alpha of 1 up to the width from an opaque texel and a ramp of one pixel past it that crosses the level the programs
   cut at exactly at the width. The distance is measured from the edge of the opaque texel (half a pixel from its center), by the larger of the two axes. */
void main()
{
    vec4 seed = texelFetch(Sampler0, ivec2(gl_FragCoord.xy), 0);

    if (seed.x < 0.0)
    {
        fragColor = vec4(1.0, 1.0, 1.0, 0.0);

        return;
    }

    vec2 away = max(abs(floor(gl_FragCoord.xy) - seed.xy) - 0.5, 0.0);
    float distance = max(away.x, away.y);

    vec3 color = vec3(1.0);

    if (Colored != 0)
    {
        /* The texel of the field is a place of the image (the same map the seed pass made the other way): the nearest opaque texel's color */
        vec2 source = (seed.xy + 0.5 - vec2(Grid.z)) / Grid.xy;
        ivec2 size = textureSize(Sampler1, 0);

        color = texelFetch(Sampler1, clamp(ivec2(floor(source * vec2(size))), ivec2(0), size - 1), 0).rgb;
    }

    float coverage = clamp(Radius - distance + THRESHOLD, 0.0, 1.0);

    /* An opaque texel is its own nearest one, at no distance */
    if (Hollow != 0 && distance <= 0.0)
    {
        coverage = 0.0;
    }

    fragColor = vec4(color, coverage);
}
