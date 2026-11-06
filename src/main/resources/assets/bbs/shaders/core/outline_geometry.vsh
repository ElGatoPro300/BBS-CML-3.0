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
out vec3 modelPosition;

/* The shell of an outline: the geometry already carries its inflate, and the color is the one of the draw, not lit. The x of
   the UV is the side of the cube the face belongs to (the order of the sides: front, right, back, left, top, bottom). */
void main()
{
    vec3 viewPosition = (ModelViewMat * vec4(Position, 1.0)).xyz;

    gl_Position = ProjMat * vec4(viewPosition, 1.0);
    vertexDistance = bbsModelFogDistance(viewPosition, FogShape);
    vertexColor = Color;
    faceIndex = UV0.x;
    modelPosition = (GroupToModel * vec4(Position, 1.0)).xyz;
}
