#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;
layout(std140) uniform BBSPicker {
    int Target;
};

layout(location = 0) in vec4 vertexColor;
layout(location = 1) in vec2 texCoord0;
layout(location = 2) flat in int boneIndex;

layout(location = 0) out vec4 fragColor;

void main()
{
    vec4 color = texture(Sampler0, texCoord0) * vertexColor;

    if (color.a < 0.1)
    {
        discard;
    }

    int totalIndex = Target + boneIndex;
    float r = float(totalIndex & 0xff) / 255.0;
    float g = float((totalIndex >> 8) & 0xff) / 255.0;
    float b = float((totalIndex >> 16) & 0xff) / 255.0;

    fragColor = vec4(r, g, b, 1.0);
}
