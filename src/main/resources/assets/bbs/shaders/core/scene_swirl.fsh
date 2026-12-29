#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 v_uv;
layout(location = 0) out vec4 fragColor;

uniform sampler2D Sampler0;

layout(std140) uniform BBSPostSwirl
{
    /* How far the middle turns, in radians, and how far from it the picture turns: 1 is up to the top edge */
    vec2 u_swirl;
    float u_aspect;
};

#define u_sampler Sampler0

void main()
{
    vec2 shape = vec2(u_aspect, 1.0);
    vec2 from = (v_uv * 2.0 - 1.0) * shape;
    float near = clamp(1.0 - length(from) / max(u_swirl.y, 0.001), 0.0, 1.0);
    float angle = u_swirl.x * near * near;
    float s = sin(angle);
    float c = cos(angle);
    vec2 turned = vec2(from.x * c - from.y * s, from.x * s + from.y * c);

    fragColor = texture(u_sampler, turned / shape * 0.5 + 0.5);
}
