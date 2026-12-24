#version 330

#moj_import <bbs:outline_visibility.glsl>

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;
uniform sampler2D Sampler3;
uniform sampler2D Sampler4;
uniform sampler2D Sampler5;
/* The custom gradients, one row per style id: the axis (cos, sin), the cycles and the offset; the count; the colors; the positions (in the red) */
uniform sampler2D Sampler6;
/* The marks of the cubes, only read when Cubes is 1 */
uniform sampler2D Sampler7;
uniform int Cubes;
uniform int Radius;
/* The pixels of the target per pixel of the film, on each axis (see outlineReach) */
uniform vec2 Stretch;
uniform float Seconds;
in vec2 uv;
out vec4 fragColor;

vec3 rainbow(float hue)
{
    vec3 channels = abs(fract(hue + vec3(0.0, 2.0 / 3.0, 1.0 / 3.0)) * 6.0 - 3.0);
    return clamp(channels - 1.0, 0.0, 1.0);
}

/* The color of the custom gradient of a style at a pixel, as OutlineGradient#colorAt: the coordinate repeats, and past the last color it blends back into the first.
   The coordinate is the position along the axis (an angle of the screen, 0 from left to right and 90 from bottom to top), 0 to 1 across the whole screen along
   that axis, times the cycles, plus the offset. */
vec4 gradientColor(int row, vec2 coord, float aspect)
{
    vec4 axis = texelFetch(Sampler6, ivec2(0, row), 0);
    int count = clamp(int(texelFetch(Sampler6, ivec2(1, row), 0).x + 0.5), 2, 16);
    float extent = max(aspect * abs(axis.x) + abs(axis.y), 1.0e-4);
    float along = ((coord.x - 0.5) * aspect * axis.x + (coord.y - 0.5) * axis.y) / extent + 0.5;

    /* With a frame (the bottom and the top of the box of the model of the form on the screen), the coordinate runs from the bottom to the top of the form
       along the axis, and the colors repeat beyond; without one, across the whole screen */
    if (texelFetch(Sampler6, ivec2(34, row), 0).x > 0.5)
    {
        vec2 bottom = texelFetch(Sampler6, ivec2(35, row), 0).xy;
        vec2 top = texelFetch(Sampler6, ivec2(36, row), 0).xy;
        float low = ((bottom.x - 0.5) * aspect * axis.x + (bottom.y - 0.5) * axis.y) / extent + 0.5;
        float high = ((top.x - 0.5) * aspect * axis.x + (top.y - 0.5) * axis.y) / extent + 0.5;
        float span = high - low;

        along = (along - low) / (abs(span) > 1.0e-4 ? span : 1.0e-4);
    }

    float t = fract(along * axis.z + axis.w);

    vec4 firstColor = texelFetch(Sampler6, ivec2(2, row), 0);
    float firstPos = texelFetch(Sampler6, ivec2(18, row), 0).x;
    vec4 lastColor = texelFetch(Sampler6, ivec2(2 + count - 1, row), 0);
    float lastPos = texelFetch(Sampler6, ivec2(18 + count - 1, row), 0).x;

    if (t <= firstPos)
    {
        return mix(lastColor, firstColor, clamp((t - (lastPos - 1.0)) / max(firstPos - (lastPos - 1.0), 1.0e-6), 0.0, 1.0));
    }

    if (t >= lastPos)
    {
        return mix(lastColor, firstColor, clamp((t - lastPos) / max(firstPos + 1.0 - lastPos, 1.0e-6), 0.0, 1.0));
    }

    for (int i = 1; i < count; i++)
    {
        float nextPos = texelFetch(Sampler6, ivec2(18 + i, row), 0).x;

        if (t <= nextPos)
        {
            float previousPos = texelFetch(Sampler6, ivec2(18 + i - 1, row), 0).x;

            return mix(texelFetch(Sampler6, ivec2(2 + i - 1, row), 0), texelFetch(Sampler6, ivec2(2 + i, row), 0), clamp((t - previousPos) / max(nextPos - previousPos, 1.0e-6), 0.0, 1.0));
        }
    }

    return lastColor;
}

