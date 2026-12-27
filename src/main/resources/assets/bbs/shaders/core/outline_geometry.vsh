#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:light.glsl>
#include <bbs:bbs_model.glsl>
#include <bbs:bbs_outline_geometry.glsl>
#include <bbs:bbs_model_fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
layout(location = 3) in ivec2 UV1;
layout(location = 4) in ivec2 UV2;
layout(location = 5) in vec3 Normal;

uniform sampler2D Sampler2;

/* Where the effects of the color modifiers measure their masks (see bbs_color_mask.glsl) */
layout(location = 0) out vec3 bbsColorViewPosition;
layout(location = 1) out float sphericalVertexDistance;
layout(location = 2) out float cylindricalVertexDistance;
layout(location = 3) out vec4 vertexColor;
layout(location = 4) flat out float faceIndex;
/* 1 for a face that is made exactly over the edge of the texels (a flat bone): the texture neither cuts nor colors it */
layout(location = 5) flat out float exactSurface;
layout(location = 6) out vec2 texUv;
layout(location = 7) out vec3 lightColor;
layout(location = 8) out vec3 modelPosition;
layout(location = 9) out float gradientT;

/* The shell of an outline: the geometry already carries its inflate, and the color is the one of the draw, not lit. The x of
   the UV carries twice the side of the cube the face belongs to (front, right, back, left, top, bottom) on top of the u of the
   texture, which is between 0 and 1. */
void main()
{
    vec3 viewPosition = (ModelViewMat * vec4(Position, 1.0)).xyz;
    float code = PlainUv != 0 ? 0.0 : floor((UV0.x + 0.5) * 0.5);
    /* The side of the cube is the code up to 7, and 8 more when the face is exact */
    float exactFace = code >= 8.0 ? 1.0 : 0.0;
    float side = code - 8.0 * exactFace;

    bbsColorViewPosition = viewPosition;
    gl_Position = ProjMat * vec4(viewPosition, 1.0);
    sphericalVertexDistance = fog_spherical_distance(bbsModelFogPosition(viewPosition));
    cylindricalVertexDistance = fog_cylindrical_distance(bbsModelFogPosition(viewPosition));
    vertexColor = Color;
    faceIndex = side;
    exactSurface = exactFace;
    texUv = vec2(UV0.x - 2.0 * code, UV0.y);
    modelPosition = (GroupToModel * vec4(Position, 1.0)).xyz;
    gradientT = dot(GradientRow, vec4(Position, 1.0));

    /* The normal of the shell points into the box: it is the one of the face of the body that the shell covers */
    lightColor = vec3(1.0);

    if (Lit != 0)
    {
        vec4 shade = minecraft_mix_light(Light0_Direction, Light1_Direction, normalize(NormalMat * Normal), vec4(1.0));

        lightColor = shade.rgb * texelFetch(Sampler2, UV2 / 16, 0).rgb;
    }
}
