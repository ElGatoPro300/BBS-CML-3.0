#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <bbs:bbs_color_adjustments.glsl>
#moj_import <bbs:bbs_surface_color.glsl>
#moj_import <bbs:bbs_color_mask.glsl>

uniform sampler2D Sampler0;
/* The silhouette of the body (the alpha is set where it covers the pixel), by the screen coordinate, when the outline of a translucent form is drawn through the color effects: the
   fragments it covers are discarded, as the own program of the outline does */
uniform sampler2D Sampler3;
uniform int UseBodyMask;

in float sphericalVertexDistance;
in float cylindricalVertexDistance;
in vec4 vertexColor;
in vec4 lightMapColor;
in vec4 overlayColor;
in vec2 texCoord0;
in vec4 normal;
in vec3 bbsFillNormal;

layout(location = 0) out vec4 fragColor;
/* The second attachment of a framebuffer form (see FramebufferEmission): the color of the albedo times its emission, and the emission as alpha (premultiplied, so a luminous paint or a glow drawn over it
   composes with the over operator). Where no second attachment is drawn to it is not written */
layout(location = 1) out vec4 emissionColor;
/* The third attachment (see FramebufferEmission): the roughness, the reflectance and the emission of the specular texture, for the pack to read as it does for any texture with an _s. The porosity stays 0 */
layout(location = 2) out vec4 specularColor;
/* The fourth attachment (see FramebufferEmission): the normal in the tangent space of the quad that shows the buffer (the view space of the buffer: x to the right, y up, z to the viewer), in the
   LabPBR format, with the ambient occlusion and the height of the normal map. Where the texture has no normal map it holds the default one (no change) */
layout(location = 3) out vec4 normalColor;
uniform float EmissionStrength;
/* The format the shader pack reads the specular texture in (see PackPbrFormat): 0 is LabPBR (the emission is the alpha, 255 meaning none), 1 is SEUS (the emission is the blue, 0 meaning none) */
uniform int SpecularSeus;
/* The emission of an outline layer whose color varies over the model (a gradient, the rainbow over the model), drawn by this program when the form has a color effect: its final color, before the light,
   times its alpha and this strength, so it blooms in its own colors inside a framebuffer form; 0 for any other draw */
uniform float OutlineEmission;
/* The normal texture (_n) of the albedo, and whether there is one; the signs are a test aid for the orientation of the quad (see FramebufferEmission) */
uniform sampler2D Sampler5;
uniform int HasNormal;
uniform vec2 NormalFlip;
/* The intensities of the materials of the form (the normal and the specular), set around each group of the model (see MaterialUniformScope): they scale what the second to fourth attachments hold */
uniform bool bbsMaterialActive;
uniform vec2 bbsMaterialIntensity;
/* The specular texture (_s) of the albedo, whose alpha is the emission in the LabPBR format (see FramebufferEmission) */
uniform sampler2D Sampler4;

void main()
{
    if (UseBodyMask != 0 && texelFetch(Sampler3, ivec2(gl_FragCoord.xy), 0).a > 0.01)
    {
        discard;
    }

    vec4 color = bbsApplyColorMask(texture(Sampler0, texCoord0));

    if (color.a < 0.1)
    {
        discard;
    }

    /* LabPBR: 0 to 254 is the emission, 255 means none. SEUS: the blue is the emission, 0 to 255 */
    vec4 specular = texture(Sampler4, texCoord0);
    float emission = SpecularSeus != 0 ? specular.b : (specular.a < 1.0 ? specular.a : 0.0);

    if (bbsMaterialActive)
    {
        specular.rg = clamp(specular.rg * bbsMaterialIntensity.y, 0.0, 1.0);
    }

    /* The emission of the _s goes to the specular attachment in the channel the pack reads it from (the blue in SEUS, the alpha in LabPBR), so the pack computes the emission of the quad with its own
       formula and its own intensity, as it does for any texture with an _s. 0 is no emission in both formats. In SEUS the alpha is 1: the pack 5.8.1 returns early when it is 0 (see shader-pack-patches.md) */
    specularColor = vec4(specular.rg, SpecularSeus != 0 ? emission : 0.0, SpecularSeus != 0 ? 1.0 : emission);

    normalColor = vec4(0.5, 0.5, 1.0, 1.0);

    if (HasNormal != 0)
    {
        /* The frame of the surface from the derivatives of the position and of the UV (the texture of Minecraft has v going down, so the bitangent of the OpenGL convention of the map, green up, is the opposite) */
        vec3 n = normalize(bbsFillNormal);
        vec3 dp1 = dFdx(bbsColorViewPosition);
        vec3 dp2 = dFdy(bbsColorViewPosition);
        vec2 duv1 = dFdx(texCoord0);
        vec2 duv2 = dFdy(texCoord0);
        vec3 dp2perp = cross(dp2, n);
        vec3 dp1perp = cross(n, dp1);
        vec3 t = dp2perp * duv1.x + dp1perp * duv2.x;
        vec3 b = -(dp2perp * duv1.y + dp1perp * duv2.y);
        float invmax = inversesqrt(max(max(dot(t, t), dot(b, b)), 1.0e-12));
        vec4 map = texture(Sampler5, texCoord0);

        if (bbsMaterialActive)
        {
            map.xy = mix(vec2(0.5), map.xy, bbsMaterialIntensity.x);
        }

        vec2 xy = map.xy * 2.0 - 1.0;
        float z = sqrt(max(0.0, 1.0 - dot(xy, xy)));
        vec3 mapped = normalize(t * invmax * xy.x + b * invmax * xy.y + n * z);

        normalColor = vec4(mapped.xy * NormalFlip * 0.5 + 0.5, map.b, map.a);
    }

    /* The emission of the _s is read by the pack from the specular attachment: the second attachment holds only what the effects and the outlines add */
    emissionColor = vec4(0.0);

    color *= vertexColor * ColorModulator;

    if (OutlineEmission > 0.0)
    {
        emissionColor = vec4(color.rgb * color.a * OutlineEmission, color.a);
    }

    color.rgb = mix(overlayColor.rgb, color.rgb, overlayColor.a);
    color *= lightMapColor;

#ifdef BBS_NO_DIFFUSE
    fragColor = color;
#else
    fragColor = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
#endif
}
