#version 150

#moj_import <fog.glsl>

uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

/* 0: the color of the draw. 1: the color of the side of the cube the face belongs to, times the opacity of the draw. */
uniform int Mode;
uniform vec4 FaceColor0;
uniform vec4 FaceColor1;
uniform vec4 FaceColor2;
uniform vec4 FaceColor3;
uniform vec4 FaceColor4;
uniform vec4 FaceColor5;

in float vertexDistance;
in vec4 vertexColor;
flat in float faceIndex;

out vec4 fragColor;

vec4 faceColor(int side)
{
    if (side == 0) return FaceColor0;
    if (side == 1) return FaceColor1;
    if (side == 2) return FaceColor2;
    if (side == 3) return FaceColor3;
    if (side == 4) return FaceColor4;

    return FaceColor5;
}

void main()
{
    vec4 base = Mode == 1 ? faceColor(int(faceIndex + 0.5)) : vec4(1.0);
    vec4 color = base * vertexColor * ColorModulator;

    if (color.a <= 0.0)
    {
        discard;
    }

    fragColor = linear_fog(color, vertexDistance, FogStart, FogEnd, FogColor);
}
