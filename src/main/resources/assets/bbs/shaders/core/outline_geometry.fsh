#version 150

#moj_import <fog.glsl>

uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

/* 0: the color of the draw. 1: the color of the side of the cube the face belongs to, times the opacity of the draw. 2: the
   rainbow, with the alpha of the draw. */
uniform int Mode;
uniform float Seconds;
/* x: speed, y: scale, z: 1 when the hue changes over the model (0: one color for the whole outline), w: phase, in cycles */
uniform vec4 Rainbow;
uniform vec4 FaceColor0;
uniform vec4 FaceColor1;
uniform vec4 FaceColor2;
uniform vec4 FaceColor3;
uniform vec4 FaceColor4;
uniform vec4 FaceColor5;

in float vertexDistance;
in vec4 vertexColor;
flat in float faceIndex;
in vec3 modelPosition;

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

vec3 rainbow(float hue)
{
    vec3 channels = abs(fract(hue + vec3(0.0, 2.0 / 3.0, 1.0 / 3.0)) * 6.0 - 3.0);

    return clamp(channels - 1.0, 0.0, 1.0);
}

void main()
{
    vec4 base = vec4(1.0);

    if (Mode == 1)
    {
        base = faceColor(int(faceIndex + 0.5));
    }
    else if (Mode == 2)
    {
        /* With the gradient: about one cycle per two blocks at scale 1. Always: the time moves the hue, a quarter cycle per second
           at speed 1, from the phase */
        float spread = Rainbow.z > 0.5 ? dot(modelPosition, vec3(0.5)) * Rainbow.y : 0.0;
        float hue = spread + Rainbow.w - Seconds * Rainbow.x * 0.25;

        base = vec4(rainbow(hue), 1.0);
    }


    vec4 color = base * vertexColor * ColorModulator;

    if (color.a <= 0.0)
    {
        discard;
    }

    fragColor = linear_fog(color, vertexDistance, FogStart, FogEnd, FogColor);
}
