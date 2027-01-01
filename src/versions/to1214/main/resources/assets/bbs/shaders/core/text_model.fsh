#version 150

#moj_import <fog.glsl>
#moj_import <bbs:bbs_color_adjustments.glsl>
#moj_import <bbs:bbs_surface_color.glsl>
#moj_import <bbs:bbs_color_mask.glsl>

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in float vertexDistance;
in vec4 vertexColor;
in vec2 texCoord0;

out vec4 fragColor;

void main()
{
    /* The colour effects act on the colour of the glyphs (the texture times the colour of the text), before the light: the glyph texture alone is white, which a grade cannot
       make any whiter or a hue or saturation change, and an outline in a colour would take the effect only through its multiplication */
    vec4 color = bbsApplyColorMask(texture(Sampler0, texCoord0) * vertexColor) * ColorModulator;

    if (color.a <= 0.004)
    {
        discard;
    }

    fragColor = linear_fog(color, vertexDistance, FogStart, FogEnd, FogColor);
}
