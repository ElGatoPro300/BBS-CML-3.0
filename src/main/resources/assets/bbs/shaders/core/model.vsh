#version 150

#moj_import <light.glsl>
#moj_import <bbs:bbs_model_fog.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

uniform sampler2D Sampler1;
uniform sampler2D Sampler2;

uniform mat4 ModelViewMat;
uniform mat3 NormalMat;
uniform mat4 ProjMat;
uniform int FogShape;

uniform vec3 Light0_Direction;
uniform vec3 Light1_Direction;
/* 1 while a framebuffer form is filled: flat albedo, no diffuse and no lightmap */
uniform float Unlit;
/* 1 for geometry whose vertex colors already carry the diffuse shade of the block (a structure): the lightmap stays, the diffuse is not applied a second time */
uniform float NoDiffuse;
/* 1 for a structure whose holes are on a picture (see HoleMask): the overlay is where the vertex is on it, in sixteenths of a texel */
uniform int HoleMask;

out vec3 bbsColorViewPosition;
/* The normal of the vertex in the space the model is drawn in; in the fill of a framebuffer form that is the view space of its buffer (see FramebufferEmission) */
out vec3 bbsFillNormal;
out float vertexDistance;
out vec4 vertexColor;
out vec4 lightMapColor;
out vec4 overlayColor;
out vec2 texCoord0;
out vec4 normal;
out vec2 bbsHoleSpot;

void main()
{
    bbsColorViewPosition = (ModelViewMat * vec4(Position, 1.0)).xyz;
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);

    vertexDistance = bbsModelFogDistance(bbsColorViewPosition, FogShape);
    vec3 fixNormal = normalize(NormalMat * Normal);

    bbsFillNormal = fixNormal;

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
        lightMapColor = texelFetch(Sampler2, UV2 / 16, 0);
    }

    /* With no overlay of its own it has the one that changes nothing */
    overlayColor = texelFetch(Sampler1, HoleMask != 0 ? ivec2(0, 10) : UV1, 0);
    bbsHoleSpot = vec2(UV1) / 16.0;
    texCoord0 = UV0;
    normal = ProjMat * ModelViewMat * vec4(Normal, 0.0);
}
