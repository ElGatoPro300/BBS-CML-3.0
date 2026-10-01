#version 150

#moj_import <bbs:bbs_color_adjustments.glsl>

uniform sampler2D Sampler0;
uniform vec4 Adjustments;
out vec4 fragColor;

void main()
{
    vec4 source = texelFetch(Sampler0, ivec2(gl_FragCoord.xy), 0);
    fragColor = vec4(bbsAdjustColor(source.rgb, Adjustments), source.a);
}
