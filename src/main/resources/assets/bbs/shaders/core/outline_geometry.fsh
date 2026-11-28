#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <bbs:bbs_color_adjustments.glsl>
#include <bbs:bbs_surface_color.glsl>
#include <bbs:bbs_color_mask.glsl>
#include <bbs:bbs_outline_geometry.glsl>

uniform sampler2D Sampler0;
/* The silhouette of the body (the alpha is set where it covers the pixel), by the screen coordinate, when the outline is drawn after the
   shader pack: the body is not drawn over it then, so the fragments it would cover are discarded */
uniform sampler2D Sampler3;

layout(location = 1) in float sphericalVertexDistance;
layout(location = 2) in float cylindricalVertexDistance;
layout(location = 3) in vec4 vertexColor;
layout(location = 4) flat in float faceIndex;
layout(location = 5) flat in float exactSurface;
layout(location = 6) in vec2 texUv;
layout(location = 7) in vec3 lightColor;
layout(location = 8) in vec3 modelPosition;
layout(location = 9) in float gradientT;

layout(location = 0) out vec4 fragColor;
/* The second attachment of a framebuffer form (see FramebufferEmission): the color of the outline times its alpha and the strength EmissionOut, as the emission of a luminous layer whose color varies over the model (a gradient, the
   rainbow over the model), so it blooms in its own colors; zero for a draw that does not ask for it */
layout(location = 1) out vec4 emissionColor;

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

/* The color at a coordinate: it repeats, and between the last color and the first (the gap the loop closes) the two blend */
vec4 gradientColor(float t)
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

vec3 rainbow(float hue)
{
    vec3 channels = abs(fract(hue + vec3(0.0, 2.0 / 3.0, 1.0 / 3.0)) * 6.0 - 3.0);

    return clamp(channels - 1.0, 0.0, 1.0);
}

void main()
{
    emissionColor = vec4(0.0);

    if (UseMask != 0 && texelFetch(Sampler3, ivec2(gl_FragCoord.xy), 0).a > 0.01)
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

    if ((TextureMode > 0 || TextureAlpha != 0) && exactSurface < 0.5)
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

    /* The effects of the color modifiers (tint, paint, grade, with their masks) run before the lighting, as in the program of the model; none unless a draw sets them */
    color = bbsApplyColorMask(color);
    color.rgb *= lightColor;

    if (color.a <= 0.0)
    {
        discard;
    }

    if (Capture != 0)
    {
        float visibility = 1.0 - total_fog_value(sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd);

        fragColor = vec4(color.rgb * color.a * visibility, color.a * visibility);

        return;
    }

    fragColor = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);


    if (EmissionOut > 0.0)
    {
        emissionColor = vec4(fragColor.rgb * fragColor.a * EmissionOut, fragColor.a);
    }
}
