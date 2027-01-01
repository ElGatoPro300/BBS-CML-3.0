#moj_import <minecraft:fog.glsl>

uniform mat3 ViewRotationMat;

vec3 bbsModelFogPosition(vec3 viewPosition)
{
    /* Restore world axes after applying the full model transform. */
    return ViewRotationMat * viewPosition;
}
