#version 150

uniform sampler2D Sampler0;
/* The width, in pixels of the field */
uniform float Radius;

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

    fragColor = vec4(1.0, 1.0, 1.0, clamp(Radius - distance + THRESHOLD, 0.0, 1.0));
}
