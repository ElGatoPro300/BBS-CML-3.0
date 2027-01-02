#version 330
#extension GL_ARB_separate_shader_objects : require

#include <bbs:bbs_color_adjustments.glsl>
#include <bbs:bbs_surface_color.glsl>

uniform sampler2D Sampler0;
layout(std140) uniform BBSColorEffects {
    vec4 Adjustments;
    vec4 SurfaceTint;
    int SurfaceMode;
};
layout(location = 0) out vec4 fragColor;

void main()
{
    vec4 source = texelFetch(Sampler0, ivec2(gl_FragCoord.xy), 0);
    vec4 painted = bbsApplySurfaceColor(source, SurfaceTint, 1, 1.0, 0.0);
    fragColor = SurfaceMode == 0 ? vec4(bbsAdjustColor(painted.rgb, Adjustments), source.a)
        : bbsApplySurfaceColor(source, SurfaceTint, SurfaceMode, 1.0, 0.0);
}
