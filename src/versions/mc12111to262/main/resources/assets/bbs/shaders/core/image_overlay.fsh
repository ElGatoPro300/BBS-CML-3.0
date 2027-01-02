#version 330

#moj_import <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;
uniform int BlendMode;
uniform int Premultiplied;

in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

void main()
{
    vec4 tex = texture(Sampler0, texCoord0);
    if (Premultiplied != 0 && tex.a > 0.0)
    {
        tex.rgb /= tex.a;
    }
    vec4 tint = vertexColor * ColorModulator;
    float alpha = tex.a * tint.a;

    if (alpha <= 0.0)
    {
        discard;
    }

    vec3 baseRgb = tex.rgb * tint.rgb;

    if (BlendMode == 0)
    {
        fragColor = vec4(baseRgb, alpha);
    }
    else if (BlendMode == 1)
    {
        fragColor = vec4(mix(vec3(1.0), baseRgb, alpha), alpha);
    }
    else if (BlendMode == 7 || BlendMode == 8)
    {
        fragColor = vec4(baseRgb * sqrt(alpha), alpha);
    }
    else
    {
        fragColor = vec4(baseRgb * alpha, alpha);
    }
}
