#version 330
#extension GL_ARB_separate_shader_objects : require
#include <bbs:glow_blur.glsl>
uniform sampler2D Sampler0;
#include <bbs:bbs_screen_pass.glsl>
layout(location = 0) in vec2 uv;
layout(location = 0) out vec4 fragColor;
void main()
{
    vec3 radiance = glowBlur(Sampler0, uv, Direction);
    fragColor = vec4(radiance, 0.0);
}
