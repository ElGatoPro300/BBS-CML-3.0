#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

/* An image or a color with no light, as the game draws them, with the vertices of an entity: those have room for the holes of a dissolve */
layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;

layout(location = 0) out vec4 shade;
layout(location = 1) out vec2 place;

void main()
{
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    shade = Color;
    place = UV0;
}
