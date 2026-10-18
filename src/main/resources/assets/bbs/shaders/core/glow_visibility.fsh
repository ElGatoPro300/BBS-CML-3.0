#version 330
#extension GL_ARB_separate_shader_objects : require
#include <bbs:outline_visibility.glsl>
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;
#include <bbs:bbs_screen_pass.glsl>
layout(location = 0) in vec2 uv;
layout(location = 0) out vec4 fragColor;
void main()
{
    ivec2 size = textureSize(Sampler0, 0);
    ivec2 pixel = clamp(ivec2(uv * vec2(size)), ivec2(0), size - 1);
    float depth = texelFetch(Sampler1, pixel, 0).r;
    fragColor = outlineSourceVisible(depth, outlineSceneDepth(Sampler2, pixel, size, SceneSampleRadius))
        ? texelFetch(Sampler0, pixel, 0) : vec4(0.0);
}
