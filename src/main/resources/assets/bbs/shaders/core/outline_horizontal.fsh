#version 330

#moj_import <bbs:outline_visibility.glsl>

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;
uniform sampler2D Sampler3;
/* The marks of the cubes, only read when Cubes is 1 */
uniform sampler2D Sampler4;
uniform int Cubes;
uniform int Radius;
uniform int SceneSampleRadius;
/* The pixels of the target per pixel of the film, on each axis (see outlineReach) */
uniform vec2 Stretch;
in vec2 uv;
out vec4 fragColor;

float silhouetteSupport(ivec2 pixel, ivec2 size, float id)
{
    if (id == 0.0) return 0.0;

    float support = 0.0;
    vec4 mark = Cubes == 1 ? texelFetch(Sampler4, pixel, 0) : vec4(0.0);

    /* Do not magnify isolated raster fragments into circles. Keep diagonal thin features. */
    for (int y = -1; y <= 1; y++)
    {
        for (int x = -1; x <= 1; x++)
        {
            if (x == 0 && y == 0) continue;
            ivec2 neighbor = pixel + ivec2(x, y);

            if (outlineInside(neighbor, size) && texelFetch(Sampler0, neighbor, 0).x == id)
            {
                /* A cube seen in a lone pixel (two surfaces that meet) has no line around it */
                if (mark.a < 0.5 || outlineSameCube(texelFetch(Sampler4, neighbor, 0), mark))
                {
                    return 1.0;
                }

                support = OUTLINE_LONE_CUBE;
            }
        }
    }

    return support;
}

void main()
{
    ivec2 size = textureSize(Sampler0, 0);
    ivec2 pixel = ivec2(uv * vec2(size));

    /* Far from every root: the result is empty, and the target is not cleared between frames */
    float tile = outlineTile(Sampler3, pixel);

    if (tile < 0.5)
    {
        fragColor = vec4(0.0);

        return;
    }

    int radius = outlineTileRadius(tile, Radius);
    int reach = outlineReach(radius, Stretch).x;
    float occupied = 0.0;
    float different = 0.0;
    float selfId = texelFetch(Sampler0, pixel, 0).x;

    for (int x = -reach; x <= reach; x++)
    {
        ivec2 samplePixel = pixel + ivec2(x, 0);

        if (outlineInside(samplePixel, size)
            && texelFetch(Sampler0, samplePixel, 0).x > 0.0
            && outlineSourceVisible(texelFetch(Sampler1, samplePixel, 0).r, outlineSceneDepth(Sampler2, samplePixel, size, SceneSampleRadius)))
        {
            occupied = 1.0;
            if (texelFetch(Sampler0, samplePixel, 0).x != selfId)
            {
                different = 1.0;
                break;
            }
        }
    }

    /* Store support at this pixel, independently of the horizontally expanded occupancy. */
    float visible = selfId > 0.0 && outlineSourceVisible(texelFetch(Sampler1, pixel, 0).r,
        outlineSceneDepth(Sampler2, pixel, size, SceneSampleRadius)) ? 1.0 : 0.0;
    fragColor = vec4(occupied, different, silhouetteSupport(pixel, size, selfId), visible);
}
