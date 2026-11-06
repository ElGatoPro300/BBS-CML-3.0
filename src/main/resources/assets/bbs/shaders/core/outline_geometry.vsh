#version 150

#moj_import <bbs:bbs_model_fog.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform int FogShape;
/* The matrix that takes a position of the group to the space of the form: the rainbow is measured there */
uniform mat4 GroupToModel;

out float vertexDistance;
out vec4 vertexColor;
flat out float faceIndex;
out vec2 texUv;
out vec3 modelPosition;

/* The shell of an outline: the geometry already carries its inflate, and the color is the one of the draw, not lit. The x of
   the UV carries twice the side of the cube the face belongs to (front, right, back, left, top, bottom) on top of the u of the
   texture, which is between 0 and 1. */
void main()
{
    vec3 viewPosition = (ModelViewMat * vec4(Position, 1.0)).xyz;
    float side = floor((UV0.x + 0.5) * 0.5);

    gl_Position = ProjMat * vec4(viewPosition, 1.0);
    vertexDistance = bbsModelFogDistance(viewPosition, FogShape);
    vertexColor = Color;
    faceIndex = side;
    texUv = vec2(UV0.x - 2.0 * side, UV0.y);
    modelPosition = (GroupToModel * vec4(Position, 1.0)).xyz;
}
