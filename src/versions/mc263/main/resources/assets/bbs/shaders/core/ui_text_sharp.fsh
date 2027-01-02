#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <bbs:bbs_sharp_bilinear.glsl>

uniform sampler2D Sampler0;

layout(location = 0) in vec4 vertexColor;
layout(location = 1) in vec2 texCoord0;

layout(location = 0) out vec4 fragColor;

void main()
{
    vec2 uv = bbsSharpBilinearUv(texCoord0, vec2(textureSize(Sampler0, 0)));
    vec4 color = texture(Sampler0, uv) * vertexColor * ColorModulator;

    if (color.a <= 0.004)
    {
        discard;
    }

    fragColor = color;
}
