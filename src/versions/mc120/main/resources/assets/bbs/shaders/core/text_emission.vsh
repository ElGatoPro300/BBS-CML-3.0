#version 150

#moj_import <fog.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV2;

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

    vertexDistance = fog_distance(ModelViewMat, Position, FogShape);
    /* An emission ignores the light of the world, so the lightmap is not read */
    vertexColor = Color;
    texCoord0 = UV0;
}
