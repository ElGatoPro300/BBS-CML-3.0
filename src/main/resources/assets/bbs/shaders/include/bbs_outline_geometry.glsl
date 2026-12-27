#ifndef BBS_BBS_OUTLINE_GEOMETRY_GLSL
#define BBS_BBS_OUTLINE_GEOMETRY_GLSL

/* Mirrors mchorse.bbs_mod.graphics.uniform.BBSUniforms.OUTLINE_GEOMETRY. */
layout(std140) uniform BBSOutlineGeometry {
    mat4 GroupToModel;
    vec4 GradientRow;
    vec4 Rainbow;
    vec4 FaceColor0;
    vec4 FaceColor1;
    vec4 FaceColor2;
    vec4 FaceColor3;
    vec4 FaceColor4;
    vec4 FaceColor5;
    vec4 GradientColor0;
    vec4 GradientColor1;
    vec4 GradientColor2;
    vec4 GradientColor3;
    vec4 GradientColor4;
    vec4 GradientColor5;
    vec4 GradientColor6;
    vec4 GradientColor7;
    vec4 GradientPos0;
    vec4 GradientPos1;
    float Seconds;
    float TextureMix;
    int Mode;
    int GradientCount;
    int Capture;
    int TextureMode;
    int TextureAlpha;
    int Lit;
    float EmissionOut;
    /* 1: the UV is the one of a mesh as it is, which may go past 1 where the texture repeats; 0: its x carries the side of a cube (see outline_geometry.vsh) */
    int PlainUv;
};

#endif
