#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

/* An image or a color with no light, as the game draws them, with the vertices of an entity: those have room for the holes of a dissolve */
in vec3 Position;
in vec4 Color;
in vec2 UV0;

out vec4 shade;
out vec2 place;

void main()
{
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    shade = Color;
    place = UV0;
}
