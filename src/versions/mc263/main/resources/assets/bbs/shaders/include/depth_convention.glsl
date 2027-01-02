#ifndef BBS_DEPTH_CONVENTION_GLSL
#define BBS_DEPTH_CONVENTION_GLSL

/* Engine depth convention (reverse-Z since 26.2): depth clears to 0 and nearer
   surfaces store greater depth. Mirrors mchorse.bbs_mod.graphics.DepthConvention. */
const float DEPTH_FARTHEST = 0.0;

/* Sentinel that any stored depth is closer than. */
const float DEPTH_BEYOND_FARTHEST = -1.0;

bool depthCloser(float depth, float other)
{
    return depth > other;
}

bool depthCloserOrEqual(float depth, float other, float epsilon)
{
    return depth >= other - epsilon;
}

float depthFarther(float depth, float other)
{
    return min(depth, other);
}

float depthTowardCamera(float depth, float amount)
{
    return min(1.0, depth + amount);
}
#endif
