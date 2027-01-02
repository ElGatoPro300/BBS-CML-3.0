#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

#include <bbs:bbs_outline_mask.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
/* The mark of the cube of a mesh that has one for every vertex, in two parts of 15 bits; the overlay, which this program has no use for, for the rest */
layout(location = 3) in ivec2 UV1;

layout(location = 0) out vec2 uv;
layout(location = 1) out float alpha;
layout(location = 2) out float viewZ;
layout(location = 3) flat out float cube;

void main()
{
    vec4 viewPos = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    uv = UV0;
    alpha = Color.a;
    viewZ = -viewPos.z;
    cube = OutlineCube.z > 0.5 ? OutlineCube.x + float(UV1.x) + float(UV1.y) * 32768.0 : OutlineCube.x;
}
