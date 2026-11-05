#version 150

#moj_import <bbs:outline_visibility.glsl>

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;
uniform sampler2D Sampler3;
uniform sampler2D Sampler4;
uniform sampler2D Sampler5;
uniform int Radius;
uniform float Seconds;
in vec2 uv;
out vec4 fragColor;

vec3 rainbow(float hue)
{
    vec3 channels = abs(fract(hue + vec3(0.0, 2.0 / 3.0, 1.0 / 3.0)) * 6.0 - 3.0);
    return clamp(channels - 1.0, 0.0, 1.0);
}

float candidateCoverage(ivec2 samplePixel, ivec2 pixel, ivec2 size, float selfId, float sceneDepth, out vec4 style, out float depth)
{
    style = vec4(0.0);
    depth = 1.0;

    if (!outlineInside(samplePixel, size)) return 0.0;

    style = texelFetch(Sampler1, samplePixel, 0);
    if (style.x == 0.0 || style.x == selfId) return 0.0;

    /* The coverage costs no fetch, so it goes first: the corners of the square outside the circle read nothing else */
    float coverage = clamp(style.y + 0.5 - length(vec2(samplePixel - pixel)), 0.0, 1.0);
    if (coverage <= 0.0) return 0.0;

    vec4 support = texelFetch(Sampler4, samplePixel, 0);
    if (support.b < 0.5 || support.a < 0.5) return 0.0;

    depth = texelFetch(Sampler2, samplePixel, 0).r;

    /* Reject hidden source pixels as well as expansion onto a foreground surface. */
    if (!outlineHaloVisible(depth, sceneDepth)) return 0.0;

    return coverage;
}

/* Whether the row of this pixel holds a visible root within its horizontal reach (the first channel of the horizontal pass).
   When it does not, none of the candidates of the row can contribute, so the row is skipped without reading them. */
bool outlineRowOccupied(ivec2 samplePixel, ivec2 size)
{
    return outlineInside(samplePixel, size) && texelFetch(Sampler4, samplePixel, 0).r > 0.5;
}

void main()
{
    ivec2 size = textureSize(Sampler1, 0);
    ivec2 pixel = ivec2(uv * vec2(size));

    /* Far from every root, nothing to draw: skip the searches below */
    float tile = outlineTile(Sampler5, pixel);

    if (tile < 0.5) discard;

    /* The reach of the widest style around this pixel, not of the widest one of the frame */
    int radius = outlineTileRadius(tile, Radius);

    float selfId = texelFetch(Sampler1, pixel, 0).x;
    bool nearSilhouette = false;

    /* Cheap separable rejection keeps the exact circular search off empty screen regions. */
    for (int y = -radius; y <= radius; y++)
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

    if (!nearSilhouette) discard;

    float sceneDepth = texelFetch(Sampler3, pixel, 0).r;
    float bestDepth = 2.0;
    float coverage = 0.0;
    float coverageAny = 0.0;
    float firstRoot = 0.0;
    bool severalRoots = false;
    vec4 selectedColor = vec4(0.0);
    vec4 selectedStyle = vec4(0.0);

    for (int y = -radius; y <= radius; y++)
    {
        if (!outlineRowOccupied(pixel + ivec2(0, y), size)) continue;

        for (int x = -radius; x <= radius; x++)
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
            if (depth < bestDepth || (depth == bestDepth && candidate.x < selectedStyle.x))
            {
                bestDepth = depth;
                selectedStyle = candidate;
                selectedColor = texelFetch(Sampler0, samplePixel, 0);
            }
        }
    }

    if (selectedStyle.x == 0.0) discard;

    /* Union all visible contributions from that root; a sloping surface must not punch holes. With one root in reach
       every contribution is already its own, and the search is not repeated. */
    if (!severalRoots)
    {
        coverage = coverageAny;
    }
    else
    {
        for (int y = -radius; y <= radius; y++)
        {
            if (!outlineRowOccupied(pixel + ivec2(0, y), size)) continue;

            for (int x = -radius; x <= radius; x++)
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

    if (coverage <= 0.0) discard;

    if (selectedStyle.z >= 0.0)
    {
        float aspect = float(size.x) / float(size.y);
        float hue = (uv.x * aspect + uv.y) * selectedStyle.w - Seconds * selectedStyle.z * 0.25;
        selectedColor.rgb = rainbow(hue);
    }

    fragColor = vec4(selectedColor.rgb, selectedColor.a * coverage);
}