float candidateCoverage(ivec2 samplePixel, ivec2 pixel, ivec2 size, float selfId, float sceneDepth, out vec4 style, out float depth)
{
    style = vec4(0.0);
    depth = DEPTH_FARTHEST;

    if (!outlineInside(samplePixel, size)) return 0.0;

    style = texelFetch(Sampler1, samplePixel, 0);
    if (style.x == 0.0 || style.x == selfId) return 0.0;

    /* The coverage costs no fetch, so it goes first: the corners of the square outside the circle read nothing else */
    float coverage = clamp(style.y + 0.5 - length(vec2(samplePixel - pixel) / Stretch), 0.0, 1.0);
    if (coverage <= 0.0) return 0.0;

    vec4 support = texelFetch(Sampler4, samplePixel, 0);
    if (support.b < 0.5 || support.a < 0.5) return 0.0;

    depth = texelFetch(Sampler2, samplePixel, 0).r;

    if (!outlineHaloVisible(depth, sceneDepth)
        || !outlineSourceVisible(depth, texelFetch(Sampler3, samplePixel, 0).r)) return 0.0;

    return coverage;
}

/* Whether the row of this pixel holds a visible root within its horizontal reach (the first channel of the horizontal pass).
   When it does not, none of the candidates of the row can contribute, so the row is skipped without reading them. */
bool outlineRowOccupied(ivec2 samplePixel, ivec2 size)
{
    return outlineInside(samplePixel, size) && texelFetch(Sampler4, samplePixel, 0).r > 0.5;
}

/* The color a style has at this pixel: its own, the rainbow or its custom gradient. */
vec4 styleColor(vec4 style, vec4 color, ivec2 size)
{
    float aspect = float(size.x) / float(size.y);

    if (style.z < -1.5)
    {
        /* A custom gradient: its own alpha in every color, times the opacity of the draw (the alpha of the mask color) */
        vec4 gradient = gradientColor(int(style.x + 0.5) - 1, uv, aspect);

        return vec4(gradient.rgb, gradient.a * color.a);
    }

    if (style.z >= 0.0)
    {
        float hue = (uv.x * aspect + uv.y) * style.w - Seconds * style.z * 0.25;

        return vec4(rainbow(hue), color.a);
    }

    return color;
}

/* The line between two cubes of the same silhouette. It lies half on each cube, whatever their depths are, so two cubes with their faces on one plane have a
   steady line as wide as the contour is; what the scene hides has none. */
vec4 cubeLine(ivec2 pixel, ivec2 size)
{
    vec4 mark = Cubes == 1 ? texelFetch(Sampler7, pixel, 0) : vec4(0.0);

    if (mark.a < 0.5 || mark.b <= 0.0) return vec4(0.0);

    vec4 support = texelFetch(Sampler4, pixel, 0);

    if (support.b < 0.8 || support.a < 0.5) return vec4(0.0);

    vec4 style = texelFetch(Sampler1, pixel, 0);
    /* The contour is about its thickness less a half pixel wide, and so are the two halves together */
    float width = style.y * 0.5 + 0.75;
    ivec2 reach = max(ivec2(ceil(width * Stretch)) - ivec2(1), ivec2(0));
    float coverage = 0.0;

    for (int y = -reach.y; y <= reach.y; y++)
    {
        for (int x = -reach.x; x <= reach.x; x++)
        {
            ivec2 samplePixel = pixel + ivec2(x, y);

            if (!outlineInside(samplePixel, size)) continue;

            vec4 other = texelFetch(Sampler7, samplePixel, 0);

            if (other.a < 0.5 || outlineSameCube(other, mark)) continue;

            float edge = clamp(width - length(vec2(x, y) / Stretch), 0.0, 1.0);

            if (edge <= coverage || texelFetch(Sampler1, samplePixel, 0).x != style.x) continue;

            vec4 otherSupport = texelFetch(Sampler4, samplePixel, 0);

            if (otherSupport.b >= 0.8 && otherSupport.a >= 0.5) coverage = edge;
        }
    }

    if (coverage <= 0.0) return vec4(0.0);

    vec4 color = styleColor(style, texelFetch(Sampler0, pixel, 0), size);

    return vec4(color.rgb, color.a * coverage * mark.b);
}

