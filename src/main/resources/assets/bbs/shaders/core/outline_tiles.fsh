#version 150

#moj_import <bbs:outline_visibility.glsl>

uniform sampler2D Sampler0;
uniform int Pass;
in vec2 uv;
out vec4 fragColor;

/* Pass 0: a tile is set when any pixel of the mask under it holds a root. Pass 1: a tile is set when it or a neighbor is,
   so one fetch tells a pixel whether an outline can reach it (the radius never exceeds one tile). */
void main()
{
    ivec2 tile = ivec2(gl_FragCoord.xy);
    ivec2 size = textureSize(Sampler0, 0);

    if (Pass == 0)
    {
        ivec2 origin = tile * OUTLINE_TILE;
        ivec2 end = min(origin + OUTLINE_TILE, size);

        for (int y = origin.y; y < end.y; y++)
        {
            for (int x = origin.x; x < end.x; x++)
            {
                if (texelFetch(Sampler0, ivec2(x, y), 0).x > 0.0)
                {
                    fragColor = vec4(1.0);

                    return;
                }
            }
        }

        fragColor = vec4(0.0);

        return;
    }

    for (int y = -1; y <= 1; y++)
    {
        for (int x = -1; x <= 1; x++)
        {
            ivec2 neighbor = tile + ivec2(x, y);

            if (outlineInside(neighbor, size) && texelFetch(Sampler0, neighbor, 0).x > 0.5)
            {
                fragColor = vec4(1.0);

                return;
            }
        }
    }

    fragColor = vec4(0.0);
}
