#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:light.glsl>
#include <bbs:bbs_model.glsl>
#include <bbs:bbs_model_fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>
#include <minecraft:sample_lightmap.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
layout(location = 3) in ivec2 UV1;
layout(location = 4) in ivec2 UV2;
layout(location = 5) in vec3 Normal;

/* The framebuffer pipeline declares only Sampler0; 26.3 rejects undeclared samplers. */
#ifndef BBS_FRAMEBUFFER
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;
#endif

layout(location = 0) out vec3 bbsColorViewPosition;
layout(location = 1) out float sphericalVertexDistance;
layout(location = 2) out float cylindricalVertexDistance;
layout(location = 3) out vec4 vertexColor;
layout(location = 4) out vec4 lightMapColor;
layout(location = 5) out vec4 overlayColor;
layout(location = 6) out vec2 texCoord0;
layout(location = 7) out vec4 normal;
layout(location = 8) out vec3 bbsFillNormal;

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
