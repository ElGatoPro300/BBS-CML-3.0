#version 150

in vec3 Position;
in vec4 Color;
in vec2 UV0;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
/* 1 while the shell of an outline (Geometry) is drawn: the x of its UV carries twice the side of the cube on top of the u of the texture
   (and 8 more when the face is exact, which the texture does not cut), as in outline_geometry.vsh */
uniform int ShellUv;

out vec2 uv;
out float alpha;
out float viewZ;
flat out float exactFace;

void main()
{
    vec4 viewPos = ModelViewMat * vec4(Position, 1.0);
    /* Match the base model shader's multiplication order, including near-plane clipping. */
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    float code = floor((UV0.x + 0.5) * 0.5);

    uv = ShellUv != 0 ? vec2(UV0.x - 2.0 * code, UV0.y) : UV0;
    exactFace = ShellUv != 0 && code >= 8.0 ? 1.0 : 0.0;
    alpha = Color.a;
    viewZ = -viewPos.z;
}
