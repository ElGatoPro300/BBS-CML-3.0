#version 150
#moj_import <bbs:bbs_model_fog.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform int FogShape;
out vec3 bbsColorViewPosition;
out float vertexDistance;
out vec4 vertexColor;
out vec2 texCoord0;

void main()
{
    bbsColorViewPosition = (ModelViewMat * vec4(Position, 1.0)).xyz;
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vertexDistance = bbsModelFogDistance(bbsColorViewPosition, FogShape);
    vertexColor = Color;
    texCoord0 = UV0;
}
