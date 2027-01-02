#version 330
#extension GL_ARB_separate_shader_objects : require

#include <bbs:bbs_outline_flat_pass.glsl>

uniform sampler2D Sampler0;

layout(location = 0) in vec2 uv;
layout(location = 0) out vec4 fragColor;

/* The alpha of a texel the program of the outline keeps: the same limit the vanilla programs discard by */
const float THRESHOLD = 0.1;

/* The field holds, for every pixel, the pixel of an opaque texel nearest to it, as its integer coordinates (x, y) with the w set; -1 where there is none yet.
   This pass starts it: an opaque texel is its own nearest one. */
void main()
{
    vec2 tap = uv * Scale + Offset;
    bool inside = tap.x >= Crop.x && tap.y >= Crop.y && tap.x <= Crop.z && tap.y <= Crop.w;

    /* The texel the pixel lies on, whatever the filter of the image is: a pixel of the field finer than the image reads one texel, not a blend of four */
    ivec2 size = textureSize(Sampler0, 0);
    ivec2 texel = clamp(ivec2(floor(tap * vec2(size))), ivec2(0), size - 1);
    bool opaque = inside && texelFetch(Sampler0, texel, 0).a >= THRESHOLD;

    fragColor = opaque ? vec4(floor(gl_FragCoord.xy), 0.0, 1.0) : vec4(-1.0, -1.0, 0.0, 0.0);
}
