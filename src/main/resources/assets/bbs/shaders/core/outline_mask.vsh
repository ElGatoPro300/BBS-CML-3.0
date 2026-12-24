#version 150

in vec3 Position;
in vec4 Color;
in vec2 UV0;
/* The mark of the cube of a mesh that has one for every vertex, in two parts of 15 bits; the overlay, which this program has no use for, for the rest */
in ivec2 UV1;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
/* The mark of the cube that is drawn, from 1 (0: it has none), the opacity of the lines between the cubes, and whether the vertices have marks: the first is then the number they begin after */
uniform vec3 OutlineCube;

out vec2 uv;
out float alpha;
out float viewZ;
flat out float cube;

void main()
{
    vec4 viewPos = ModelViewMat * vec4(Position, 1.0);
    /* Match the base model shader's multiplication order, including near-plane clipping. */
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    uv = UV0;
    alpha = Color.a;
    viewZ = -viewPos.z;
    cube = OutlineCube.z > 0.5 ? OutlineCube.x + float(UV1.x) + float(UV1.y) * 32768.0 : OutlineCube.x;
}
