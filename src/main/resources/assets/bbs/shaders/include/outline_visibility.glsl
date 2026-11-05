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
    return modelDepth <= sceneDepthAtSample + OUTLINE_DEPTH_EPSILON;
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
                depth = max(depth, texelFetch(scene, neighbor, 0).r);
            }
        }
    }

    return depth;
}

bool outlineHaloVisible(float modelDepth, float sceneDepthAtPixel)
{
    return modelDepth <= sceneDepthAtPixel + OUTLINE_DEPTH_EPSILON;
}

/* Whether an outline can touch this pixel: its tile of the dilated occupancy map is set. Pixels outside have nothing to do. */
bool outlineTileActive(sampler2D tiles, ivec2 pixel)
{
    return texelFetch(tiles, pixel / OUTLINE_TILE, 0).x > 0.5;
}
