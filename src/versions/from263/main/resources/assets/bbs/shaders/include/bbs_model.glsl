#ifndef BBS_BBS_MODEL_GLSL
#define BBS_BBS_MODEL_GLSL

/* Mirrors mchorse.bbs_mod.graphics.uniform.BBSUniforms.MODEL. */
layout(std140) uniform BBSModel {
    mat3 NormalMat;
    mat3 ViewRotationMat;
    float Unlit;
    float NoDiffuse;
    float EmissionStrength;
    float OutlineEmission;
    int HasNormal;
    vec2 NormalFlip;
    bool bbsMaterialActive;
    vec2 bbsMaterialIntensity;
    int SpecularSeus;
};

#endif
