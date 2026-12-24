#ifndef BBS_BBS_COLOR_MASK_GLSL
#define BBS_BBS_COLOR_MASK_GLSL

/* Colour modifiers: up to BBS_FX effects (kind 0 tint, 1 grade, 2 paint), each restricted by up to BBS_FX_MASKS masks. Same limits as ColorPassPlan. */
#ifndef BBS_FX_DEF
#define BBS_FX_DEF 4
#endif
#ifndef BBS_FX_MASKS_DEF
#define BBS_FX_MASKS_DEF 4
#endif
const int BBS_FX = BBS_FX_DEF;
const int BBS_FX_MASKS = BBS_FX_MASKS_DEF;

/* Mirror mchorse.bbs_mod.graphics.uniform.BBSUniforms.COLOR_MASK, PAINT, and COLOR_FX. */
layout(std140) uniform BBSColorMask {
    mat4 bbsColorMaskFromView;
    vec4 bbsColorAdjustments;
    vec4 bbsSurfaceTint;
    /* Shape (0 box, 1 ellipsoid), inward softness, valid volume. */
    vec3 bbsColorMaskShape;
    int bbsColorMaskEnabled;
    int bbsSurfaceMode;
    /* The mix of the color of a glow: 0 multiplies the colors of the form, 1 draws the color flat. */
    float bbsSurfaceFlat;
    int UseMask;
    int UseBodyMask;
    float MaskedOpacity;
};

layout(std140) uniform BBSPaint {
    mat4 bbsPaintFromView;
    vec4 bbsPaintTint;
    vec3 bbsPaintShape;
};

layout(std140) uniform BBSColorFx {
    int bbsFxCount;
    int bbsFxKind[BBS_FX];
    /* Tint: rgb and strength. Grade: brightness, contrast, hue / 360, saturation. Paint: rgb and intensity. */
    vec4 bbsFxValue[BBS_FX];
    /* Tint mode: 0 multiply, 1 add, 2 replace. */
    int bbsFxMode[BBS_FX];
    int bbsFxMasks[BBS_FX];
    mat4 bbsFxFromView[BBS_FX * BBS_FX_MASKS];
    /* Shape (0 box, 1 ellipsoid, 2 triangle, 3 texture), softness in blocks, valid volume. */
    vec3 bbsFxShape[BBS_FX * BBS_FX_MASKS];
    /* Half extents of each volume in blocks, so the softness (a width in blocks) is the same on every side. */
    vec3 bbsFxHalf[BBS_FX * BBS_FX_MASKS];
    /* Operation (0 union, 1 intersect, 2 subtract), invert, strength. */
    vec3 bbsFxOp[BBS_FX * BBS_FX_MASKS];
};

layout(location = 0) in vec3 bbsColorViewPosition;
/* The image of the Texture masks (shape 3), on a unit the program does not use. */
uniform sampler2D bbsMaskTexture;

float bbsMaskWeight(mat4 fromView, vec3 shape)
{
    if (shape.z == 0.0) return 0.0;
    if (shape.z == 2.0) return 1.0;
    vec3 point = (fromView * vec4(bbsColorViewPosition, 1.0)).xyz;
    float radius = shape.x < 0.5 ? max(abs(point.x), max(abs(point.y), abs(point.z))) : length(point);
    return shape.y == 0.0 ? float(radius <= 1.0)
        : smoothstep(0.0, 1.0, clamp((1.0 - radius) / shape.y, 0.0, 1.0));
}

