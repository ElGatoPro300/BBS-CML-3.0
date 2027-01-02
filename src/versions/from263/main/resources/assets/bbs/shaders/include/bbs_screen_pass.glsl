#ifndef BBS_BBS_SCREEN_PASS_GLSL
#define BBS_BBS_SCREEN_PASS_GLSL

/* Mirrors mchorse.bbs_mod.graphics.uniform.BBSUniforms.SCREEN_PASS. */
layout(std140) uniform BBSScreenPass {
    vec2 Direction;
    int Radius;
    int SceneSampleRadius;
    float Seconds;
    float Fade;
    vec2 Stretch;
    /* 1 when an outline of the view goes around the cubes, and their marks were drawn */
    int Cubes;
};

#endif
