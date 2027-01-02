#version 330

#moj_import <bbs:bbs_model_fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

uniform sampler2D Sampler2;

uniform mat4 ViewToForm;
uniform mat3 NormalMat;
uniform mat3 RootNormalInv;
uniform int ExplicitUv;

out float sphericalVertexDistance;
out float cylindricalVertexDistance;
out vec2 glintCoord;
out vec2 maskCoord;
out vec3 formPosition;
out vec3 formNormal;
out vec4 lightColor;
/* The alpha of the vertices: the opacity of the limb of a cubic model (see VertexAlpha in the fragment program) */
out float vertexAlpha;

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
