#ifndef BBS_BBS_OUTLINE_MASK_GLSL
#define BBS_BBS_OUTLINE_MASK_GLSL

/* Mirrors mchorse.bbs_mod.graphics.uniform.BBSUniforms.OUTLINE_MASK. */
layout(std140) uniform BBSOutlineMask {
    vec4 OutlineColor;
    vec4 OutlineStyle;
    float DepthSampleRadius;
    /* 1 when the contour has an opacity of its own (its output layer): what is captured is in the silhouette whatever alpha its vertices have */
    float SolidAlpha;
    int UseMask;
    float MaskedOpacity;
    /* The mark of the cube that is drawn, from 1 (0: it has none), the opacity of the lines between the cubes, and whether the vertices have marks: the first is then the number they begin after */
    vec3 OutlineCube;
};

#endif
