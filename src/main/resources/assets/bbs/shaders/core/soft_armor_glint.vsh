#version 330
#extension GL_ARB_separate_shader_objects : require

#include <bbs:bbs_model_fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

layout(location = 0) in vec3 Position;
layout(location = 2) in vec2 UV0;

layout(location = 0) out float sphericalVertexDistance;
layout(location = 1) out float cylindricalVertexDistance;
layout(location = 2) out vec2 glintCoord;
layout(location = 3) out vec2 maskCoord;

void main()
{
    vec3 viewPosition = (ModelViewMat * vec4(Position, 1.0)).xyz;
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    sphericalVertexDistance = fog_spherical_distance(bbsModelFogPosition(viewPosition));
    cylindricalVertexDistance = fog_cylindrical_distance(bbsModelFogPosition(viewPosition));
    glintCoord = (TextureMat * vec4(UV0, 0.0, 1.0)).xy;
    maskCoord = UV0;
}
