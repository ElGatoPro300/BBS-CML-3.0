#version 150

#moj_import <bbs:bbs_model_fog.glsl>

in vec3 Position;
in vec2 UV0;
in vec4 Color;
in ivec2 UV2;

uniform sampler2D Sampler2;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform int FogShape;

out vec3 bbsColorViewPosition;
out float vertexDistance;
out vec2 texCoord0;
out vec4 particleColor;
out vec4 lightMapColor;

void main()
{
    bbsColorViewPosition = (ModelViewMat * vec4(Position, 1.0)).xyz;
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);

    vertexDistance = bbsModelFogDistance(bbsColorViewPosition, FogShape);
    texCoord0 = UV0;
    particleColor = Color;
    lightMapColor = texelFetch(Sampler2, UV2 / 16, 0);
}
