#version 330

#moj_import <minecraft:light.glsl>
#moj_import <bbs:bbs_model_fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

uniform sampler2D Sampler2;

uniform mat3 NormalMat;
/* The matrix that takes a position of the group to the space of the form: the rainbow is measured there */
uniform mat4 GroupToModel;
/* The row that takes a position of the group to the coordinate along the gradient (0 at the bottom of the form, 1 at its top) */
uniform vec4 GradientRow;
/* 1: the outline is lit like the model (the light of the world and the shade of the side); 0: luminous */
uniform int Lit;
/* 1: the UV is the one of a mesh as it is, which may go past 1 where the texture repeats; 0: its x carries the side of a cube (see main) */
uniform int PlainUv;

out float sphericalVertexDistance;
out float cylindricalVertexDistance;
out vec4 vertexColor;
flat out float faceIndex;
/* 1 for a face that is made exactly over the edge of the texels (a flat bone): the texture neither cuts nor colors it */
flat out float exactSurface;
out vec2 texUv;
out vec3 lightColor;
out vec3 modelPosition;
out float gradientT;
/* Where the effects of the color modifiers measure their masks (see bbs_color_mask.glsl) */
out vec3 bbsColorViewPosition;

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
