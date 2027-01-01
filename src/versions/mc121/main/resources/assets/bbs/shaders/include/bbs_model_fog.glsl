#moj_import <fog.glsl>

uniform mat3 ViewRotationMat;

float bbsModelFogDistance(vec3 viewPosition, int shape)
{
    /* Restore world axes for cylindrical fog after applying the full model transform. */
    return fog_distance(ViewRotationMat * viewPosition, shape);
}
