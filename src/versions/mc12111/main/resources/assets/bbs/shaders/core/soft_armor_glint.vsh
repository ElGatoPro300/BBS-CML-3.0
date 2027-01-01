#version 330

#moj_import <bbs:bbs_model_fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec2 UV0;

out float sphericalVertexDistance;
out float cylindricalVertexDistance;
out vec2 glintCoord;
out vec2 maskCoord;

void main()
{
    vec3 viewPosition = (ModelViewMat * vec4(Position, 1.0)).xyz;
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    sphericalVertexDistance = fog_spherical_distance(bbsModelFogPosition(viewPosition));
    cylindricalVertexDistance = fog_cylindrical_distance(bbsModelFogPosition(viewPosition));
    glintCoord = (TextureMat * vec4(UV0, 0.0, 1.0)).xy;
    maskCoord = UV0;
}
