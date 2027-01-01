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

/* 1 while a framebuffer form is filled: flat albedo, no diffuse and no lightmap */
uniform float Unlit;
/* 1 for geometry whose vertex colors already carry the diffuse shade of the block (a structure): the lightmap stays, the diffuse is not applied a second time */
uniform float NoDiffuse;

out vec3 bbsColorViewPosition;
out vec3 bbsFillNormal;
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
    bbsFillNormal = fixNormal;

#ifdef BBS_FRAMEBUFFER
    vertexColor = Color;
    lightMapColor = vec4(1.0);
    overlayColor = vec4(0.0, 0.0, 0.0, 1.0);
#else
#ifdef BBS_NO_DIFFUSE
    vertexColor = Color;
    lightMapColor = vec4(1.0);
#else
    if (Unlit > 0.5)
    {
        vertexColor = Color;
        lightMapColor = vec4(1.0);
    }
    else if (NoDiffuse > 0.5)
    {
        vertexColor = Color;
        /* The lightmap as the terrain layers sample it (filtered, kept half a texel from the edge), not the texel the entity layers fetch: the two differ a little at every light level */
        lightMapColor = texture(Sampler2, clamp(vec2(UV2) / 256.0, vec2(0.5 / 16.0), vec2(15.5 / 16.0)));
    }
    else
    {
        vertexColor = minecraft_mix_light(Light0_Direction, Light1_Direction, fixNormal, Color);
        lightMapColor = sample_lightmap(Sampler2, UV2);
    }
#endif
    overlayColor = texelFetch(Sampler1, UV1, 0);
#endif
    texCoord0 = UV0;
    normal = ProjMat * ModelViewMat * vec4(Normal, 0.0);
}
