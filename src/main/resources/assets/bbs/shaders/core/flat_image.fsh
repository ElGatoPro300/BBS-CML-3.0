#version 150

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
uniform float LeastAlpha;

in vec4 shade;
in vec2 place;

out vec4 fragColor;

void main()
{
    vec4 texel = texture(Sampler0, place);
    vec4 color = shade * texel;

    /* A hole is where the texture has no alpha, whatever the opacity is */
    if (texel.a < LeastAlpha || color.a <= 0.0)
    {
        discard;
    }

    fragColor = color * ColorModulator;
}
