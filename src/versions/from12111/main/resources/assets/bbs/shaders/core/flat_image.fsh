#version 330

#moj_import <minecraft:dynamictransforms.glsl>

#ifdef BBS_FAINT
#define LEAST_ALPHA 0.0
#else
#define LEAST_ALPHA 0.1
#endif

uniform sampler2D Sampler0;

in vec4 shade;
in vec2 place;

out vec4 fragColor;

void main()
{
    vec4 texel = texture(Sampler0, place);
    vec4 color = shade * texel;

    /* A hole is where the texture has no alpha, whatever the opacity is */
    if (texel.a < LEAST_ALPHA || color.a <= 0.0)
    {
        discard;
    }

    fragColor = color * ColorModulator;
}
