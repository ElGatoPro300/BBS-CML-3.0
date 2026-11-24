#version 330

uniform sampler2D Sampler0;
/* The image the field was made from: the color of the nearest opaque texel is the color of the outline where it is textured */
uniform sampler2D Sampler1;
/* The width, in pixels of the field */
uniform float Radius;
/* 1: the result carries the color of the nearest opaque texel of the image (the image goes on past its edge); 0: it is white */
uniform int Colored;
/* How the field sits over the image: the pixels of the image along each side and the margin around it */
uniform vec3 Grid;
/* 1: the pixels of the image itself have no coverage, only the ring past it (a form that is translucent must not show the outline through itself) */
uniform int Hollow;

out vec4 fragColor;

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
