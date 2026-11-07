#version 150

#moj_import <fog.glsl>

uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

/* 0: the color of the draw. 1: the color of the side of the cube the face belongs to, times the opacity of the draw. 2: the
   rainbow, with the alpha of the draw. 3: the gradient, with the opacity of the draw. */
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

/* The gradient: the colors, their positions (the first four in the x, y, z and w of the first, the rest in the second), and how many */
uniform vec4 GradientColor0;
uniform vec4 GradientColor1;
uniform vec4 GradientColor2;
uniform vec4 GradientColor3;
uniform vec4 GradientColor4;
uniform vec4 GradientColor5;
uniform vec4 GradientColor6;
uniform vec4 GradientColor7;
uniform vec4 GradientPos0;
uniform vec4 GradientPos1;
uniform int GradientCount;

/* 1: the output is the radiance of a halo (the color times its alpha and the fade of the fog, with that fade as the alpha), as the program
   that captures a glow writes it; 0: the color of the outline */
uniform int Capture;

uniform sampler2D Sampler0;
/* The silhouette of the body (the alpha is set where it covers the pixel), by the screen coordinate, when the outline is drawn after the
   shader pack: the body is not drawn over it then, so the fragments it would cover are discarded */
uniform sampler2D Sampler3;
uniform int UseMask;
/* How the texture and the color combine: 0 the color only, 1 multiply, 2 the texture only, 3 add, 4 screen, 5 mix */
uniform int TextureMode;
/* The share of the texture in the mix */
uniform float TextureMix;
/* 1: leave out the texels that are (almost) transparent */
uniform int TextureAlpha;

in float vertexDistance;
in vec4 vertexColor;
flat in float faceIndex;
in vec2 texUv;
in vec3 lightColor;
in vec3 modelPosition;
in float gradientT;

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

vec4 stopColor(int index)
{
    if (index == 0) return GradientColor0;
    if (index == 1) return GradientColor1;
    if (index == 2) return GradientColor2;
    if (index == 3) return GradientColor3;
    if (index == 4) return GradientColor4;
    if (index == 5) return GradientColor5;
    if (index == 6) return GradientColor6;

    return GradientColor7;
}

float stopPosition(int index)
{
    return index < 4 ? GradientPos0[index] : GradientPos1[index - 4];
}

/* Where a value lies between two others, 0 to 1; 0 when they coincide */
float span(float from, float to, float value)
{
    return to - from <= 0.000001 ? 0.0 : clamp((value - from) / (to - from), 0.0, 1.0);
}

/* The color at a coordinate with the colors blending only to their neighbours (the last into the first over the gap, if there is one) */
vec4 gradientBetween(float t)
{
    float wrapped = fract(t);
    int count = clamp(GradientCount, 2, 8);
    vec4 previousColor = stopColor(count - 1);
    float previousPosition = stopPosition(count - 1) - 1.0;

    for (int i = 0; i < 8; i++)
    {
        if (i >= count)
        {
            break;
        }

        float position = stopPosition(i);

        if (wrapped <= position)
        {
            return mix(previousColor, stopColor(i), span(previousPosition, position, wrapped));
        }

        previousColor = stopColor(i);
        previousPosition = position;
    }

    return mix(previousColor, stopColor(0), span(previousPosition, stopPosition(0) + 1.0, wrapped));
}

/* The color at a coordinate: it repeats, and between the last color and the first the two blend over the gap the loop closes, or over a tenth
   of the cycle when the gap is smaller, centered on it, so the two ends of the cycle never meet in a cut */
vec4 gradientColor(float t)
{
    int count = clamp(GradientCount, 2, 8);
    float first = stopPosition(0);
    float last = stopPosition(count - 1);
    float half = max(first + 1.0 - last, 0.1) * 0.5;
    float seam = (last + first + 1.0) * 0.5;
    float away = t - seam;

    away -= floor(away + 0.5);

    if (abs(away) < half)
    {
        return mix(gradientBetween(seam - half), gradientBetween(seam + half), (away + half) / (2.0 * half));
    }

    return gradientBetween(t);
}

vec3 rainbow(float hue)
{
    vec3 channels = abs(fract(hue + vec3(0.0, 2.0 / 3.0, 1.0 / 3.0)) * 6.0 - 3.0);

    return clamp(channels - 1.0, 0.0, 1.0);
}

void main()
{
    if (UseMask != 0 && texelFetch(Sampler3, ivec2(gl_FragCoord.xy), 0).a > 0.5)
    {
        discard;
    }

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
    else if (Mode == 3)
    {
        base = gradientColor(gradientT);
    }

    vec4 color = base * vertexColor * ColorModulator;

    if (TextureMode > 0 || TextureAlpha != 0)
    {
        vec4 texel = texture(Sampler0, texUv);

        if (TextureAlpha != 0 && texel.a < 0.1)
        {
            discard;
        }

        if (TextureMode == 1)
        {
            color.rgb *= texel.rgb;
        }
        else if (TextureMode == 2)
        {
            color.rgb = texel.rgb;
        }
        else if (TextureMode == 3)
        {
            color.rgb = min(color.rgb + texel.rgb, vec3(1.0));
        }
        else if (TextureMode == 4)
        {
            color.rgb = vec3(1.0) - (vec3(1.0) - color.rgb) * (vec3(1.0) - texel.rgb);
        }
        else if (TextureMode == 5)
        {
            color.rgb = mix(color.rgb, texel.rgb, TextureMix);
        }

        /* A textured outline follows the transparency of the texture */
        if (TextureMode > 0)
        {
            color.a *= texel.a;
        }
    }

    color.rgb *= lightColor;

    if (color.a <= 0.0)
    {
        discard;
    }

    if (Capture != 0)
    {
        float visibility = FogEnd > FogStart ? 1.0 - smoothstep(FogStart, FogEnd, vertexDistance) : float(vertexDistance <= FogEnd);

        fragColor = vec4(color.rgb * color.a * visibility, color.a * visibility);

        return;
    }

    fragColor = linear_fog(color, vertexDistance, FogStart, FogEnd, FogColor);
}
