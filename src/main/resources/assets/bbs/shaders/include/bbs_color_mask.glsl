#ifndef BBS_BBS_COLOR_MASK_GLSL
#define BBS_BBS_COLOR_MASK_GLSL

/* Mirror mchorse.bbs_mod.graphics.uniform.BBSUniforms.COLOR_MASK and PAINT. */
layout(std140) uniform BBSColorMask {
    mat4 bbsColorMaskFromView;
    vec4 bbsColorAdjustments;
    vec4 bbsSurfaceTint;
    /* Shape (0 box, 1 ellipsoid), inward softness, valid volume. */
    vec3 bbsColorMaskShape;
    int bbsColorMaskEnabled;
    int bbsSurfaceMode;
};

layout(std140) uniform BBSPaint {
    mat4 bbsPaintFromView;
    vec4 bbsPaintTint;
    vec3 bbsPaintShape;
};

layout(location = 0) in vec3 bbsColorViewPosition;

float bbsMaskWeight(mat4 fromView, vec3 shape)
{
    if (shape.z == 0.0) return 0.0;
    if (shape.z == 2.0) return 1.0;
    vec3 point = (fromView * vec4(bbsColorViewPosition, 1.0)).xyz;
    float radius = shape.x < 0.5 ? max(abs(point.x), max(abs(point.y), abs(point.z))) : length(point);
    return shape.y == 0.0 ? float(radius <= 1.0)
        : smoothstep(0.0, 1.0, clamp((1.0 - radius) / shape.y, 0.0, 1.0));
}

vec4 bbsApplyColorMask(vec4 source)
{
    if (bbsColorMaskEnabled == 0)
    {
        return source;
    }

    float weight = bbsMaskWeight(bbsColorMaskFromView, bbsColorMaskShape);
    if (bbsSurfaceMode != 0)
    {
        return bbsApplySurfaceColor(source, bbsSurfaceTint, bbsSurfaceMode, weight);
    }
    source = bbsApplySurfaceColor(source, bbsPaintTint, 1, bbsMaskWeight(bbsPaintFromView, bbsPaintShape));
    return vec4(mix(source.rgb, bbsAdjustColor(source.rgb, bbsColorAdjustments), weight), source.a);
}
#endif
