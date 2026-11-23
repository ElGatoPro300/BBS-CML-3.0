import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.outline.OutlineColorMode;
import mchorse.bbs_mod.modifiers.outline.OutlineModifier;
import mchorse.bbs_mod.modifiers.outline.OutlineScreenGradient;
import mchorse.bbs_mod.modifiers.outline.OutlineStyle;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryModifier;
import mchorse.bbs_mod.modifiers.outlinegradient.OutlineGradient;
import mchorse.bbs_mod.modifiers.outlinegradient.OutlineGradientStops;

import java.util.List;

/**
 * Checks the custom gradient of the Outline (Visual) (OVG1): the stops shared with the Geometry outline, the mode, the style with and
 * without gradient (equality), the ranges, the opacity, and that the Geometry outline still reads its gradient through the shared code.
 */
public class OutlineVisualGradientCheck
{
    private static int failures;

    private static void check(boolean condition, String name)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAIL " + name);
        }
    }

    private static OutlineStyle style(OutlineModifier outline)
    {
        return outline.style(ModifierKeyframeContext.FORM_DEFAULTS, null, 0F);
    }

    private static void stops()
    {
        check(OutlineGradientStops.paramId(0, 0).equals("gradient_1_r") && OutlineGradientStops.paramId(15, 4).equals("gradient_16_pos"), "the ids of the colors count from 1");
        check(OutlineGradientStops.stopOf("gradient_3_a") == 2 && OutlineGradientStops.stopOf("gradient_17_a") == -1 && OutlineGradientStops.stopOf("gradient_scale") == -1, "a track names its color, and anything else is none");
        check(OutlineGradientStops.defaultOf(1, 4) == 0.5F && OutlineGradientStops.defaultOf(0, 3) == 1F, "the defaults spread the colors by halving the gap");

        OutlineModifier outline = new OutlineModifier();

        check(outline.gradientStops.shown() == 2 && outline.gradientStops.count.get() == 2, "a new gradient has two colors");

        outline.gradientStops.setColor(0, 0x80FF0000);

        check(outline.gradientStops.getColor(0) == 0x80FF0000, "a stored color is read back packed");

        outline.gradientStops.remap(new int[] {1, 0}, 3);

        check(outline.gradientStops.count.get() == 3 && outline.gradientStops.getColor(1) == 0x80FF0000, "remapping moves the colors and sets the count");

        outline.gradientStops.count.set(99);

        check(outline.gradientStops.shown() == OutlineGradient.MAX_STOPS, "the count is brought into its range where it is read");
    }

    private static void mode()
    {
        check(OutlineColorMode.byId("gradient") == OutlineColorMode.GRADIENT && OutlineColorMode.byId("x") == OutlineColorMode.SOLID && OutlineColorMode.byId(null) == OutlineColorMode.SOLID, "the mode is read by id, solid when unknown");

        OutlineModifier outline = new OutlineModifier();

        check(outline.getColorMode() == OutlineColorMode.SOLID, "a new outline is solid");
        check(style(outline).equals(OutlineStyle.DEFAULT) && !style(outline).gradient().active(), "and its style is the old default, with no gradient");
    }

    private static void styles()
    {
        OutlineModifier outline = new OutlineModifier();

        outline.rainbow.set(true);

        OutlineStyle rainbow = style(outline);

        check(rainbow.rainbow() && !rainbow.gradient().active(), "the rainbow is as it was");

        outline.colorMode.set(OutlineColorMode.GRADIENT.id);
        outline.gradientAngle.set(45F);
        outline.gradientOffset.set(0.25F);
        outline.gradientScale.set(4F);

        OutlineStyle gradient = style(outline);

        check(gradient.gradient().active() && !gradient.rainbow() && gradient.tick() == 0F && gradient.deterministic(), "a gradient takes the place of the rainbow (and of its clock)");
        check(gradient.gradient().angle() == 45F && gradient.gradient().offset() == 0.25F && gradient.gradient().colors().cycles() == 2F, "the angle, the offset and the cycles (the scale is in half cycles) reach the style");
        check(gradient.gradient().colors().stops().size() == 2, "it has the colors the outline has");

        outline.rainbow.set(false);

        check(style(outline).equals(gradient), "two styles with the same gradient are equal whatever the rainbow switch says");

        outline.gradientAngle.set(Float.NaN);

        check(style(outline).gradient().angle() == 0F, "a non-finite angle is 0");

        OutlineStyle faded = gradient.withOpacity(0.5F);

        check((faded.gradient().colors().stops().get(0).argb() >>> 24) == 128 && faded.gradient().active(), "an opacity fades every color of the gradient");
        check(OutlineStyle.DEFAULT.withOpacity(0.5F).gradient().equals(OutlineScreenGradient.NONE), "and leaves a plain style without gradient");

        OutlineModifier clear = new OutlineModifier();

        clear.colorMode.set(OutlineColorMode.GRADIENT.id);
        clear.gradientStops.setColor(0, 0x00000000);
        clear.gradientStops.setColor(1, 0x00000000);

        check(!style(clear).isVisible(), "a gradient of colors that are all transparent draws nothing");
        check(style(new OutlineModifier()).isVisible(), "and a plain outline still does");
    }

    private static void geometry()
    {
        OutlineGeometryModifier geometry = new OutlineGeometryModifier();

        check(geometry.gradientCount == geometry.gradientStops.count && OutlineGeometryModifier.gradientParamId(2, 1).equals("gradient_3_g"), "the Geometry outline keeps its ids through the shared stops");
        check(OutlineGeometryModifier.gradientStopOf("gradient_2_pos") == 1 && geometry.gradientPart(1, 4).get() == 0.5F, "and its parts and defaults");

        geometry.setGradientColor(1, 0xFF112233);

        check(geometry.getGradientColor(1) == 0xFF112233, "and its colors");
    }

    /** The composition pass reads the rows of the gradient table by the layout the renderer writes: colors from texel 2, positions after the last color. */
    private static void shaderLayout() throws java.io.IOException
    {
        String shader = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/resources/assets/bbs/shaders/core/outline_composite.fsh"));
        int positions = 2 + OutlineGradient.MAX_STOPS;

        check(shader.contains("ivec2(" + positions + " + i, row)") && shader.contains("ivec2(" + positions + ", row)"), "the shader reads the positions after the last of the colors");
        check(shader.contains("2, " + OutlineGradient.MAX_STOPS + ");") && shader.contains("ivec2(2 + count - 1, row)"), "and as many colors as the gradient can have");
        check(shader.contains("selectedStyle.z < -1.5") && shader.contains("uniform sampler2D Sampler6;"), "a style with a speed of -2 takes the table of gradients");
    }

    public static void main(String[] args) throws java.io.IOException
    {
        shaderLayout();
        stops();
        mode();
        styles();
        geometry();

        if (failures > 0)
        {
            System.out.println(failures + " failure(s)");
            System.exit(1);
        }

        System.out.println("OutlineVisualGradientCheck ok");
    }
}
