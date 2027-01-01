#version 330
#extension GL_ARB_separate_shader_objects : require

/* Puts a picture with transparency over a flat color, or over a checkerboard. */

layout(location = 0) in vec2 v_uv;
layout(location = 0) out vec4 fragColor;

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;

layout(std140) uniform BBSPostMatteCompose
{
    vec3 u_background;
    /* The side of a square of the checkerboard, in pixels, or 0 for none */
    float u_checker;
    float u_premultiplied;
};

#define u_color Sampler0
#define u_alpha Sampler1

void main()
{
    vec3 color = texture(u_color, v_uv).rgb;
    float alpha = texture(u_alpha, v_uv).a;
    vec3 background = u_background;

    if (u_checker > 0.0)
    {
        vec2 square = floor(gl_FragCoord.xy / u_checker);

        background = vec3(mod(square.x + square.y, 2.0) < 0.5 ? 0.25 : 0.4);
    }

    fragColor = vec4((u_premultiplied > 0.5 ? color : color * alpha) + background * (1.0 - alpha), 1.0);
}