/* The contour of the silhouettes other than the one of this pixel. */
vec4 contour(ivec2 pixel, ivec2 size, float tile)
{
    /* The reach of the widest style around this pixel, not of the widest one of the frame */
    int radius = outlineTileRadius(tile, Radius);
    ivec2 reach = outlineReach(radius, Stretch);

    float selfId = texelFetch(Sampler1, pixel, 0).x;
    bool nearSilhouette = false;

    /* Cheap separable rejection keeps the exact circular search off empty screen regions. */
    for (int y = -reach.y; y <= reach.y; y++)
    {
        ivec2 samplePixel = pixel + ivec2(0, y);

        if (!outlineInside(samplePixel, size)) continue;
        vec2 row = texelFetch(Sampler4, samplePixel, 0).rg;

        if (row.r > 0.5 && (row.g > 0.5 || texelFetch(Sampler1, samplePixel, 0).x != selfId))
        {
            nearSilhouette = true;
            break;
        }
    }

    if (!nearSilhouette) return vec4(0.0);

    float sceneDepth = texelFetch(Sampler3, pixel, 0).r;
    float bestDepth = DEPTH_BEYOND_FARTHEST;
    float coverage = 0.0;
    float coverageAny = 0.0;
    float firstRoot = 0.0;
    bool severalRoots = false;
    vec4 selectedColor = vec4(0.0);
    vec4 selectedStyle = vec4(0.0);

    for (int y = -reach.y; y <= reach.y; y++)
    {
        if (!outlineRowOccupied(pixel + ivec2(0, y), size)) continue;

        for (int x = -reach.x; x <= reach.x; x++)
        {
            ivec2 samplePixel = pixel + ivec2(x, y);
            vec4 candidate;
            float depth;
            float edge = candidateCoverage(samplePixel, pixel, size, selfId, sceneDepth, candidate, depth);
            if (edge <= 0.0) continue;

            /* The best coverage over all the roots, and whether there is more than one root to tell apart */
            coverageAny = max(coverageAny, edge);

            if (firstRoot == 0.0) firstRoot = candidate.x;
            else if (candidate.x != firstRoot) severalRoots = true;

            /* Select the frontmost root independently of its edge's antialiasing coverage. */
            if (depthCloser(depth, bestDepth) || (depth == bestDepth && candidate.x < selectedStyle.x))
            {
                bestDepth = depth;
                selectedStyle = candidate;
                selectedColor = texelFetch(Sampler0, samplePixel, 0);
            }
        }
    }

    if (selectedStyle.x == 0.0) return vec4(0.0);

    /* Union all visible contributions from that root; a sloping surface must not punch holes. With one root in reach
       every contribution is already its own, and the search is not repeated. */
    if (!severalRoots)
    {
        coverage = coverageAny;
    }
    else
    {
        for (int y = -reach.y; y <= reach.y; y++)
        {
            if (!outlineRowOccupied(pixel + ivec2(0, y), size)) continue;

            for (int x = -reach.x; x <= reach.x; x++)
            {
                vec4 candidate;
                float depth;
                float edge = candidateCoverage(pixel + ivec2(x, y), pixel, size, selfId, sceneDepth, candidate, depth);

                if (candidate.x == selectedStyle.x)
                {
                    coverage = max(coverage, edge);
                }
            }
        }
    }

    if (coverage <= 0.0) return vec4(0.0);

    selectedColor = styleColor(selectedStyle, selectedColor, size);

    return vec4(selectedColor.rgb, selectedColor.a * coverage);
}

void main()
{
    ivec2 size = textureSize(Sampler1, 0);
    ivec2 pixel = ivec2(uv * vec2(size));

    /* Far from every root, nothing to draw: skip the searches below */
    float tile = outlineTile(Sampler5, pixel);

    if (tile < 0.5) discard;

    vec4 outer = contour(pixel, size, tile);
    vec4 inner = cubeLine(pixel, size);
    float alpha = outer.a + inner.a * (1.0 - outer.a);

    if (alpha <= 0.0) discard;

    /* The contour of another silhouette goes over the lines of this one */
    fragColor = vec4((outer.rgb * outer.a + inner.rgb * inner.a * (1.0 - outer.a)) / alpha, alpha);
}
