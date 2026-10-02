#version 330

#moj_import <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

in vec2 texCoord0;
in vec4 vertexColor;
flat in int selectedIndex;

out vec4 fragColor;

void main()
{
    vec4 sampleColor = texture(Sampler0, texCoord0);
    ivec3 encoded = ivec3(round(sampleColor.rgb * 255.0));
    int index = encoded.r | (encoded.g << 8) | (encoded.b << 16);

    if (sampleColor.a < 1.0 || selectedIndex <= 0 || index != selectedIndex)
    {
        discard;
    }

    fragColor = vec4(vertexColor.rgb, vertexColor.a * 0.5) * ColorModulator;
}
