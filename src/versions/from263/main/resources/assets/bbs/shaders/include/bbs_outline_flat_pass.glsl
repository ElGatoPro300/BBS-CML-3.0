#ifndef BBS_BBS_OUTLINE_FLAT_PASS_GLSL
#define BBS_BBS_OUTLINE_FLAT_PASS_GLSL

/* Mirrors mchorse.bbs_mod.graphics.uniform.BBSUniforms.OUTLINE_FLAT_PASS. */
layout(std140) uniform BBSOutlineFlatPass {
    vec4 Crop;
    vec3 Grid;
    vec2 Scale;
    vec2 Offset;
    float Radius;
    int Jump;
    int Colored;
    int Hollow;
    int Pass;
    ivec2 TileReach;
};

#endif
