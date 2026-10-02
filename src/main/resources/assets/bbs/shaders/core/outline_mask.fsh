#version 330

uniform sampler2D Sampler0;
uniform vec4 OutlineColor;
uniform vec4 OutlineStyle;

in vec2 uv;
in float alpha;
in float viewZ;

out vec4 fragColor[2];

void main()
{
    if (texture(Sampler0, uv).a * alpha < 0.1)
    {
        discard;
    }

    vec4 style = OutlineStyle;

    if (viewZ > 1.0)
    {
        float distScale = min(1.0, 4.0 / max(1.0, viewZ));
        style.y = max(1.0, style.y * distScale);
    }

    fragColor[0] = OutlineColor;
    fragColor[1] = style;
}
