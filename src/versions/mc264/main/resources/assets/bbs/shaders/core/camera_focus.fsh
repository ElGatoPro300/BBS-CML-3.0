#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 v_uv;
layout(location = 0) out vec4 fragColor;

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;

layout(std140) uniform BBSPostCameraFocus
{
    vec2 u_texelSize;
    /* The two terms that turn the depth buffer into blocks along the look of the camera (DepthConvention.distanceTerms) */
    vec2 u_projection;
    float u_strength;
    /* Distance of what is in focus, in blocks */
    float u_distance;
    /* Blocks around it that are as sharp */
    float u_sharp;
    float u_autofocus;
    /* Focal length of the lens, in blocks */
    float u_focalLength;
    /* Radius of the blur, as a part of the height of the picture, before the distances are considered */
    float u_aperture;
};

#define u_sampler Sampler0
#define u_depthSampler Sampler1

const float GOLDEN_ANGLE = 2.39996323;
const float TWO_PI = 6.28318531;
const float MAX_RADIUS = 0.04;
const int SEARCH_SAMPLES = 24;
const int SAMPLES = 72;

float interleavedGradientNoise(vec2 coord)
{
    return fract(52.9829189 * fract(dot(coord, vec2(0.06711056, 0.00583715))));
}

vec3 toLinear(vec3 color)
{
    return mix(pow((color + 0.055) / 1.055, vec3(2.4)), color / 12.92, lessThanEqual(color, vec3(0.04045)));
}

vec3 toSRGB(vec3 color)
{
    return mix(1.055 * pow(color, vec3(1.0 / 2.4)) - 0.055, color * 12.92, lessThanEqual(color, vec3(0.0031308)));
}

float readDistance(vec2 uv)
{
    /* The depth is reversed since 26.2: what is far is close to 0 */
    return u_projection.y / max(texture(u_depthSampler, uv).r + u_projection.x, 1.0e-6);
}

/* Radius of the circle that a point at the distance becomes, as a part of the height of the picture */
float getRadius(float distance, float focus)
{
    float radius = max(abs(distance - focus) - u_sharp, 0.0) / max(distance, 1.0e-3) * u_aperture / max(focus - u_focalLength, u_focalLength);

    return min(radius, MAX_RADIUS) * u_strength;
}

vec2 getTap(int index, int count, float radius, float rotation, out float distance)
{
    float angle = float(index) * GOLDEN_ANGLE + rotation;

    distance = sqrt((float(index) - 0.5) / float(count)) * radius;

    /* The radius is a part of the height, so the circle stays round in any picture */
    vec2 offset = vec2(cos(angle) * u_texelSize.x / u_texelSize.y, sin(angle)) * distance;

    /* What is out of the picture is taken as its reflection */
    return vec2(1.0) - abs(vec2(1.0) - abs(v_uv + offset));
}

void main()
{
    vec4 base = texture(u_sampler, v_uv);
    float focus = max(u_distance, 0.01);

    if (u_autofocus > 0.0)
    {
        vec2 around = u_texelSize * 4.0;
        float center = (readDistance(vec2(0.5)) * 2.0
            + readDistance(vec2(0.5) + vec2(around.x, 0.0)) + readDistance(vec2(0.5) - vec2(around.x, 0.0))
            + readDistance(vec2(0.5) + vec2(0.0, around.y)) + readDistance(vec2(0.5) - vec2(0.0, around.y))) / 6.0;

        focus = mix(focus, max(center, 0.01), min(u_autofocus, 1.0));
    }

    float distance = readDistance(v_uv);
    float own = getRadius(distance, focus);
    float rotation = interleavedGradientNoise(gl_FragCoord.xy) * TWO_PI;
    float reach = own;
    float tapRadius;

    /* What is closer and out of focus spreads over what is behind it */
    for (int i = 1; i <= SEARCH_SAMPLES; i++)
    {
        vec2 uv = getTap(i, SEARCH_SAMPLES, MAX_RADIUS * u_strength, rotation, tapRadius);
        float tapDistance = readDistance(uv);

        if (tapDistance < distance)
        {
            float radius = getRadius(tapDistance, focus);

            reach = radius >= tapRadius ? max(reach, radius) : reach;
        }
    }

    if (reach < u_texelSize.y * 0.5)
    {
        fragColor = base;

        return;
    }

    vec3 color = toLinear(clamp(base.rgb, 0.0, 1.0));
    float total = 1.0;

    for (int i = 1; i <= SAMPLES; i++)
    {
        vec2 uv = getTap(i, SAMPLES, reach, rotation, tapRadius);
        float tapDistance = readDistance(uv);
        float radius = getRadius(tapDistance, focus);

        /* What is behind cannot spread over something that is in focus */
        if (tapDistance > distance)
        {
            radius = min(radius, own * 2.0);
        }

        float covers = smoothstep(tapRadius - u_texelSize.y, tapRadius + u_texelSize.y, radius);

        color += mix(color / total, toLinear(clamp(texture(u_sampler, uv).rgb, 0.0, 1.0)), covers);
        total += 1.0;
    }

    fragColor = vec4(toSRGB(color / total), base.a);
}
