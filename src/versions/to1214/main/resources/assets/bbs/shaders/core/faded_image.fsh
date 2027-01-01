#version 150

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;

in vec4 shade;
in vec2 place;

out vec4 fragColor;

/* An image with no light. A hole is where the texture has no alpha, whatever the opacity is */
void main()
{
    vec4 texel = texture(Sampler0, place);
    vec4 color = texel * shade * ColorModulator;

    if (texel.a < 0.1 || color.a <= 0.0)
    {
        discard;
    }

    fragColor = color;
}
