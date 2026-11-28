#version 150

#moj_import <bbs:outline_visibility.glsl>

uniform sampler2D Sampler0;
uniform int Pass;
/* How many tiles an outline can reach on each axis (1 when the target is shown as it is) */
uniform ivec2 TileReach;
in vec2 uv;
out vec4 fragColor;

/* Pass 0: a tile holds 1 plus the largest thickness of the roots in the mask under it (0 when it holds none). Pass 1: a tile
   holds the largest value of itself and its neighbors, so one fetch tells a pixel whether an outline can reach it and how
   far (the radius never exceeds the tiles of the reach). */
void main()
{
    ivec2 tile = ivec2(gl_FragCoord.xy);
    ivec2 size = textureSize(Sampler0, 0);

    if (Pass == 0)
    {
        ivec2 origin = tile * OUTLINE_TILE;
        ivec2 end = min(origin + OUTLINE_TILE, size);

        float widest = 0.0;

        for (int y = origin.y; y < end.y; y++)
        {
            for (int x = origin.x; x < end.x; x++)
            {
                vec4 style = texelFetch(Sampler0, ivec2(x, y), 0);

                if (style.x > 0.0)
                {
                    widest = max(widest, style.y + 1.0);
                }
            }
        }

        fragColor = vec4(widest);

        return;
    }

    float widest = 0.0;

    for (int y = -TileReach.y; y <= TileReach.y; y++)
    {
        for (int x = -TileReach.x; x <= TileReach.x; x++)
        {
            ivec2 neighbor = tile + ivec2(x, y);

            if (outlineInside(neighbor, size))
            {
                widest = max(widest, texelFetch(Sampler0, neighbor, 0).x);
            }
        }
    }

    fragColor = vec4(widest);
}
