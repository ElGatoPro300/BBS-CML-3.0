#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:globals.glsl>

/* The enchantment glint, drawn only where the texture of the model is not transparent. */
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
/* The silhouette of the body, when the glint over the outline is drawn after the shader pack: the fragments it covers are discarded */
uniform sampler2D Sampler3;
uniform int UseBodyMask;
uniform float Darkness;
uniform int Mapping;
uniform int ExplicitUv;
/* 1: the plane of the Form mapping is the one of the face (the derivatives of its position), not the normal of the vertices: a flat form that faces the camera has no normal that fits */
uniform int DerivedNormal;
/* 1: the glint fades with the alpha of the vertices, which carries the opacity of each limb of a cubic model (a Color Alpha in Limb scope, a pose); the opacity of the whole form is in GlintAlpha */
uniform int VertexAlpha;

in float sphericalVertexDistance;
in float cylindricalVertexDistance;
in vec2 glintCoord;
in vec2 maskCoord;
in vec3 formPosition;
in vec3 formNormal;
in vec4 lightColor;
in float vertexAlpha;

out vec4 fragColor;

/* One block of the form is two units of the UV of the glint, so with the scale of the entity glint (0.16) one repeat of the
 * image covers about three blocks: bands that cross a whole body instead of the blotch each face of a skin gets in vanilla */
const float UV_PER_BLOCK = 2.0;

vec4 sampleGlint(vec2 plane)
{
    return texture(Sampler0, (TextureMat * vec4(plane * UV_PER_BLOCK, 0.0, 1.0)).xy);
}

void main()
{
    if (UseBodyMask != 0 && texelFetch(Sampler3, ivec2(gl_FragCoord.xy), 0).a > 0.01)
    {
        discard;
    }

    /* The UV of the model, in the size of the form: how many units of the form one unit of the UV covers is read from the
     * derivatives of both, so the pattern has the same size per block as in the form space whatever the UV of the surface
     * is (a sliver of an atlas, the whole image of a billboard, a face of a skin), and still restarts on each face. It is read before
     * any discard: the derivatives of a pixel next to a discarded one are not defined, which drew an outline on the edge of the texels */
    vec3 dPosX = dFdx(formPosition);
    vec3 dPosY = dFdy(formPosition);
    vec2 dUvX = dFdx(maskCoord);
    vec2 dUvY = dFdy(maskCoord);
    float uvArea = abs(dUvX.x * dUvY.y - dUvX.y * dUvY.x);
    float unitsPerUv = uvArea > 1.0e-12 ? sqrt(length(cross(dPosX, dPosY)) / uvArea) : 1.0;

    /* The derivatives are differences of values with a large offset (the UV of an atlas is far from zero and changes very little per
     * pixel), so the ratio has a noise of about one percent that changes from pixel to pixel; multiplied by the coordinate it shows as
     * a shimmer over the whole face. A face has one ratio, so it is put on a grid of a ninth of an octave (9 percent steps), far from the noise */
    unitsPerUv = exp2(round(log2(unitsPerUv) * 8.0) / 8.0);

    if (texture(Sampler1, maskCoord).a < 0.1)
    {
        discard;
    }

    vec4 color;

    if (Mapping == 1)
    {
        /* Three projections blended by the normal, so no face of the form is stretched */
        vec3 faceNormal = DerivedNormal == 1 ? cross(dPosX, dPosY) : formNormal;
        vec3 weights = pow(abs(normalize(faceNormal)), vec3(4.0));

        weights /= weights.x + weights.y + weights.z;
        color = sampleGlint(formPosition.yz) * weights.x + sampleGlint(formPosition.xz) * weights.y + sampleGlint(formPosition.xy) * weights.z;
    }
    else if (ExplicitUv == 1)
    {
        /* The form wrote the coordinate in units of the pattern: no estimate, so nothing flickers from pixel to pixel */
        color = texture(Sampler0, glintCoord);
    }
    else
    {
        color = sampleGlint(maskCoord * unitsPerUv);
    }

    color *= ColorModulator;

    if (color.a < 0.1)
    {
        discard;
    }

    float fade = (1.0 - total_fog_value(sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd)) * GlintAlpha * (VertexAlpha != 0 ? clamp(vertexAlpha, 0.0, 1.0) : 1.0);

    vec3 light = mix(lightColor.rgb, vec3(1.0), Darkness);

    fragColor = vec4(color.rgb * fade * light, color.a);
}
