#version 150

in vec3 Position;
in vec4 Color;
in vec2 UV0;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec2 uv;
out float alpha;
out float viewZ;

void main()
{
    vec4 viewPos = ModelViewMat * vec4(Position, 1.0);
    /* Match the base model shader's multiplication order, including near-plane clipping. */
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    uv = UV0;
    alpha = Color.a;
    viewZ = -viewPos.z;
}
