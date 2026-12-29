#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 v_uv;
layout(location = 0) out vec4 fragColor;

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;

layout(std140) uniform BBSPostSceneOutline
{
    /* The terms of the projection: across, up and the two that turn the depth buffer into blocks */
    vec4 u_projection;
    vec3 u_color;
    vec2 u_size;
    /* Where a change starts to be a line, and how much more it takes for the whole line */
    vec2 u_depth;
    vec2 u_normal;
    float u_strength;
    float u_radius;
    float u_useNormal;
    int u_blend;
};

#define u_sampler Sampler0
#define u_depthSampler Sampler1

/* The depth is measured in sixteenths of a block, from the closest thing to the farthest one */
#define UNIT 16.0
#define NEAR 1.0
#define FAR 5000.0

/* The place of a pixel in units, or zero for the sky */
vec3 getPlace(vec2 uv)
{
    float buffer = texture(u_depthSampler, uv).r;

    if (buffer <= 0.0)
    {
        return vec3(0.0);
    }

    float z = u_projection.w / (buffer + u_projection.z) * UNIT;

    return vec3((uv * 2.0 - 1.0) / u_projection.xy * z, z);
}

/* What is close counts more than what is far */
float getCloseness(float z)
{
    return z <= 0.0 ? 0.0 : FAR * (1.0 - NEAR / max(z, NEAR)) / (FAR - NEAR);
}

/* The side of the surface, from the neighbor of each axis that is most likely on the same one */
vec3 getNormal(vec2 uv, vec3 place)
{
    if (place.z <= 0.0)
    {
        return vec3(0.0);
    }

    vec2 pixel = 1.0 / u_size;
    vec3 right = getPlace(uv + vec2(pixel.x, 0.0)) - place;
    vec3 left = place - getPlace(uv - vec2(pixel.x, 0.0));
    vec3 up = getPlace(uv + vec2(0.0, pixel.y)) - place;
    vec3 down = place - getPlace(uv - vec2(0.0, pixel.y));
    vec3 side = cross(abs(right.z) < abs(left.z) ? right : left, abs(up.z) < abs(down.z) ? up : down);

    return side / max(length(side), 1.0e-9);
}

vec3 blend(vec3 base, float edge)
{
    if (u_blend == 1)
    {
        return base + u_color * edge;
    }

    if (u_blend == 2)
    {
        return 1.0 - (1.0 - base) * (1.0 - u_color);
    }

    if (u_blend == 3)
    {
        return base * u_color;
    }

    if (u_blend == 4)
    {
        return mix(2.0 * base * u_color, 1.0 - 2.0 * (1.0 - base) * (1.0 - u_color), step(0.5, base));
    }

    return u_color;
}

float getEdge()
{
    vec3 place = getPlace(v_uv);

    if (place.z <= 0.0)
    {
        return 0.0;
    }

    float closeness = getCloseness(place.z);
    vec3 normal = getNormal(v_uv, place);
    vec2 reach = 0.001 * u_radius * vec2(u_size.y / u_size.x, 1.0);
    float edge = 0.0;

    for (int x = -1; x <= 1; x++)
    {
        for (int y = -1; y <= 1; y++)
        {
            if (x == 0 && y == 0)
            {
                continue;
            }

            vec2 uv = v_uv + vec2(x, y) * reach;
            vec3 other = getPlace(uv);

            edge += smoothstep(u_depth.x, u_depth.x + max(u_depth.y, 1.0e-6), abs(getCloseness(other.z) - closeness));

            if (u_useNormal > 0.0)
            {
                edge += u_useNormal * smoothstep(u_normal.x, u_normal.x + max(u_normal.y, 1.0e-6), 1.0 - dot(getNormal(uv, other), normal));
            }
        }
    }

    /* Things that touch the camera have no lines */
    float fade = smoothstep(0.5, 1.0, getCloseness(NEAR + (place.z - NEAR) * 0.225));

    return clamp(edge / 8.0 * u_strength * 2.0, 0.0, 1.0) * fade;
}

void main()
{
    vec4 source = texture(u_sampler, v_uv);
    float edge = getEdge();

    fragColor = vec4(mix(source.rgb, blend(source.rgb, edge), edge), source.a);
}
