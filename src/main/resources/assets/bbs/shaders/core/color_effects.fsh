#version 330

#moj_import <bbs:bbs_color_adjustments.glsl>
#moj_import <bbs:bbs_surface_color.glsl>

uniform sampler2D Sampler0;
uniform vec4 Adjustments;
uniform vec4 SurfaceTint;
uniform int SurfaceMode;
out vec4 fragColor;

void main()
{
    vec4 source = texelFetch(Sampler0, ivec2(gl_FragCoord.xy), 0);
    vec4 painted = bbsApplySurfaceColor(source, SurfaceTint, 1, 1.0, 0.0);
    fragColor = SurfaceMode == 0 ? vec4(bbsAdjustColor(painted.rgb, Adjustments), source.a)
        : bbsApplySurfaceColor(source, SurfaceTint, SurfaceMode, 1.0, 0.0);
}
