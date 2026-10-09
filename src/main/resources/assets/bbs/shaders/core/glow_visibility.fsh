#version 150
#moj_import <bbs:outline_visibility.glsl>
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;
uniform int SceneSampleRadius;
in vec2 uv;
out vec4 fragColor;
void main()
{
    ivec2 size = textureSize(Sampler0, 0);
    ivec2 pixel = clamp(ivec2(uv * vec2(size)), ivec2(0), size - 1);
    float depth = texelFetch(Sampler1, pixel, 0).r;
    fragColor = outlineSourceVisible(depth, outlineSceneDepth(Sampler2, pixel, size, SceneSampleRadius))
        ? texelFetch(Sampler0, pixel, 0) : vec4(0.0);
}
