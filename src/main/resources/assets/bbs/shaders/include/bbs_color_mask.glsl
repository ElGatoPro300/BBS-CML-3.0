uniform int bbsColorMaskEnabled;
uniform mat4 bbsColorMaskFromView;
uniform vec4 bbsColorAdjustments;
/* Shape (0 box, 1 ellipsoid), inward softness, valid volume. */
uniform vec3 bbsColorMaskShape;
in vec3 bbsColorViewPosition;

vec4 bbsApplyColorMask(vec4 source)
{
    if (bbsColorMaskEnabled == 0 || bbsColorMaskShape.z == 0.0)
    {
        return source;
    }

    vec3 point = (bbsColorMaskFromView * vec4(bbsColorViewPosition, 1.0)).xyz;
    float radius = bbsColorMaskShape.x < 0.5 ? max(abs(point.x), max(abs(point.y), abs(point.z))) : length(point);
    float weight = bbsColorMaskShape.y == 0.0 ? float(radius <= 1.0)
        : smoothstep(0.0, 1.0, clamp((1.0 - radius) / bbsColorMaskShape.y, 0.0, 1.0));

    return vec4(mix(source.rgb, bbsAdjustColor(source.rgb, bbsColorAdjustments), weight), source.a);
}
