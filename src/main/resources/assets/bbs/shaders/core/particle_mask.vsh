#version 330

#moj_import <bbs:bbs_model_fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec2 UV0;
in vec4 Color;
in ivec2 UV2;

uniform sampler2D Sampler2;

out vec3 bbsColorViewPosition;
out float sphericalVertexDistance;
out float cylindricalVertexDistance;
out vec2 texCoord0;
out vec4 particleColor;
out vec4 lightMapColor;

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
