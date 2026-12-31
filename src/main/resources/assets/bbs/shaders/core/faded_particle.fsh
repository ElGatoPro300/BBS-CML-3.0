#version 150

#moj_import <fog.glsl>

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in float vertexDistance;
in vec4 shade;
in vec2 place;

out vec4 fragColor;

/* A particle with the light of its place. A hole is where the texture has no alpha, whatever the opacity is */
void main()
{
    vec4 texel = texture(Sampler0, place);
    vec4 color = texel * shade * ColorModulator;

    if (texel.a < 0.1 || color.a <= 0.0)
    {
        discard;
    }

    fragColor = linear_fog(color, vertexDistance, FogStart, FogEnd, FogColor);
}
