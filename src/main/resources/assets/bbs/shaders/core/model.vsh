#version 330

#moj_import <minecraft:light.glsl>
#moj_import <bbs:bbs_model_fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>
#moj_import <minecraft:sample_lightmap.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

uniform mat3 NormalMat;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;

out vec3 bbsColorViewPosition;
out float sphericalVertexDistance;
out float cylindricalVertexDistance;
out vec4 vertexColor;
out vec4 lightMapColor;
out vec4 overlayColor;
out vec2 texCoord0;
out vec4 normal;

void main()
{
    bbsColorViewPosition = (ModelViewMat * vec4(Position, 1.0)).xyz;
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);

    sphericalVertexDistance = fog_spherical_distance(bbsModelFogPosition(bbsColorViewPosition));
    cylindricalVertexDistance = fog_cylindrical_distance(bbsModelFogPosition(bbsColorViewPosition));
    vec3 fixNormal = normalize(NormalMat * Normal);
#ifdef BBS_FRAMEBUFFER
    vertexColor = Color;
    lightMapColor = vec4(1.0);
    overlayColor = vec4(0.0, 0.0, 0.0, 1.0);
#else
#ifdef BBS_NO_DIFFUSE
    vertexColor = Color;
    lightMapColor = vec4(1.0);
#else
    vertexColor = minecraft_mix_light(Light0_Direction, Light1_Direction, fixNormal, Color);
    lightMapColor = sample_lightmap(Sampler2, UV2);
#endif
    overlayColor = texelFetch(Sampler1, UV1, 0);
#endif
    texCoord0 = UV0;
    normal = ProjMat * ModelViewMat * vec4(Normal, 0.0);
}
