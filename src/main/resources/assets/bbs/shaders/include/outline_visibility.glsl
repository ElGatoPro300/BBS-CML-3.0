#ifndef BBS_OUTLINE_VISIBILITY_GLSL
#define BBS_OUTLINE_VISIBILITY_GLSL

#include <bbs:depth_convention.glsl>

bool outlineInside(ivec2 pixel, ivec2 size)
{
    return all(greaterThanEqual(pixel, ivec2(0))) && all(lessThan(pixel, size));
}

/* Both mask and copied scene depth use depth24. Allow rounding, not separation in the scene. */
const float OUTLINE_DEPTH_EPSILON = 2.0 / 16777215.0;

bool outlineSourceVisible(float modelDepth, float sceneDepthAtSample)
{
    return depthCloserOrEqual(modelDepth, sceneDepthAtSample, OUTLINE_DEPTH_EPSILON);
}

/* A jittered silhouette can occupy an adjacent depth texel. Restrict this
   conservative lookup to source visibility; halo destinations stay strict. */
float outlineSceneDepth(sampler2D scene, ivec2 pixel, ivec2 size, int sampleRadius)
{
    float depth = texelFetch(scene, pixel, 0).r;

    for (int y = -sampleRadius; y <= sampleRadius; y++)
    {
        for (int x = -sampleRadius; x <= sampleRadius; x++)
        {
            ivec2 neighbor = pixel + ivec2(x, y);

            if (outlineInside(neighbor, size))
            {
                depth = depthFarther(depth, texelFetch(scene, neighbor, 0).r);
            }
        }
    }

    return depth;
}

bool outlineHaloVisible(float modelDepth, float sceneDepthAtPixel)
{
    return depthCloserOrEqual(modelDepth, sceneDepthAtPixel, OUTLINE_DEPTH_EPSILON);
}
#endif
