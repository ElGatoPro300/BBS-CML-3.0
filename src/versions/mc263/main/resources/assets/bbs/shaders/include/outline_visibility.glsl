#ifndef BBS_OUTLINE_VISIBILITY_GLSL
#define BBS_OUTLINE_VISIBILITY_GLSL

#include <bbs:depth_convention.glsl>

/* Side in pixels of a tile of the occupancy map; the same value as OutlineTargets.TILE. */
const int OUTLINE_TILE = 16;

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

/* Whether two pixels of the marks (see outline_mask) are of the same cube; the third channel is the opacity of the lines, the fourth whether there is a mark. */
bool outlineSameCube(vec4 a, vec4 b)
{
    return all(lessThan(abs(a.xy - b.xy), vec2(0.5 / 255.0)));
}

/* The support of a pixel (the third channel of the horizontal pass): this when its style has another pixel beside it but its cube has none, 1 when both do. */
const float OUTLINE_LONE_CUBE = 0.6;

/* The tile of the dilated map under a pixel: 0 when no outline can touch it, else 1 plus the largest thickness in reach. */
float outlineTile(sampler2D tiles, ivec2 pixel)
{
    return texelFetch(tiles, pixel / OUTLINE_TILE, 0).x;
}

/* How far from a pixel a root can still show: a pixel at distance d shows when d < thickness + 0.5. The limit is the
   radius of the widest style, which the value of a tile never exceeds. */
int outlineTileRadius(float tile, int limit)
{
    return min(limit, max(int(ceil(tile - 1.49)), 0));
}

/* How far a style of this radius reaches on each axis, in pixels of the target. The radius is in pixels of the film, and the film preview of a shader pack
   draws into the target of the window and shows it at the size of the film, so the stretch is the pixels of the target per pixel of the film on each axis
   (1 on both when the target is the film). */
ivec2 outlineReach(int radius, vec2 stretch)
{
    return max(ivec2(ceil((float(radius) + 0.5) * stretch)) - ivec2(1), ivec2(0));
}

#endif
