#version 330
#extension GL_ARB_separate_shader_objects : require

#include <bbs:bbs_model.glsl>
#include <bbs:bbs_enchant_glint.glsl>
#include <bbs:bbs_model_fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
layout(location = 3) in ivec2 UV1;
layout(location = 4) in ivec2 UV2;
layout(location = 5) in vec3 Normal;

uniform sampler2D Sampler2;

layout(location = 0) out float sphericalVertexDistance;
layout(location = 1) out float cylindricalVertexDistance;
layout(location = 2) out vec2 glintCoord;
layout(location = 3) out vec2 maskCoord;
layout(location = 4) out vec3 formPosition;
layout(location = 5) out vec3 formNormal;
layout(location = 6) out vec4 lightColor;
/* The alpha of the vertices: the opacity of the limb of a cubic model (see VertexAlpha in the fragment program) */
layout(location = 7) out float vertexAlpha;

/* The enchantment glint of a model. The texture of the glint is read in one of two spaces: the UV of the model (as vanilla
 * does) or the space of the whole form (the posed model, with the origin at its feet), so the pattern flows across the limbs
 * instead of restarting on each face. */
void main()
{
    vec3 viewPosition = (ModelViewMat * vec4(Position, 1.0)).xyz;

    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);

    sphericalVertexDistance = fog_spherical_distance(bbsModelFogPosition(viewPosition));
    cylindricalVertexDistance = fog_cylindrical_distance(bbsModelFogPosition(viewPosition));
    glintCoord = (TextureMat * vec4(UV0, 0.0, 1.0)).xy;
    /* An explicit UV (a particle sprite) puts the pattern coordinate in UV0, and the place on the texture that limits the glint in the
     * overlay (fixed point), so the pattern needs no estimate from the derivatives */
    maskCoord = ExplicitUv == 1 ? vec2(UV1) / 32767.0 : UV0;
    formPosition = (ViewToForm * vec4(viewPosition, 1.0)).xyz;
    /* NormalMat takes the normal to the space of the stack of the form, which has no view rotation: undo the stack of the form, not the view */
    formNormal = RootNormalInv * (NormalMat * Normal);
    lightColor = texelFetch(Sampler2, UV2 / 16, 0);
    vertexAlpha = Color.a;
}
