import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.OutlineGeometryTarget;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineFace;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineFaceColors;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryColorMode;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryModifier;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryModifierType;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineTextureMode;
import mchorse.bbs_mod.modifiers.outlinegradient.OutlineGradient;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.overrides.OverrideOp;
import mchorse.bbs_mod.modifiers.registry.DopeParamGroup;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Checks the data of the Outline (Geometry) modifier: styles, the nesting table, and the modifier itself. */
public class OutlineGeometryCheck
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

    private static OutlineGeometryStyle solid(int color, float width)
    {
        return OutlineGeometryStyle.of(color, width, OutlineGeometryColorMode.SOLID, null, 1F, 1F, 0F, true, true);
    }

    private static boolean near(float a, float b)
    {
        return Math.abs(a - b) < 0.0001F;
    }

    public static void main(String[] args)
    {
        /* Modes and faces */
        check(OutlineGeometryColorMode.byId("faces") == OutlineGeometryColorMode.FACES && OutlineGeometryColorMode.byId("rainbow") == OutlineGeometryColorMode.RAINBOW, "a mode is found by its id");
        check(OutlineGeometryColorMode.byId(null) == OutlineGeometryColorMode.SOLID && OutlineGeometryColorMode.byId("nope") == OutlineGeometryColorMode.SOLID, "a missing or unknown mode is the solid one");

        OutlineFaceColors faces = new OutlineFaceColors(1, 2, 3, 4, 5, 6);

        check(faces.get(OutlineFace.FRONT) == 1 && faces.get(OutlineFace.RIGHT) == 2 && faces.get(OutlineFace.BACK) == 3 && faces.get(OutlineFace.LEFT) == 4 && faces.get(OutlineFace.TOP) == 5 && faces.get(OutlineFace.BOTTOM) == 6, "each side reads its own color");
        check(OutlineFace.FRONT.paramId("r").equals("face_front_r") && OutlineFace.BOTTOM.paramId("a").equals("face_bottom_a") && OutlineFace.values().length == 6 && OutlineFace.CHANNELS.length == 4, "each channel of the six sides has the id of its parameter");
        check(OutlineFaceColors.uniform(0xFF123456).get(OutlineFace.TOP) == 0xFF123456 && OutlineFaceColors.DEFAULT.isVisible() && !OutlineFaceColors.uniform(0x00FFFFFF).isVisible(), "a uniform set has one color and only a fully transparent one is invisible");
        check(new OutlineFaceColors(0, 0, 0, 0, 0, 0x01000000).isVisible(), "one visible side is enough for the set to draw");

        /* Styles */
        OutlineGeometryStyle clamped = OutlineGeometryStyle.of(0xFFFF0000, 99F, null, null, -3F, 100F, 99F, false, false);

        check(near(clamped.width(), OutlineGeometryStyle.MAX_WIDTH) && clamped.rainbowSpeed() == 0F && near(clamped.rainbowScale(), OutlineGeometryStyle.MAX_SCALE) && near(clamped.minBlock(), OutlineGeometryStyle.MAX_MIN_BLOCK), "numbers are clamped to the range of the renderer");
        check(clamped.mode() == OutlineGeometryColorMode.SOLID && clamped.faces().equals(OutlineFaceColors.DEFAULT) && !clamped.omitInner() && !clamped.alphaMask(), "a missing mode and set take their defaults, and the filters are kept");
        check(near(OutlineGeometryStyle.of(0xFFFFFFFF, Float.NaN, null, null, Float.POSITIVE_INFINITY, Float.NaN, Float.NaN, true, true).width(), OutlineGeometryStyle.DEFAULT_WIDTH), "a non-finite number falls back to its default");
        check(OutlineGeometryStyle.DEFAULT.isVisible() && !solid(0x00FFFFFF, 1F).isVisible() && !solid(0xFFFFFFFF, 0F).isVisible(), "a transparent or zero-width style draws nothing");

        OutlineGeometryStyle facesOnly = OutlineGeometryStyle.of(0x00FFFFFF, 1F, OutlineGeometryColorMode.FACES, OutlineFaceColors.uniform(0xFF00FF00), 1F, 1F, 0F, true, true);
        OutlineGeometryStyle facesHidden = OutlineGeometryStyle.of(0xFFFFFFFF, 1F, OutlineGeometryColorMode.FACES, OutlineFaceColors.uniform(0x0000FF00), 1F, 1F, 0F, true, true);
        OutlineGeometryStyle rainbow = OutlineGeometryStyle.of(0xFFFFFFFF, 1F, OutlineGeometryColorMode.RAINBOW, OutlineFaceColors.uniform(0x00000000), 1F, 1F, 0F, true, true);

        check(facesOnly.isVisible() && !facesHidden.isVisible() && rainbow.isVisible(), "the Faces mode looks at the colors of the sides, the others at the main color");

        OutlineGeometryStyle faded = OutlineGeometryStyle.of(0xFFFFFFFF, 1F, OutlineGeometryColorMode.FACES, OutlineFaceColors.uniform(0xFFFFFFFF), 1F, 1F, 0F, true, true).withOpacity(0.5F);
        int alpha = faded.color() >>> 24;

        check((alpha == 127 || alpha == 128) && (faded.faces().get(OutlineFace.LEFT) >>> 24) == alpha && (faded.color() & 0xFFFFFF) == 0xFFFFFF && near(faded.width(), 1F) && !solid(0xFFFFFFFF, 1F).withOpacity(0F).isVisible(), "an opacity scales every alpha and nothing else, and a hidden one draws nothing");
        check(solid(0xFFFFFFFF, 1F).withOpacity(Float.NaN).equals(solid(0xFFFFFFFF, 1F)), "a non-finite opacity leaves the style as it was");

        /* Table: the layers of a limb nest in stack order */
        OutlineGeometryStyle red = solid(0xFFFF0000, 1F);
        OutlineGeometryStyle blue = solid(0xFF0000FF, 2F);
        OutlineGeometryStyle green = solid(0xFF00FF00, 0.5F);
        OutlineGeometryTable table = new OutlineGeometryTable();

        check(table.isEmpty() && !table.hasForm() && table.limbs().isEmpty() && table.layersOf("limb/head").isEmpty() && table.formLayers().isEmpty(), "an empty table outlines nothing");

        table.contribute(red, List.of(), true);
        table.contribute(blue, List.of("limb/arm"), false);
        table.contribute(green, List.of("limb/arm", "limb/leg"), false);

        List<OutlineGeometryLayer> arm = table.layersOf("limb/arm");

        check(arm.size() == 3 && arm.get(0).style() == red && arm.get(1).style() == blue && arm.get(2).style() == green, "the layers of a limb are the ones of the form and the ones that name it, in stack order");
        check(near(arm.get(0).inflate(), 1F) && near(arm.get(1).inflate(), 3F) && near(arm.get(2).inflate(), 3.5F), "each layer wraps the previous: the inflate is the sum of the widths so far");
        check(near(arm.get(0).inner(), 0F) && near(arm.get(1).inner(), 1F) && near(arm.get(2).inner(), 3F), "the inside of a layer is where the one before ends, and the first one starts at the cube");

        List<OutlineGeometryLayer> head = table.layersOf("limb/head");

        check(head.size() == 1 && head.get(0).style() == red && near(head.get(0).inflate(), 1F), "a limb that nothing names only has the layers of the form");
        check(table.layersOf("limb/leg").size() == 2 && table.layersOf("limb/leg").get(1).style() == green && near(table.layersOf("limb/leg").get(1).inflate(), 1.5F), "a limb named by one modifier nests it over the form, without the width of modifiers that do not reach it");
        check(table.hasForm() && table.limbs().equals(Set.of("limb/arm", "limb/leg")) && table.formLayers().size() == 1, "the table knows the form scope and the named limbs");

        List<OutlineGeometryLayer> order = table.drawOrder("limb/arm");

        check(order.size() == 3 && order.get(0).style() == green && order.get(2).style() == red, "the shells are drawn from the outermost to the innermost");
        check(table.layersOf("limb/arm").get(0).style() == red, "reading the draw order does not reorder the layers");

        /* A different order of the stack nests differently */
        OutlineGeometryTable swapped = new OutlineGeometryTable();

        swapped.contribute(blue, List.of("limb/arm"), false);
        swapped.contribute(red, List.of(), true);

        List<OutlineGeometryLayer> swappedArm = swapped.layersOf("limb/arm");

        check(swappedArm.get(0).style() == blue && swappedArm.get(1).style() == red && near(swappedArm.get(0).inflate(), 2F) && near(swappedArm.get(1).inflate(), 3F), "changing the order of the modifiers changes the nesting");

        /* What contributes nothing */
        OutlineGeometryTable skipped = new OutlineGeometryTable();

        skipped.contribute(null, List.of(), true);
        skipped.contribute(solid(0x00FFFFFF, 1F), List.of(), true);
        skipped.contribute(solid(0xFFFFFFFF, 0F), List.of("limb/arm"), false);
        skipped.contribute(red, List.of(), false);
        skipped.contribute(red, null, false);

        check(skipped.isEmpty(), "a style that draws nothing, or a limb scope that names no limb, does not change the table");

        skipped.contribute(solid(0x00FFFFFF, 3F), List.of(), true);
        skipped.contribute(blue, List.of("limb/arm"), false);

        check(skipped.layersOf("limb/arm").size() == 1 && near(skipped.layersOf("limb/arm").get(0).inflate(), 2F), "a layer that draws nothing does not add its width to the nesting");

        table.clear();

        check(table.isEmpty() && table.layersOf("limb/arm").isEmpty(), "clear empties the table for the next frame");

        /* The modifier */
        OutlineGeometryModifierType type = new OutlineGeometryModifierType();
        OutlineGeometryModifier modifier = (OutlineGeometryModifier) type.create();

        check(type.getId().equals(modifier.getType()) && type.supportsScope(ModifierScope.FORM) && type.supportsScope(ModifierScope.LIMB) && !type.supportsScope(ModifierScope.REPLAY), "the type creates the modifier and supports form and limb scope");
        check(modifier.style(ModifierKeyframeContext.FORM_DEFAULTS, null, 0F).equals(OutlineGeometryStyle.DEFAULT), "a new modifier has the default style");

        modifier.setColor(0x80FF0000);
        modifier.width.set(3F);
        modifier.colorMode.set(OutlineGeometryColorMode.FACES.id);
        modifier.setFaceColors(new OutlineFaceColors(0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFFFFFF00, 0xFFFF00FF, 0xFF00FFFF));
        modifier.rainbowSpeed.set(3F);
        modifier.rainbowScale.set(2F);
        modifier.rainbowGradient.set(true);
        modifier.rainbowPhase.set(0.25F);
        modifier.minBlock.set(4F);
        modifier.omitInner.set(false);
        modifier.alphaMask.set(false);
        modifier.perCube.set(1F);
        modifier.textureMode.set(OutlineTextureMode.MIX.id);
        modifier.luminous.set(false);
        modifier.glow.set(2.5F);
        modifier.glowRadius.set(12F);
        modifier.textureMix.set(0.75F);
        modifier.texture.set(Link.assets("textures/outline.png"));

        BaseType data = modifier.toData();
        OutlineGeometryModifier loaded = new OutlineGeometryModifier();

        loaded.fromData(data);

        OutlineGeometryStyle style = loaded.style(ModifierKeyframeContext.FORM_DEFAULTS, null, 0F);

        check(near(style.width(), 3F) && style.mode() == OutlineGeometryColorMode.FACES && style.rainbowSpeed() == 3F && style.rainbowScale() == 2F && near(style.minBlock(), 4F) && !style.omitInner() && !style.alphaMask(), "the numbers, the mode and the filters survive saving and loading");
        check(style.textureMode() == OutlineTextureMode.MIX && near(style.textureMix(), 0.75F) && Link.assets("textures/outline.png").equals(style.texture()), "the texture mode, the mix amount and the image survive saving and loading");
        check(style.perCube() == OutlineGeometryStyle.AROUND_CUBES && OutlineGeometryStyle.DEFAULT.perCube() == OutlineGeometryStyle.AROUND_FORM, "the outline around every cube survives saving and loading, and a new outline goes around the form");
        check(near(style.glow(), 2.5F) && near(style.glowRadius(), 12F) && OutlineGeometryStyle.DEFAULT.glow() == 0F, "the glow and its radius survive saving and loading, and a new outline has no halo");
        check(near(OutlineGeometryStyle.of(0xFFFFFFFF, 1F, null, null, 1F, 1F, false, 0F, 0F, true, true, 0F, true, null, 0.5F, null, true, 1.0E9F, 999F).glow(), OutlineGeometryStyle.MAX_GLOW) && near(OutlineGeometryStyle.of(0xFFFFFFFF, 1F, null, null, 1F, 1F, false, 0F, 0F, true, true, 0F, true, null, 0.5F, null, true, -1F, Float.NaN).glowRadius(), OutlineGeometryStyle.DEFAULT_GLOW_RADIUS), "the glow is clamped to its range and a non-finite radius falls back to its default");
        check(!style.luminous() && OutlineGeometryStyle.DEFAULT.luminous() && new OutlineGeometryModifier().style(ModifierKeyframeContext.FORM_DEFAULTS, null, 0F).luminous() && !type.getAnimatableParams().contains("luminous"), "luminous is stored and survives saving and loading; a new outline is luminous and the option is not keyed");
        check(OutlineGeometryStyle.DEFAULT.textureMode() == OutlineTextureMode.REPLACE && OutlineGeometryStyle.DEFAULT.texture() == null && OutlineTextureMode.byId("nonsense") == OutlineTextureMode.REPLACE && OutlineTextureMode.byId(null) == OutlineTextureMode.REPLACE, "a new outline is not textured, and an unknown mode is Replace");
        check(near(OutlineGeometryStyle.of(0xFFFFFFFF, 1F, null, null, 1F, 1F, false, 0F, 0F, true, true, 0F, true, null, 9F, null).textureMix(), 1F) && OutlineGeometryStyle.of(0xFFFFFFFF, 1F, null, null, 1F, 1F, false, 0F, 0F, true, true, 0F, true, null, Float.NaN, null).textureMode() == OutlineTextureMode.REPLACE, "the mix amount is clamped to 0..1 and a missing mode is Replace");
        check(!OutlineTextureMode.REPLACE.packSupported == false && OutlineTextureMode.MULTIPLY.packSupported && OutlineTextureMode.TEXTURE.packSupported && !OutlineTextureMode.ADD.packSupported && !OutlineTextureMode.SCREEN.packSupported && !OutlineTextureMode.MIX.packSupported, "a shader pack can do Replace, Multiply and Texture only");
        check(Math.abs((style.color() >>> 24) - 128) <= 1 && ((style.color() >> 16) & 255) == 255, "the main color survives saving and loading");
        check(style.rainbowGradient() && near(style.rainbowPhase(), 0.25F) && !OutlineGeometryStyle.DEFAULT.rainbowGradient() && near(OutlineGeometryStyle.DEFAULT.rainbowPhase(), 0F), "the gradient and the phase of the rainbow survive saving and loading, and a new modifier has one color changing with the time"
        );
        check(near(OutlineGeometryStyle.of(0xFFFFFFFF, 1F, null, null, 1F, 1F, true, 99F, 0F, true, true).rainbowPhase(), 99F) && near(OutlineGeometryStyle.of(0xFFFFFFFF, 1F, null, null, 1F, 1F, true, -1234.5F, 0F, true, true).rainbowPhase(), -1234.5F) && near(OutlineGeometryStyle.of(0xFFFFFFFF, 1F, null, null, 1F, 1F, true, Float.NaN, 0F, true, true).rainbowPhase(), 0F), "the phase has no limit and a non-finite one is zero");
        check(style.faces().get(OutlineFace.FRONT) == 0xFFFF0000 && style.faces().get(OutlineFace.RIGHT) == 0xFF00FF00 && style.faces().get(OutlineFace.BACK) == 0xFF0000FF && style.faces().get(OutlineFace.LEFT) == 0xFFFFFF00 && style.faces().get(OutlineFace.TOP) == 0xFFFF00FF && style.faces().get(OutlineFace.BOTTOM) == 0xFF00FFFF, "the six colors survive saving and loading, each on its own side");

        check(type.getAnimatableParams().contains("width") && type.getAnimatableParams().contains("color_a") && type.getAnimatableParams().contains("rainbow_speed") && type.getAnimatableParams().contains("enabled"), "the main color, the width and the rainbow can be keyed");
        check(!type.getAnimatableParams().contains("color_mode") && !type.getAnimatableParams().contains("min_block") && !type.getAnimatableParams().contains("omit_inner") && !type.getAnimatableParams().contains("alpha_mask"), "the mode and the filters are stored values, not keyed");

        int keyedFaces = 0;

        for (OutlineFace face : OutlineFace.values())
        {
            for (String channel : OutlineFace.CHANNELS)
            {
                keyedFaces += type.getAnimatableParams().contains(face.paramId(channel)) && type.getDopeTrackParams().contains(face.paramId(channel)) ? 1 : 0;
            }
        }

        check(keyedFaces == 24 && type.getAnimatableParams().size() == 15 + 24 + 89 + 10 + 1 && type.getDopeTrackParams().size() == 15 + 24 + 89 + 10 && !type.getDopeTrackParams().contains("enabled"), "the four channels of each of the six sides can be keyed, as rows of the modifier");
        check(modifier.get("face_left_g") == modifier.faceChannel(OutlineFace.LEFT, 1) && modifier.get("face_top_a") == modifier.faceChannel(OutlineFace.TOP, 3), "the channel of a side is the value that its id names");
        check(type.getExposedVariables().size() == 16 + 24 + 89 + 10, "every keyed channel is a declared variable");

        /* The groups of tracks: one subgroup per color, and the width stays a plain track */
        List<DopeParamGroup> groups = type.getDopeParamGroups();
        Set<String> grouped = new HashSet<>();

        for (DopeParamGroup group : groups)
        {
            grouped.addAll(group.params());
        }

        check(groups.size() == 10 + 16 + 2 && groups.get(0).id().equals(OutlineGeometryModifierType.GROUP_COLOR) && groups.get(0).params().equals(List.of("color_r", "color_g", "color_b", "color_a")), "the main color is the first group of tracks, with its four channels");
        check(groups.get(1).id().equals(OutlineGeometryModifierType.GROUP_RAINBOW) && groups.get(1).params().equals(List.of("rainbow_speed", "rainbow_scale", "rainbow_gradient", "rainbow_phase", "deterministic")), "the rainbow is a group of its own");
        check(groups.get(2).id().equals(OutlineGeometryModifierType.faceGroupId(OutlineFace.FRONT)) && groups.get(2).params().equals(List.of("face_front_r", "face_front_g", "face_front_b", "face_front_a")) && groups.get(7).id().equals("face_bottom"), "each side has its own group with its four channels, in the order of the sides");
        check(groups.get(8).id().equals(OutlineGeometryModifierType.GROUP_TEXTURE) && groups.get(8).params().equals(List.of("texture_mix", "texture")) && type.getAnimatableParams().contains("texture") && !type.getAnimatableParams().contains("texture_mode"), "the mix amount and the image are keyed, in a group of their own; the mode is a stored value");
        check(groups.get(9).id().equals(OutlineGeometryModifierType.GROUP_GLOW) && groups.get(9).params().equals(List.of("glow", "glow_radius")) && type.getAnimatableParams().contains("glow") && type.getAnimatableParams().contains("glow_radius"), "the glow and its radius are keyed, in a group of their own");
        check(grouped.size() == 4 + 5 + 24 + 2 + 2 + 80 + 10 + 9 && !grouped.contains("width") && !grouped.contains("enabled") && type.getDopeTrackParams().containsAll(grouped), "every color track is in exactly one group and the width is a plain track");

        /* The gradient: up to sixteen colors with four channels and a position each, and a transform; one group of tracks per color */
        check(groups.get(10).id().equals("gradient_1") && groups.get(10).params().equals(List.of("gradient_1_r", "gradient_1_g", "gradient_1_b", "gradient_1_a", "gradient_1_pos")) && groups.get(25).id().equals("gradient_16") && groups.get(26).id().equals(OutlineGeometryModifierType.GROUP_GRADIENT_TRANSFORM) && groups.get(26).params().size() == 10 && groups.get(26).params().get(9).equals("gradient_scale") && groups.get(27).id().equals(OutlineGeometryModifierType.GROUP_RAINBOW_TRANSFORM) && groups.get(27).params().equals(List.of(OutlineGeometryModifier.RAINBOW_TRANSFORM)), "each color of the gradient is a group of five tracks, followed by the group of the transform");
        check(type.getAnimatableParams().containsAll(grouped) && !type.getAnimatableParams().contains("gradient_count") && modifier.get("gradient_3_pos") == modifier.gradientPart(2, 4) && modifier.get("gradient_ry") == modifier.gradientTransform(4), "the tracks of the gradient are keyed and the count is a stored value");

        OutlineGeometryModifier gm = new OutlineGeometryModifier();

        gm.colorMode.set(OutlineGeometryColorMode.GRADIENT.id);

        OutlineGradient two = gm.style(ModifierKeyframeContext.FORM_DEFAULTS, null, 0F).gradient();

        check(gm.gradientCount.get() == 2 && two.stops().size() == 2 && two.stops().get(0).argb() == OutlineGradient.DEFAULT_COLORS[0] && two.stops().get(1).argb() == OutlineGradient.DEFAULT_COLORS[1] && near(two.stops().get(1).position(), 0.5F) && two.stops().equals(OutlineGradient.DEFAULT.stops()) && near(two.cycles(), 0.5F), "a new gradient has two colors, spread over the cycle");

        gm.gradientCount.set(4);

        OutlineGradient four = gm.style(ModifierKeyframeContext.FORM_DEFAULTS, null, 0F).gradient();

        check(four.stops().size() == 4 && near(four.stops().get(1).position(), 0.25F) && four.stops().get(1).argb() == OutlineGradient.DEFAULT_COLORS[2] && near(four.stops().get(3).position(), 0.75F), "the colors are sorted by position, so the third color lies between the first two");

        gm.gradientCount.set(99);

        check(gm.style(ModifierKeyframeContext.FORM_DEFAULTS, null, 0F).gradient().stops().size() == OutlineGradient.MAX_STOPS, "a count above the limit still gives sixteen colors");

        gm.gradientCount.set(3);
        gm.setGradientColor(2, 0xFF123456);
        gm.gradientPart(2, 4).set(0.9F);
        gm.gradientTransform(4).set(45F);
        gm.gradientTransform(6).set(-3F);

        OutlineGeometryModifier gl = new OutlineGeometryModifier();

        gl.fromData(gm.toData());

        OutlineGradient loadedGradient = gl.style(ModifierKeyframeContext.FORM_DEFAULTS, null, 0F).gradient();

        check(gl.colorMode.get().equals("gradient") && gl.gradientCount.get() == 3 && loadedGradient.stops().size() == 3 && loadedGradient.stops().get(2).argb() == 0xFF123456 && near(loadedGradient.stops().get(2).position(), 0.9F) && near(loadedGradient.ry(), 45F) && near(loadedGradient.px(), -3F), "the count, the colors, the positions and the transform survive saving and loading");
        check(OutlineGeometryStyle.of(0xFFFFFFFF, 0.5F, OutlineGeometryColorMode.SOLID, null, 1F, 1F, false, 0F, 0F, false, true, 0F, true, null, 0.5F, null, true, 0F, 8F, loadedGradient).equals(OutlineGeometryStyle.DEFAULT) && !OutlineGeometryStyle.of(0xFFFFFFFF, 0.5F, OutlineGeometryColorMode.GRADIENT, null, 1F, 1F, false, 0F, 0F, false, true, 0F, true, null, 0.5F, null, true, 0F, 8F, loadedGradient).equals(OutlineGeometryStyle.DEFAULT), "outside the Gradient mode the colors do not count, so two styles that look the same are equal");
        check(gl.style(ModifierKeyframeContext.FORM_DEFAULTS, null, 0F).baseColor() == 0xFF00E5FF && OutlineGeometryStyle.DEFAULT.baseColor() == 0xFFFFFFFF, "the layers that show one color take the first color of the gradient, or the main color");

        /* What the timeline shows: only the tracks of the colors the gradient has */
        gm.gradientCount.set(2);

        check(type.showsDopeParam(gm, "gradient_2_pos") && !type.showsDopeParam(gm, "gradient_3_r") && type.showsDopeParam(gm, "gradient_ty") && type.showsDopeParam(gm, "color_r") && type.showsDopeParam(gm, "width"), "the tracks of a color the gradient does not have are hidden");

        String layoutTwo = type.dopeLayoutKey(gm);

        gm.gradientCount.set(3);

        check(type.showsDopeParam(gm, "gradient_3_r") && !type.dopeLayoutKey(gm).equals(layoutTwo) && type.dopeLayoutKey(gm).equals(type.dopeLayoutKey(gm)), "adding a color shows its tracks, and the key that makes the timeline rebuild changes");
        check(OutlineGeometryModifier.gradientStopOf("gradient_8_pos") == 7 && OutlineGeometryModifier.gradientStopOf("gradient_1_r") == 0 && OutlineGeometryModifier.gradientStopOf("gradient_tx") == -1 && OutlineGeometryModifier.gradientStopOf("gradient_9_r") == 8 && OutlineGeometryModifier.gradientStopOf("gradient_16_pos") == 15 && OutlineGeometryModifier.gradientStopOf("gradient_17_r") == -1 && OutlineGeometryModifier.gradientStopOf("gradient_0_r") == -1 && OutlineGeometryModifier.gradientStopOf("gradient_1_x") == -1 && OutlineGeometryModifier.gradientStopOf("face_front_r") == -1 && OutlineGeometryModifier.gradientStopOf(null) == -1, "a track names the color it belongs to, and no other id does");

        /* The domain: numbers in range, the loop, the fade */
        OutlineGradient odd = OutlineGradient.of(List.of(
            new OutlineGradient.Stop(0xFF0000FF, 0.8F), new OutlineGradient.Stop(0xFFFF0000, Float.NaN), new OutlineGradient.Stop(0xFF00FF00, 5F)
        ), Float.NaN, 1F, 2F, 3F, 4F, 5F, 6F, 7F, 8F);

        check(odd.stops().size() == 3 && near(odd.stops().get(0).position(), 0F) && odd.stops().get(0).argb() == 0xFFFF0000 && odd.stops().get(1).argb() == 0xFF00FF00 && near(odd.stops().get(1).position(), 0F) && near(odd.stops().get(2).position(), 0.8F) && near(odd.tx(), 0F) && near(odd.pz(), 8F), "the positions wrap around 1 and are sorted, and a non-finite number of the transform is 0");
        check(OutlineGradient.of(null, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F).equals(OutlineGradient.DEFAULT) && OutlineGradient.of(List.of(new OutlineGradient.Stop(0xFFFFFFFF, 0F)), 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F).stops().size() == 2, "a gradient with fewer than two colors is the default one");

        List<OutlineGradient.Stop> many = new ArrayList<>();

        for (int i = 0; i < 20; i++)
        {
            many.add(new OutlineGradient.Stop(0xFFFFFFFF, i / 20F));
        }

        check(OutlineGradient.of(many, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F).stops().size() == OutlineGradient.MAX_STOPS, "a gradient has at most sixteen colors");

        OutlineGradient loop = OutlineGradient.of(List.of(new OutlineGradient.Stop(0xFFFF0000, 0F), new OutlineGradient.Stop(0xFF0000FF, 0.5F)), 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F);
        int middle = loop.colorAt(0.25F);
        int closing = loop.colorAt(0.75F);

        check(loop.colorAt(0F) == 0xFFFF0000 && loop.colorAt(0.5F) == 0xFF0000FF && loop.colorAt(1F) == 0xFFFF0000 && Math.abs(((middle >> 16) & 255) - 127) <= 1 && Math.abs((middle & 255) - 128) <= 1, "the color at a position blends its two neighbours");
        check(Math.abs(((closing >> 16) & 255) - 127) <= 1 && Math.abs((closing & 255) - 128) <= 1 && loop.colorAt(1.25F) == middle && loop.colorAt(-0.75F) == middle && loop.colorAt(2.5F) == loop.colorAt(0.5F), "the last color blends into the first, and the colors repeat in both directions");
        check(loop.withOpacity(0.5F).stops().get(0).argb() >>> 24 >= 127 && loop.withOpacity(0F).isVisible() == false && loop.isVisible() && OutlineGeometryStyle.of(0x00FFFFFF, 1F, OutlineGeometryColorMode.GRADIENT, null, 1F, 1F, false, 0F, 0F, true, true, 0F, true, null, 0.5F, null, true, 0F, 8F, loop).isVisible() && !OutlineGeometryStyle.of(0xFFFFFFFF, 1F, OutlineGeometryColorMode.GRADIENT, null, 1F, 1F, false, 0F, 0F, true, true, 0F, true, null, 0.5F, null, true, 0F, 8F, loop.withOpacity(0F)).isVisible(), "a gradient fades with the form and is visible while some color is, whatever the main color");

        /* Variables rules reach the main color and the width of the modifier, and only of that modifier */
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        ModifierOverrides rules = new ModifierOverrides();
        OutlineGeometryModifier ruled = new OutlineGeometryModifier();
        OutlineGeometryModifier other = new OutlineGeometryModifier();

        maps.setEvaluationOverrides(rules);

        String ruledId = ruled.instanceId.get();

        rules.add(ruledId, "width", OverrideOp.SET, 6D);
        rules.add(ruledId, "color_r", OverrideOp.SET, 0D);

        OutlineGeometryStyle driven = ruled.style(ModifierKeyframeContext.FILM_REPLAY, maps, 0F);

        rules.add(ruledId, "face_back_b", OverrideOp.SET, 0D);
        rules.add(ruledId, "rainbow_phase", OverrideOp.SET, 0.5D);
        rules.add(ruledId, "rainbow_gradient", OverrideOp.SET, 1D);

        OutlineGeometryStyle drivenFaces = ruled.style(ModifierKeyframeContext.FILM_REPLAY, maps, 0F);

        check(near(driven.width(), 6F) && ((driven.color() >> 16) & 255) == 0, "a rule drives the width and a color channel of the modifier");
        check(near(drivenFaces.rainbowPhase(), 0.5F) && drivenFaces.rainbowGradient(), "a rule drives the phase and the gradient of the rainbow");
        check((drivenFaces.faces().get(OutlineFace.BACK) & 255) == 0 && (drivenFaces.faces().get(OutlineFace.FRONT) & 255) == 255 && (drivenFaces.faces().get(OutlineFace.BACK) >>> 24) == 255, "a rule drives one channel of one side and no other");
        ruled.colorMode.set(OutlineGeometryColorMode.GRADIENT.id);
        rules.add(ruledId, "gradient_2_pos", OverrideOp.SET, 0.25D);
        rules.add(ruledId, "gradient_2_r", OverrideOp.SET, 0D);

        OutlineGradient ruledGradient = ruled.style(ModifierKeyframeContext.FILM_REPLAY, maps, 0F).gradient();

        check(near(ruledGradient.stops().get(1).position(), 0.25F) && ((ruledGradient.stops().get(1).argb() >> 16) & 255) == 0 && ((ruledGradient.stops().get(0).argb() >> 16) & 255) == 0 && ((OutlineGradient.DEFAULT_COLORS[1] >> 16) & 255) == 255, "a rule drives one channel and the position of one color of the gradient");
        check(other.style(ModifierKeyframeContext.FILM_REPLAY, maps, 0F).equals(OutlineGeometryStyle.DEFAULT), "a rule on one modifier does not touch another");

        /* The outline goes from the form to every cube at once between two keys, and fades only when the first one is told to interpolate */
        OutlineGeometryModifier cubes = new OutlineGeometryModifier();
        ModifierKeyframeMaps cubeMaps = new ModifierKeyframeMaps("modifier_keyframes");
        KeyframeChannel<Float> cubeKeys = (KeyframeChannel<Float>) cubeMaps.getOrCreate(ModifierKeyframePaths.path(cubes.instanceId.get(), OutlineGeometryModifier.PER_CUBE), KeyframeFactories.FLOAT);

        cubeKeys.insert(0F, 0F);
        cubeKeys.insert(10F, 1F);

        check(cubes.style(ModifierKeyframeContext.FILM_REPLAY, cubeMaps, 5F).perCube() == 0F && cubes.style(ModifierKeyframeContext.FILM_REPLAY, cubeMaps, 10F).perCube() == 1F, "the keys of the outline around every cube hold");
        cubeKeys.getKeyframes().get(0).getInterpolation().setInterp(Interpolations.LINEAR);
        check(near(cubes.style(ModifierKeyframeContext.FILM_REPLAY, cubeMaps, 5F).perCube(), 0.5F), "a key that interpolates fades the inner lines");
        check(OutlineGeometryStyle.DEFAULT.withPerCube(0.999F).perCube() == 1F && OutlineGeometryStyle.DEFAULT.withPerCube(0.001F) == OutlineGeometryStyle.DEFAULT, "a value that is almost one of the two ends is that end");

        OutlineGeometryTable mixed = new OutlineGeometryTable();

        mixed.contribute(OutlineGeometryStyle.DEFAULT, null, true);
        mixed.contribute(OutlineGeometryStyle.DEFAULT.withPerCube(1F), null, true);

        OutlineGeometryTable onlyCubes = mixed.onlyStyles((shown) -> shown.perCube() > 0F);

        check(onlyCubes.formLayers().size() == 1 && near(onlyCubes.formLayers().get(0).inflate(), 1F) && mixed.onlyStyles((shown) -> shown.width() > 5F) == null, "the shells that are left out still count in the distance of the others");
        check(!mixed.aroundForm().hasStyle((shown) -> shown.perCube() > 0F) && mixed.aroundForm().formLayers().size() == 2, "a draw that cannot show the outline of the cubes gets the same shells around the form");

        /* What a modifier contributes by scope, for the form being drawn and for the one it is nested in */
        ModifierEnv env = new ModifierEnv(0F, ModifierKeyframeContext.FORM_DEFAULTS, null, InstanceContext.ROOT);
        OutlineGeometryModifier byForm = new OutlineGeometryModifier();
        OutlineGeometryTable owned = new OutlineGeometryTable();
        OutlineGeometryTable nested = new OutlineGeometryTable();

        byForm.contributeOutlineGeometry(new OutlineGeometryTarget(null, owned, ""), env);
        byForm.contributeOutlineGeometry(new OutlineGeometryTarget(null, nested, "bp/3/"), env);

        check(owned.hasForm() && owned.layersOf("limb/head").size() == 1 && nested.hasForm(), "a form scope modifier outlines its own form and, by default, what hangs from it");
        byForm.targetFilter.includeBodyParts.set(false);
        OutlineGeometryTable excluded = new OutlineGeometryTable();
        byForm.contributeOutlineGeometry(new OutlineGeometryTarget(null, excluded, "bp/3/"), env);
        check(excluded.isEmpty(), "without Include body parts, what hangs from the form follows the group of the owner");
        byForm.targetFilter.includeBodyParts.set(true);

        OutlineGeometryModifier byLimb = new OutlineGeometryModifier();
        OutlineGeometryTable limbs = new OutlineGeometryTable();
        OutlineGeometryTable inside = new OutlineGeometryTable();

        byLimb.targetFilter.scope.set(ModifierScope.LIMB.id);
        byLimb.targetFilter.targets.set(new HashSet<>(List.of("limb/head", "bp/3/limb/arm", "bp/3/bp/5/limb/hand")));
        byLimb.contributeOutlineGeometry(new OutlineGeometryTarget(null, limbs, ""), env);
        byLimb.contributeOutlineGeometry(new OutlineGeometryTarget(null, inside, "bp/3/"), env);

        check(limbs.limbs().equals(Set.of("limb/head")) && !limbs.hasForm(), "a limb scope modifier reaches the limbs of the form it is asked for");
        check(inside.limbs().equals(Set.of("limb/arm")), "in a nested form only its own limbs count, relative to the form, not the ones of the forms below it");
        check(limbs.layersOf(LimbTarget.boneId("head")).size() == 1 && limbs.layersOf(LimbTarget.boneId("torso")).isEmpty(), "the id of a group of the model finds the layers of its limb, and a limb that nothing names has none");

        byLimb.targetFilter.targets.set(new HashSet<>(List.of("self")));

        OutlineGeometryTable whole = new OutlineGeometryTable();

        byLimb.contributeOutlineGeometry(new OutlineGeometryTarget(null, whole, ""), env);

        check(whole.hasForm(), "the base transform of a form (self) outlines the whole form");

        /* Several modifiers: a form one under a limb one nests the limb over the form, and the order of the stack is the order of the nesting */
        OutlineGeometryModifier first = new OutlineGeometryModifier();
        OutlineGeometryModifier second = new OutlineGeometryModifier();
        OutlineGeometryTable stacked = new OutlineGeometryTable();

        first.width.set(1F);
        second.width.set(2F);
        second.targetFilter.scope.set(ModifierScope.LIMB.id);
        second.targetFilter.targets.set(new HashSet<>(List.of("limb/arm")));
        first.contributeOutlineGeometry(new OutlineGeometryTarget(null, stacked, ""), env);
        second.contributeOutlineGeometry(new OutlineGeometryTarget(null, stacked, ""), env);

        List<OutlineGeometryLayer> armLayers = stacked.layersOf(LimbTarget.boneId("arm"));

        check(armLayers.size() == 2 && near(armLayers.get(0).inflate(), 1F) && near(armLayers.get(1).inflate(), 3F) && stacked.layersOf(LimbTarget.boneId("leg")).size() == 1, "the layers of a limb nest in the order of the stack, and the other limbs only have the one of the form");

        byForm.muted.set(true);

        OutlineGeometryTable muted = new OutlineGeometryTable();

        byForm.contributeOutlineGeometry(new OutlineGeometryTarget(null, muted, ""), env);

        check(muted.isEmpty(), "a muted modifier contributes nothing");

        /* The clock of the rainbow is the one of the modifier, in ticks, and only the Rainbow mode carries it */
        OutlineGeometryStyle moving = OutlineGeometryStyle.of(0xFFFFFFFF, 1F, OutlineGeometryColorMode.RAINBOW, null, 1F, 1F, false, 0F, 0F, true, true, 40F);

        check(moving.tick() == 40F && moving.withOpacity(0.5F).tick() == 40F && !moving.equals(OutlineGeometryStyle.of(0xFFFFFFFF, 1F, OutlineGeometryColorMode.RAINBOW, null, 1F, 1F, false, 0F, 0F, true, true, 0F)), "a style in the Rainbow mode carries the tick of the modifier, and keeps it when it fades");
        check(OutlineGeometryStyle.of(0xFFFFFFFF, 0.5F, OutlineGeometryColorMode.SOLID, null, 1F, 1F, false, 0F, 0F, false, true, 40F).equals(OutlineGeometryStyle.DEFAULT) && OutlineGeometryStyle.of(0xFFFFFFFF, 1F, OutlineGeometryColorMode.RAINBOW, null, 1F, 1F, false, 0F, 0F, true, true, Float.NaN).tick() == 0F, "outside the Rainbow mode the tick is 0, so two styles that look the same are equal, and a non-finite tick is 0");

        OutlineGeometryStyle wall = OutlineGeometryStyle.of(0xFFFFFFFF, 1F, OutlineGeometryColorMode.RAINBOW, null, 1F, 1F, false, 0F, 0F, true, true, 40F, false);

        check(!wall.deterministic() && wall.tick() == 0F && OutlineGeometryStyle.DEFAULT.deterministic() && moving.deterministic() && wall.withOpacity(0.5F).deterministic() == false, "a rainbow on the wall clock carries no tick, the clock of the frame is the default, and fading keeps the choice");
        check(OutlineGeometryStyle.of(0xFFFFFFFF, 0.5F, OutlineGeometryColorMode.SOLID, null, 1F, 1F, false, 0F, 0F, false, true, 40F, false).equals(OutlineGeometryStyle.DEFAULT), "outside the Rainbow mode the choice of clock does not count, so two styles that look the same are equal");

        OutlineGeometryModifier timed = new OutlineGeometryModifier();

        timed.colorMode.set(OutlineGeometryColorMode.RAINBOW.id);

        check(timed.deterministic.get() && timed.style(ModifierKeyframeContext.FORM_DEFAULTS, null, 40F).deterministic(), "a new modifier runs its rainbow on the clock of the frame");

        timed.deterministic.set(false);

        check(!timed.style(ModifierKeyframeContext.FORM_DEFAULTS, null, 40F).deterministic() && timed.style(ModifierKeyframeContext.FORM_DEFAULTS, null, 40F).tick() == 0F, "with the option off the style is on the wall clock and carries no tick");

        timed.deterministic.set(true);

        check(timed.style(ModifierKeyframeContext.FORM_DEFAULTS, null, 40F).tick() == 40F && new OutlineGeometryModifier().style(ModifierKeyframeContext.FORM_DEFAULTS, null, 40F).tick() == 0F, "the style of a modifier takes the tick it is asked for, only in the Rainbow mode");

        /* The glow of a color modifier added to the outline: the intensities sum and the tint is their weighted average */
        OutlineGeometryStyle once = OutlineGeometryStyle.DEFAULT.withExtraGlow(1F, 6F, 0xFF0000);
        OutlineGeometryStyle twice = once.withExtraGlow(3F, 10F, 0x0000FF);

        check(near(once.glow(), 1F) && near(once.glowRadius(), 6F) && once.glowTint() == 0xFF0000 && near(twice.glow(), 4F) && near(twice.glowRadius(), 10F) && ((twice.glowTint() >> 16) & 255) == 64 && (twice.glowTint() & 255) == 191, "a glow added to the outline sums the intensity, takes the larger radius and averages the tint by intensity");
        check(OutlineGeometryStyle.DEFAULT.glowTint() == 0xFFFFFF && twice.withOpacity(0.5F).glowTint() == twice.glowTint(), "the tint of a plain outline is white, and fading keeps it");

        /* The rainbow over the model is a gradient of its six colors, repeated by the scale and run by the clock */
        OutlineGeometryStyle spread = OutlineGeometryStyle.of(0xFFFFFFFF, 1F, OutlineGeometryColorMode.RAINBOW, null, 2F, 3F, true, 0.25F, 0F, true, true, 0F);
        OutlineGradient rainbowGradient = spread.asGradient(4F);

        check(rainbowGradient != null && rainbowGradient.stops().size() == 6 && rainbowGradient.stops().get(0).argb() == 0xFFFF0000 && near(rainbowGradient.cycles(), 3F) && near(rainbowGradient.ty(), (4F * 2F * 0.25F - 0.25F) / 3F), "the rainbow over the model is a gradient of six colors that repeats by its scale and moves with the clock");
        check(OutlineGeometryStyle.DEFAULT.asGradient(0F) == null && OutlineGeometryStyle.of(0xFFFFFFFF, 1F, OutlineGeometryColorMode.RAINBOW, null, 1F, 1F, false, 0F, 0F, true, true).asGradient(0F) == null, "a plain rainbow has no gradient over the model");

        /* The scale of the gradient and the transform of the rainbow: keyed, kept, and the scale never reaches zero */
        OutlineGeometryModifier sm = new OutlineGeometryModifier();

        sm.colorMode.set(OutlineGeometryColorMode.GRADIENT.id);
        sm.gradientScale.set(0F);

        check(near(sm.gradientScale.get(), 0F) && near(OutlineGradient.of(null, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 500F).cycles(), 100F) && near(OutlineGradient.of(null, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F).cycles(), OutlineGradient.MIN_CYCLES) && near(OutlineGradient.of(null, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, Float.NaN).cycles(), 1F), "the scale of a gradient can be 0 (one color) and is limited to 100");

        sm.gradientScale.set(2.5F);

        check(near(sm.style(ModifierKeyframeContext.FORM_DEFAULTS, null, 0F).gradient().cycles(), 1.25F), "the scale of the gradient reaches the style as half cycles");

        OutlineGeometryModifier rm = new OutlineGeometryModifier();

        rm.colorMode.set(OutlineGeometryColorMode.RAINBOW.id);
        rm.rainbowGradient.set(true);
        rm.rainbowTransform(4).set(30F);
        rm.rainbowTransform(1).set(0.5F);

        OutlineGeometryStyle rainbowStyle = rm.style(ModifierKeyframeContext.FORM_DEFAULTS, null, 0F);
        OutlineGradient moved = rainbowStyle.asGradient(0F);

        check(moved != null && near(moved.ry(), 30F) && near(moved.ty(), 0.5F) && near(rainbowStyle.asGradient(4F).ty(), 0.5F + 4F * 0.25F), "the transform of the rainbow reaches the style and the clock moves it further");
        check(type.getAnimatableParams().contains("rainbow_ry") && type.getAnimatableParams().contains("gradient_scale"), "the transform of the rainbow and the scale of the gradient are keyed");

        /* Moving and removing the colors of the gradient: the stored values follow, and what is left free starts over */
        OutlineGeometryModifier rg = new OutlineGeometryModifier();

        rg.gradientCount.set(3);
        rg.setGradientColor(0, 0xFF111111);
        rg.setGradientColor(1, 0xFF222222);
        rg.setGradientColor(2, 0xFF333333);
        rg.gradientPart(1, 4).set(1.75F);
        rg.remapGradientStops(new int[] {1, 0, 2, 3, 4, 5, 6, 7}, 3);

        check(rg.getGradientColor(0) == 0xFF222222 && rg.getGradientColor(1) == 0xFF111111 && rg.getGradientColor(2) == 0xFF333333 && near(rg.gradientPart(0, 4).get(), 1.75F) && rg.gradientCount.get() == 3, "swapping two colors takes their settings along");

        rg.remapGradientStops(new int[] {0, 2, -1, 3, 4, 5, 6, 7}, 2);

        check(rg.getGradientColor(1) == 0xFF333333 && rg.gradientCount.get() == 2 && rg.getGradientColor(2) == (0xFF000000 | OutlineGradient.DEFAULT_COLORS[2] & 0xFFFFFF) && near(rg.gradientPart(2, 4).get(), OutlineGradient.DEFAULT_POSITIONS[2]), "removing a color moves the ones below up and the free place starts from its defaults");
        check(near(OutlineGeometryModifier.gradientDefault(1, 0), 1F) && near(OutlineGeometryModifier.gradientDefault(1, 1), 0F) && near(OutlineGeometryModifier.gradientDefault(0, 2), 1F) && near(OutlineGeometryModifier.gradientDefault(3, 3), 1F), "the defaults of a color are its channels and position");

        check(near(OutlineGradient.of(List.of(new OutlineGradient.Stop(0xFFFFFFFF, 1F), new OutlineGradient.Stop(0xFF000000, 0F)), 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F).stops().get(1).position(), 1F) && near(OutlineGradient.of(List.of(new OutlineGradient.Stop(0xFFFFFFFF, 1.25F), new OutlineGradient.Stop(0xFF000000, -0.25F)), 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F).stops().get(0).position(), 0.25F), "a position of 1 stays at the end of the cycle (the gradient from 0 to 1 does not collapse), and the ones beyond wrap");

        if (failures > 0)
        {
            System.exit(1);
        }

        System.out.println("OutlineGeometryCheck OK");
    }
}
