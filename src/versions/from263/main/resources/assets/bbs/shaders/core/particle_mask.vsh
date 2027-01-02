#version 330
#extension GL_ARB_separate_shader_objects : require

#include <bbs:bbs_model_fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec2 UV0;
layout(location = 2) in vec4 Color;
layout(location = 3) in ivec2 UV2;

uniform sampler2D Sampler2;

layout(location = 0) out vec3 bbsColorViewPosition;
layout(location = 1) out float sphericalVertexDistance;
layout(location = 2) out float cylindricalVertexDistance;
layout(location = 3) out vec2 texCoord0;
layout(location = 4) out vec4 particleColor;
layout(location = 5) out vec4 lightMapColor;

void main()
{
    bbsColorViewPosition = (ModelViewMat * vec4(Position, 1.0)).xyz;
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);

    sphericalVertexDistance = fog_spherical_distance(bbsModelFogPosition(bbsColorViewPosition));
    cylindricalVertexDistance = fog_cylindrical_distance(bbsModelFogPosition(bbsColorViewPosition));
    texCoord0 = UV0;
    particleColor = Color;
    lightMapColor = texelFetch(Sampler2, UV2 / 16, 0);
}
