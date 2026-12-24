#ifndef BBS_BBS_ENCHANT_GLINT_GLSL
#define BBS_BBS_ENCHANT_GLINT_GLSL

/* Mirrors mchorse.bbs_mod.graphics.uniform.BBSUniforms.ENCHANT_GLINT. */
layout(std140) uniform BBSEnchantGlint {
    mat4 ViewToForm;
    mat3 RootNormalInv;
    float Darkness;
    int UseBodyMask;
    int Mapping;
    int ExplicitUv;
    int DerivedNormal;
    int VertexAlpha;
    float MaskedOpacity;
};

#endif
