#ifndef BBS_BBS_MODEL_FOG_GLSL
#define BBS_BBS_MODEL_FOG_GLSL

#include <minecraft:fog.glsl>
#include <bbs:bbs_model.glsl>

vec3 bbsModelFogPosition(vec3 viewPosition)
{
    /* Restore world axes after applying the full model transform. */
    return ViewRotationMat * viewPosition;
}
#endif
