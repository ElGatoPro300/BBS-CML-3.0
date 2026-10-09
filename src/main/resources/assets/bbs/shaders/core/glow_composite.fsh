#version 150
#moj_import <bbs:glow_blur.glsl>
uniform sampler2D Sampler0;
uniform vec2 Direction;
in vec2 uv;
out vec4 fragColor;
void main()
{
    vec3 radiance = glowBlur(Sampler0, uv, Direction);
    fragColor = vec4(vec3(1.0) - exp(-radiance * 0.25), 0.0);
}
