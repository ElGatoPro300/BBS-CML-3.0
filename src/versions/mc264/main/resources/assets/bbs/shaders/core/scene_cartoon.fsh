#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 v_uv;
layout(location = 0) out vec4 fragColor;

uniform sampler2D Sampler0;

layout(std140) uniform BBSPostCartoon
{
    /* Radius of the strokes in pixels, levels of each color, brightness and contrast */
    vec4 u_paint;
    /* Amount, how many fit in the height of the picture, and softness */
    vec3 u_dots;
    vec2 u_size;
    float u_strength;
    /* How sharp a change has to be to get a line */
    float u_edges;
};

#define u_sampler Sampler0

vec3 read(vec2 offset)
{
    return texture(u_sampler, v_uv + offset / u_size).rgb;
}

vec3 readGraded(vec2 offset)
{
    vec3 color = clamp(read(offset) * u_paint.z, 0.0, 1.0);

    return clamp((color - 0.5) * u_paint.w + 0.5, 0.0, 1.0);
}

/* The average of the corner around the pixel whose colors change the least: flat areas with sharp borders */
vec3 paint()
{
    int radius = int(clamp(u_paint.x, 0.0, 12.0));
    float count = float((radius + 1) * (radius + 1));
    float least = 1.0e6;
    vec3 result = vec3(0.0);

    for (int corner = 0; corner < 4; corner++)
    {
        vec2 side = vec2((corner & 1) == 0 ? -1.0 : 1.0, corner < 2 ? 1.0 : -1.0);
        vec3 sum = vec3(0.0);
        vec3 squares = vec3(0.0);

        for (int x = 0; x <= radius; x++)
        {
            for (int y = 0; y <= radius; y++)
            {
                vec3 color = readGraded(side * vec2(x, y));

                sum += color;
                squares += color * color;
            }
        }

        vec3 average = sum / count;
        float change = dot(abs(squares / count - average * average), vec3(1.0));

        if (change < least)
        {
            least = change;
            result = average;
        }
    }

    return result;
}

/* Dots in a grid turned 45 degrees, wider where the color is darker */
float getDot(float light)
{
    vec2 pixel = vec2(v_uv.x, 1.0 - v_uv.y) * u_size / u_size.y;
    float half_turn = 0.785;
    vec2 grid = vec2(pixel.x * cos(half_turn) - pixel.y * sin(half_turn), pixel.x * sin(half_turn) + pixel.y * cos(half_turn));
    float from = distance(fract(grid * u_dots.y), vec2(0.5));

    return 1.0 - smoothstep(light, light + max(u_dots.z, 0.0001), from);
}

float getChange()
{
    const vec3 light = vec3(0.3, 0.59, 0.11);
    vec2 change = vec2(0.0);

    for (int i = -1; i <= 1; i++)
    {
        float weight = i == 0 ? 2.0 : 1.0;

        change.x += weight * dot(read(vec2(1.0, float(i))) - read(vec2(-1.0, float(i))), light);
        change.y += weight * dot(read(vec2(float(i), 1.0)) - read(vec2(float(i), -1.0)), light);
    }

    return length(change) * u_paint.z;
}

void main()
{
    vec4 source = texture(u_sampler, v_uv);
    float levels = max(1.0, u_paint.y);
    vec3 color = floor(paint() * levels) / levels;

    color += color * getDot(dot(color, vec3(0.299, 0.587, 0.114))) * u_dots.x;
    color *= getChange() >= u_edges ? 0.8 : 1.0;

    fragColor = vec4(mix(source.rgb, clamp(color, 0.0, 1.0), clamp(u_strength, 0.0, 1.0)), source.a);
}
