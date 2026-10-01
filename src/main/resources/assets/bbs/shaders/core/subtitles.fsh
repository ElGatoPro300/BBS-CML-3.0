#version 330

uniform sampler2D Sampler0;

layout(std140) uniform SubtitleParameters {
    vec2 Blur;
    vec2 TextureSize;
};

in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

void main()
{
    vec4 finalColor = vec4(0.0);
    vec4 initialColor = texture(Sampler0, texCoord0);

    if (Blur.x == 0.0 && Blur.y == 0.0)
    {
        finalColor = initialColor;
    }
    else
    {
        vec2 oneOverSize = 1.0 / TextureSize;
        float total = 0.0;
        float hstep = 0.5 * Blur.x;
        float vstep = 0.5 * Blur.y;

        for (float x = -Blur.x; x <= Blur.x; x += hstep)
        {
            for (float y = -Blur.y; y <= Blur.y; y += vstep)
            {
                vec4 color = texture(Sampler0, texCoord0 + vec2(x, y) * oneOverSize);
                float weight = 1.0;

                finalColor += color * weight;
                total += weight;
            }
        }

        finalColor /= total;
    }

    if (finalColor.a <= 0.0)
    {
        discard;
    }

    finalColor = vec4(mix(vertexColor.rgb, finalColor.rgb, initialColor.a), finalColor.a * vertexColor.a);

    fragColor = finalColor;
}