float bbsFxMaskWeight(int index)
{
    vec3 shape = bbsFxShape[index];

    if (shape.z == 0.0) return 0.0;

    vec3 point = (bbsFxFromView[index] * vec4(bbsColorViewPosition, 1.0)).xyz;
    float box = max(abs(point.x), max(abs(point.y), abs(point.z)));
    float radius = shape.x < 0.5 || shape.x > 2.5 ? box
        : shape.x < 1.5 ? length(point)
        : max(max(-point.y, 2.0 * abs(point.x) + point.y), abs(point.z));
    vec3 half_ = bbsFxHalf[index];
    float inside = shape.x < 0.5 || shape.x > 2.5 ? min(half_.x * (1.0 - abs(point.x)), min(half_.y * (1.0 - abs(point.y)), half_.z * (1.0 - abs(point.z))))
        : shape.x < 1.5 ? (radius < 0.00001 ? min(half_.x, min(half_.y, half_.z)) : (1.0 - radius) * length(point * half_) / radius)
        : (1.0 - radius) * min(half_.x, min(half_.y, half_.z));
    float edge = shape.y == 0.0 ? float(radius <= 1.0)
        : smoothstep(0.0, 1.0, clamp(inside / shape.y, 0.0, 1.0));

    /* The image on the front face of the box: its top is +y, read as luminance times alpha */
    if (shape.x > 2.5)
    {
        if (edge <= 0.0) return 0.0;

        vec4 texel = textureLod(bbsMaskTexture, vec2(point.x * 0.5 + 0.5, 0.5 - point.y * 0.5), 0.0);

        return dot(texel.rgb, vec3(0.2126, 0.7152, 0.0722)) * texel.a * edge;
    }

    return edge;
}

/* The masks of one effect in stack order: the first defines the zone, every later one applies its operation. */
float bbsFxWeight(int effect)
{
    int count = min(bbsFxMasks[effect], BBS_FX_MASKS);
    float accumulated = 1.0;

    for (int i = 0; i < BBS_FX_MASKS; i++)
    {
        if (i >= count) break;

        int index = effect * BBS_FX_MASKS + i;
        vec3 params = bbsFxOp[index];
        float weight = bbsFxMaskWeight(index);

        if (params.y > 0.5) weight = 1.0 - weight;

        weight *= params.z;

        if (i == 0) accumulated = weight;
        else if (params.x < 0.5) accumulated = max(accumulated, weight);
        else if (params.x < 1.5) accumulated = min(accumulated, weight);
        else accumulated = accumulated * (1.0 - weight);
    }

    return accumulated;
}

vec4 bbsApplyEffects(vec4 source)
{
    if (bbsFxCount == 0)
    {
        return source;
    }

    vec3 rgb = source.rgb;

    for (int i = 0; i < BBS_FX; i++)
    {
        if (i >= bbsFxCount) break;

        vec4 value = bbsFxValue[i];
        vec3 result;

        if (bbsFxKind[i] == 0)
        {
            result = bbsFxMode[i] == 1 ? rgb + value.rgb * value.a
                : bbsFxMode[i] == 2 ? mix(rgb, value.rgb, value.a)
                : rgb * mix(vec3(1.0), value.rgb, value.a);
        }
        else if (bbsFxKind[i] == 1)
        {
            result = bbsAdjustColor(rgb, value);
        }
        else
        {
            float strength = clamp(value.a, -1.0, 1.0);

            /* A negative strength darkens (by the amount, and toward the color: a white paint only darkens) */
            result = strength >= 0.0 ? mix(rgb, value.rgb, strength) : rgb * (1.0 + strength) * mix(vec3(1.0), value.rgb, -strength);
        }

        rgb = mix(rgb, result, bbsFxWeight(i));
    }

    return vec4(rgb, source.a);
}

vec4 bbsApplyColorMask(vec4 source)
{
    /* A redraw of the form for a modifier (a glow or a luminous paint): its first effect is the one drawn, the masks give the weight. */
    if (bbsSurfaceMode != 0 && bbsFxCount > 0)
    {
        return bbsApplySurfaceColor(source, bbsSurfaceTint, bbsSurfaceMode, bbsFxWeight(0), bbsSurfaceFlat);
    }

    source = bbsApplyEffects(source);

    if (bbsColorMaskEnabled == 0)
    {
        return source;
    }

    float weight = bbsMaskWeight(bbsColorMaskFromView, bbsColorMaskShape);
    if (bbsSurfaceMode != 0)
    {
        return bbsApplySurfaceColor(source, bbsSurfaceTint, bbsSurfaceMode, weight, bbsSurfaceFlat);
    }
    source = bbsApplySurfaceColor(source, bbsPaintTint, 1, bbsMaskWeight(bbsPaintFromView, bbsPaintShape), 0.0);
    return vec4(mix(source.rgb, bbsAdjustColor(source.rgb, bbsColorAdjustments), weight), source.a);
}
#endif
