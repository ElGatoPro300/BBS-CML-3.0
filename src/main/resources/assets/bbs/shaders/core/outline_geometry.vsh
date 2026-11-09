#version 150

#moj_import <light.glsl>
#moj_import <bbs:bbs_model_fog.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

uniform sampler2D Sampler2;

uniform mat4 ModelViewMat;
uniform mat3 NormalMat;
uniform mat4 ProjMat;
uniform int FogShape;
/* The matrix that takes a position of the group to the space of the form: the rainbow is measured there */
uniform mat4 GroupToModel;
/* The row that takes a position of the group to the coordinate along the gradient (0 at the bottom of the form, 1 at its top) */
uniform vec4 GradientRow;
/* 1: the outline is lit like the model (the light of the world and the shade of the side); 0: luminous */
uniform int Lit;
uniform vec3 Light0_Direction;
uniform vec3 Light1_Direction;

out float vertexDistance;
out vec4 vertexColor;
flat out float faceIndex;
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
    float side = floor((UV0.x + 0.5) * 0.5);

    bbsColorViewPosition = viewPosition;
    gl_Position = ProjMat * vec4(viewPosition, 1.0);
    vertexDistance = bbsModelFogDistance(viewPosition, FogShape);
    vertexColor = Color;
    faceIndex = side;
    texUv = vec2(UV0.x - 2.0 * side, UV0.y);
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
