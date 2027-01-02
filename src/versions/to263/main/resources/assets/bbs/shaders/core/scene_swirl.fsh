#version 150

uniform sampler2D u_sampler;
uniform float u_aspect;
/* How far the middle turns, in radians, and how far from it the picture turns: 1 is up to the top edge */
uniform vec2 u_swirl;

in vec2 v_uv;
out vec4 fragColor;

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
