#moj_import <fog.glsl>

uniform mat3 IViewRotMat;

float bbsModelFogDistance(vec3 viewPosition, int shape)
{
    /* Restore world axes for cylindrical fog after applying the full model transform. */
    return fog_distance(mat4(1.0), IViewRotMat * viewPosition, shape);
}
