import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.effects.color.mask.ColorMaskEvaluator;
import mchorse.bbs_mod.effects.color.mask.SpatialColorMask;
import mchorse.bbs_mod.modifiers.color.ColorAlphaModifier;
import mchorse.bbs_mod.modifiers.color.ColorGlowModifier;
import mchorse.bbs_mod.modifiers.color.ColorGradeModifier;
import mchorse.bbs_mod.modifiers.color.ColorLimitOverflow;
import mchorse.bbs_mod.modifiers.color.ColorLimits;
import mchorse.bbs_mod.modifiers.color.ColorMaskModifier;
import mchorse.bbs_mod.modifiers.color.ColorMaskModifierType;
import mchorse.bbs_mod.modifiers.color.ColorModifier;
import mchorse.bbs_mod.modifiers.color.ColorPaintModifier;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.ColorStepMath;
import mchorse.bbs_mod.modifiers.color.ColorTable;
import mchorse.bbs_mod.modifiers.color.ColorTexturePasses;
import mchorse.bbs_mod.modifiers.color.ColorTintModifier;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskComposer;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskLayer;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskOp;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskShape;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskSpace;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskVolume;
import mchorse.bbs_mod.modifiers.effects.ColorTarget;
import mchorse.bbs_mod.modifiers.effects.IColorModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.interaction.InstancePickState;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.modifiers.registry.BuiltInModifierTypes;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.runtime.ModifierGate;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Checks the colour modifiers' domain: the mask volumes (parity with the saved color masks in MODEL space, the form-relative
 * FORM space, the triangle, softness, the empty and invalid cases), the composition of several masks, and that the six
 * types are registered, neutral by default and survive a save and a load.
 */
public class ColorModifiersCheck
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

    private static boolean near(float a, float b)
    {
        return Math.abs(a - b) < 1.0E-5F;
    }

    private static ColorMaskVolume model(ColorMaskShape shape, double px, double py, double pz, double sx, double sy, double sz)
    {
        return new ColorMaskVolume(shape, ColorMaskSpace.MODEL, px, py, pz, 0D, 0D, 0D, sx, sy, sz, 0F, false);
    }

    private static ColorMaskLayer layer(ColorMaskVolume volume, ColorMaskOp op, boolean invert, float strength)
    {
        return new ColorMaskLayer(volume, op, invert, strength);
    }

    /** The colour of a form with some modifiers, as the shader leaves it (the check of the GPU runs the same maths). */
    private static float[] colorOf(ColorPassPlan plan)
    {
        float[] rgb = {0.8F, 0.4F, 0.2F};

        for (ColorPassPlan.Step step : plan.shaderSteps().steps())
        {
            ColorStepMath.apply(step, 1F, rgb);
        }

        return rgb;
    }

    private static List<ColorPassPlan.Kind> kindsOf(ColorPassPlan plan)
    {
        return plan.steps().stream().map(ColorPassPlan.Step::kind).toList();
    }

    /** Tints, paints and grades run in the order of the stack, whatever their kind; what the shader does not run comes after them. */
    private static void checkStackOrder(ModifierEnv env)
    {
        ColorTintModifier tint = new ColorTintModifier();
        ColorPaintModifier paint = new ColorPaintModifier();
        ColorGradeModifier grade = new ColorGradeModifier();
        ColorGlowModifier glow = new ColorGlowModifier();
        ColorAlphaModifier alpha = new ColorAlphaModifier();
        ColorPaintModifier luminous = new ColorPaintModifier();

        tint.colorR.set(0.2F);
        paint.intensity.set(0.5F);
        paint.colorG.set(0F);
        grade.brightness.set(0.3F);
        grade.saturation.set(0.5F);
        glow.intensity.set(1F);
        alpha.alpha.set(0.5F);
        luminous.luminous.set(true);
        luminous.intensity.set(1F);

        List<List<ColorModifier>> orders = List.of(
            List.of(tint, paint, grade), List.of(tint, grade, paint), List.of(paint, tint, grade),
            List.of(paint, grade, tint), List.of(grade, tint, paint), List.of(grade, paint, tint)
        );
        List<float[]> colors = new ArrayList<>();

        for (List<ColorModifier> order : orders)
        {
            ColorTable table = new ColorTable();

            /* What the shader does not run is above everything, and it does not take the place of an effect */
            alpha.contributeColor(new ColorTarget(null, table, ""), env);
            luminous.contributeColor(new ColorTarget(null, table, ""), env);
            glow.contributeColor(new ColorTarget(null, table, ""), env);
            order.forEach((modifier) -> ((IColorModifier) modifier).contributeColor(new ColorTarget(null, table, ""), env));

            List<ColorPassPlan.Kind> expected = new ArrayList<>(order.stream().map(ColorModifier::shaderKind).toList());

            expected.addAll(List.of(ColorPassPlan.Kind.GLOW, ColorPassPlan.Kind.LUMINOUS, ColorPassPlan.Kind.ALPHA));
            check(kindsOf(table.plan()).equals(expected), "the plan follows the stack: " + expected);
            check(kindsOf(table.plan().forLimb(null).shaderSteps()).equals(expected.subList(0, 3)), "a limb and the shader keep that order");
            colors.add(colorOf(table.plan()));

            /* A program that cannot take the effects paints and grades the whole texture: in one pass only when the paint comes first */
            List<ColorEffects> passes = ColorTexturePasses.of(table.plan());
            boolean paintFirst = order.indexOf(paint) < order.indexOf(grade);

            check(passes.size() == (paintFirst ? 1 : 2), "a grade above a paint takes two passes of the texture, a paint above a grade one");
            check(passes.get(0).brightness() == 0.3F && passes.get(0).paint().intensity() == (paintFirst ? 0.5F : 0F), "the first pass has what comes first");
            check(paintFirst || passes.get(1).paint().intensity() == 0.5F && passes.get(1).brightness() == 0F && passes.get(1).saturation() == 1F, "the second pass only paints");
        }

        for (int i = 0; i < colors.size(); i++)
        {
            for (int j = i + 1; j < colors.size(); j++)
            {
                check(!Arrays.equals(colors.get(i), colors.get(j)), "another order gives another colour: " + i + " and " + j);
            }
        }

        ColorTable onlyTint = new ColorTable();

        tint.contributeColor(new ColorTarget(null, onlyTint, ""), env);
        check(ColorTexturePasses.of(onlyTint.plan()).isEmpty() && ColorTexturePasses.of(ColorPassPlan.EMPTY).isEmpty(), "with no paint and no grade the texture is not touched");
    }

    public static void main(String[] args)
    {
        Random random = new Random(7L);

        /* Parity with the saved masks, in MODEL space */
        int mismatches = 0;

        for (int i = 0; i < 400; i++)
        {
            SpatialColorMask.Shape oldShape = random.nextBoolean() ? SpatialColorMask.Shape.BOX : SpatialColorMask.Shape.ELLIPSOID;
            ColorMaskShape shape = oldShape == SpatialColorMask.Shape.BOX ? ColorMaskShape.BOX : ColorMaskShape.ELLIPSOID;
            float softness = random.nextBoolean() ? 0F : random.nextFloat();
            SpatialColorMask.Vector position = new SpatialColorMask.Vector(random.nextFloat() * 2F - 1F, random.nextFloat() * 2F, random.nextFloat() * 2F - 1F);
            SpatialColorMask.Vector rotation = new SpatialColorMask.Vector(random.nextFloat() * 360F, random.nextFloat() * 360F, random.nextFloat() * 360F);
            float side = 0.2F + random.nextFloat() * 1.8F;
            /* The old softness was relative to each half size; the new one is a width, so only a cube compares */
            SpatialColorMask.Vector size = softness == 0F
                ? new SpatialColorMask.Vector(0.2F + random.nextFloat() * 2F, 0.2F + random.nextFloat() * 2F, 0.2F + random.nextFloat() * 2F)
                : new SpatialColorMask.Vector(side, side, side);
            SpatialColorMask old = new SpatialColorMask(true, oldShape, position, rotation, size, softness);
            ColorMaskVolume volume = new ColorMaskVolume(shape, ColorMaskSpace.MODEL, position.x(), position.y(), position.z(),
                rotation.x(), rotation.y(), rotation.z(), size.x(), size.y(), size.z(), softness * Math.min(size.x(), Math.min(size.y(), size.z())) / 2F, false);

            for (int j = 0; j < 20; j++)
            {
                double x = random.nextDouble() * 4D - 2D;
                double y = random.nextDouble() * 4D - 1D;
                double z = random.nextDouble() * 4D - 2D;

                if (!near(ColorMaskEvaluator.weight(old, x, y, z), volume.weight(x, y, z, null)))
                {
                    mismatches++;
                }
            }
        }

        check(mismatches == 0, "a MODEL volume gives the weights of the saved mask it comes from (" + mismatches + " differences)");

        /* FORM space: relative to the bounds of the form */
        ColorBounds bounds = new ColorBounds(-0.3D, 0D, -0.3D, 0.3D, 1.8D, 0.3D);
        ColorMaskVolume whole = ColorMaskVolume.WHOLE_FORM;

        check(near(whole.weight(0D, 0.9D, 0D, bounds), 1F), "the whole-form box covers the centre");
        check(near(whole.weight(0.29D, 0.05D, -0.29D, bounds), 1F) && near(whole.weight(-0.29D, 1.75D, 0.29D, bounds), 1F), "the whole-form box covers the corners of the bounds");
        check(near(whole.weight(0D, 0.9D, bounds.maxZ(), bounds), 1F) && near(whole.weight(bounds.minX(), 0.9D, 0D, bounds), 1F), "a surface lying exactly on the bounds is inside the whole-form box (no noise at the faces that define the bounds)");
        check(near(whole.weight(0D, 1.9D, 0D, bounds), 0F) && near(whole.weight(0.4D, 0.9D, 0D, bounds), 0F), "the whole-form box ends at the bounds");
        check(near(whole.weight(0D, 0.5D, 0D, null), 1F) && near(whole.weight(0D, 1.2D, 0D, null), 0F), "a form without bounds counts as the unit box");

        ColorMaskVolume lower = new ColorMaskVolume(ColorMaskShape.BOX, ColorMaskSpace.FORM, 0D, 0D, 0D, 0D, 0D, 0D, 1D, 0.5D, 1D, 0F, true);

        check(near(lower.weight(0D, 0.05D, 0D, bounds), 1F) && near(lower.weight(0D, 0.85D, 0D, bounds), 1F) && near(lower.weight(0D, 1.0D, 0D, bounds), 0F), "anchored to the bottom, the volume stands on the bottom of the bounds");

        ColorMaskVolume shifted = new ColorMaskVolume(ColorMaskShape.BOX, ColorMaskSpace.FORM, 0.5D, 0D, 0D, 0D, 0D, 0D, 0.5D, 1D, 1D, 0F, false);

        check(near(shifted.weight(0.2D, 0.9D, 0D, bounds), 1F) && near(shifted.weight(-0.2D, 0.9D, 0D, bounds), 0F), "a position in FORM space moves by fractions of the bounds");

        /* Shapes */
        ColorMaskVolume triangle = model(ColorMaskShape.TRIANGLE, 0D, 0D, 0D, 2D, 2D, 2D);

        check(near(triangle.weight(0D, 0.9D, 0D, null), 1F), "triangle: near the apex");
        check(near(triangle.weight(0.9D, 0.9D, 0D, null), 0F), "triangle: outside the side near the apex");
        check(near(triangle.weight(0.9D, -0.9D, 0D, null), 1F), "triangle: a corner of the base");
        check(near(triangle.weight(0D, -1.1D, 0D, null), 0F), "triangle: below the base");
        check(near(triangle.weight(0D, 0D, 1.1D, null), 0F), "triangle: past the thickness");

        ColorMaskVolume ellipsoid = model(ColorMaskShape.ELLIPSOID, 0D, 0D, 0D, 2D, 2D, 2D);

        check(near(ellipsoid.weight(0.9D, 0.9D, 0D, null), 0F) && near(ellipsoid.weight(0.6D, 0.6D, 0D, null), 1F), "ellipsoid: the corner of the box is outside");

        /* Softness is an inward fraction of the normalized radius */
        ColorMaskVolume soft = new ColorMaskVolume(ColorMaskShape.BOX, ColorMaskSpace.MODEL, 0D, 0D, 0D, 0D, 0D, 0D, 2D, 2D, 2D, 0.5F, false);

        ColorMaskVolume softSmall = new ColorMaskVolume(ColorMaskShape.BOX, ColorMaskSpace.MODEL, 0D, 0D, 0D, 0D, 0D, 0D, 2D, 2D, 2D, 0.5F, false);
        ColorMaskVolume softBig = new ColorMaskVolume(ColorMaskShape.BOX, ColorMaskSpace.MODEL, 0D, 0D, 0D, 0D, 0D, 0D, 20D, 20D, 20D, 0.5F, false);
        check(near(softSmall.weight(0.75D, 0D, 0D, null), softBig.weight(9.75D, 0D, 0D, null)), "softness: the fade is the same width in blocks at any size");
        ColorMaskVolume shortSide = new ColorMaskVolume(ColorMaskShape.BOX, ColorMaskSpace.MODEL, 0D, 0D, 0D, 0D, 0D, 0D, 2D, 20D, 20D, 0.5F, false);

        check(near(shortSide.weight(0.75D, 0D, 0D, null), softSmall.weight(0.75D, 0D, 0D, null)) && near(shortSide.weight(0D, 9.75D, 0D, null), softSmall.weight(0.75D, 0D, 0D, null)), "softness: the fade is as wide on a short side as on a long one");
        check(near(softBig.weight(8.9D, 0D, 0D, null), 1F) && near(softBig.weight(10D, 0D, 0D, null), 0F), "softness: a big volume keeps its hard zone");
        ColorBounds flatText = new ColorBounds(-1D, -0.2D, -0.01D, 1D, 0.2D, 0.01D);
        ColorMaskVolume flatSoft = new ColorMaskVolume(ColorMaskShape.BOX, ColorMaskSpace.FORM, 0D, 0D, 0D, 0D, 0D, 0D, 1D, 1D, 1D, 0.1F, false);
        check(near(flatSoft.weight(0D, 0D, 0D, flatText), 1F) && near(flatSoft.weight(0.5D, 0D, 0D, flatText), 1F), "softness: a flat form (a label) is not faded through its sliver of depth");
        check(flatSoft.weight(0.99D, 0D, 0D, flatText) < 1F, "softness: a flat form still fades at its edges");
        check(near(soft.weight(0D, 0D, 0D, null), 1F), "softness: full at the centre");
        check(near(soft.weight(0.75D, 0D, 0D, null), 0.5F), "softness: half way through the soft zone");
        check(near(soft.weight(1D, 0D, 0D, null), 0F) && near(soft.weight(0.4D, 0D, 0D, null), 1F), "softness: nothing at the edge, full inside the hard zone");

        /* Empty and invalid */
        check(near(model(ColorMaskShape.BOX, 0D, 0D, 0D, 0D, 1D, 1D).weight(0D, 0D, 0D, null), 0F), "a volume with no size affects nothing");
        check(near(whole.weight(Double.NaN, 0D, 0D, bounds), 0F), "a point that is not finite is outside");
        check(near(model(ColorMaskShape.BOX, 0D, 0D, 0D, -2D, 2D, 2D).weight(0D, 0D, 0D, null), 1F), "a negative size counts as its absolute value");
        check(new ColorMaskVolume(null, null, 0D, 0D, 0D, 0D, 0D, 0D, 1D, 1D, 1D, Float.NaN, false).softness() == 0F, "an invalid softness is a hard edge");

        /* Composition */
        ColorMaskVolume left = model(ColorMaskShape.BOX, -1D, 0D, 0D, 1D, 1D, 1D);
        ColorMaskVolume right = model(ColorMaskShape.BOX, 1D, 0D, 0D, 1D, 1D, 1D);
        ColorMaskVolume bigLeft = model(ColorMaskShape.BOX, -0.5D, 0D, 0D, 3D, 1D, 1D);

        check(near(ColorMaskComposer.weight(List.of(), 5D, 5D, 5D, null), 1F) && near(ColorMaskComposer.weight(null, 5D, 5D, 5D, null), 1F), "no masks: everywhere");
        check(near(ColorMaskComposer.weight(List.of(layer(left, ColorMaskOp.UNION, false, 1F)), -1D, 0D, 0D, null), 1F)
            && near(ColorMaskComposer.weight(List.of(layer(left, ColorMaskOp.UNION, false, 1F)), 1D, 0D, 0D, null), 0F), "one mask");

        List<ColorMaskLayer> union = List.of(layer(left, ColorMaskOp.UNION, false, 1F), layer(right, ColorMaskOp.UNION, false, 1F));

        check(near(ColorMaskComposer.weight(union, -1D, 0D, 0D, null), 1F) && near(ColorMaskComposer.weight(union, 1D, 0D, 0D, null), 1F)
            && near(ColorMaskComposer.weight(union, 0D, 0D, 0D, null), 0F), "union of two separate boxes");

        List<ColorMaskLayer> intersect = List.of(layer(bigLeft, ColorMaskOp.UNION, false, 1F), layer(right, ColorMaskOp.INTERSECT, false, 1F));

        check(near(ColorMaskComposer.weight(intersect, 0.8D, 0D, 0D, null), 1F) && near(ColorMaskComposer.weight(intersect, -1D, 0D, 0D, null), 0F), "intersection of two overlapping boxes");

        List<ColorMaskLayer> subtract = List.of(layer(bigLeft, ColorMaskOp.UNION, false, 1F), layer(right, ColorMaskOp.SUBTRACT, false, 1F));

        check(near(ColorMaskComposer.weight(subtract, 0.8D, 0D, 0D, null), 0F) && near(ColorMaskComposer.weight(subtract, -1D, 0D, 0D, null), 1F), "subtraction");
        check(near(ColorMaskComposer.weight(List.of(layer(left, ColorMaskOp.SUBTRACT, false, 1F)), -1D, 0D, 0D, null), 1F), "the operation of the first mask does not matter");
        check(near(ColorMaskComposer.weight(List.of(layer(left, ColorMaskOp.UNION, true, 1F)), -1D, 0D, 0D, null), 0F)
            && near(ColorMaskComposer.weight(List.of(layer(left, ColorMaskOp.UNION, true, 1F)), 3D, 0D, 0D, null), 1F), "invert");
        check(near(ColorMaskComposer.weight(List.of(layer(left, ColorMaskOp.UNION, false, 0.4F)), -1D, 0D, 0D, null), 0.4F), "strength");
        check(near(ColorMaskComposer.weight(List.of(layer(left, ColorMaskOp.UNION, true, 0.5F)), 3D, 0D, 0D, null), 0.5F), "strength after invert");

        ColorMaskLayer far = layer(model(ColorMaskShape.BOX, 10D, 0D, 0D, 1D, 1D, 1D), ColorMaskOp.UNION, false, 1F);
        ColorMaskLayer here = layer(model(ColorMaskShape.BOX, 0D, 0D, 0D, 1D, 1D, 1D), ColorMaskOp.UNION, false, 1F);

        check(near(ColorMaskComposer.weight(List.of(far, far, far, far, here), 0D, 0D, 0D, null), 1F), "the composer evaluates every mask it is given (the limit is the planner's)");

        /* Enum ids */
        check(ColorMaskShape.fromId("nope") == ColorMaskShape.BOX && ColorMaskSpace.fromId("nope") == ColorMaskSpace.FORM && ColorMaskOp.fromId("nope") == ColorMaskOp.UNION, "unknown ids fall back");
        check(ColorMaskShape.fromId("triangle") == ColorMaskShape.TRIANGLE && ColorMaskSpace.fromId("model") == ColorMaskSpace.MODEL && ColorMaskOp.fromId("subtract") == ColorMaskOp.SUBTRACT, "known ids");

        /* The modifiers */
        BuiltInModifierTypes.register(ModifierRegistry.INSTANCE);

        for (String id : List.of("color_grade", "color_tint", "color_paint", "color_glow", "color_alpha", "color_mask"))
        {
            IModifierType type = ModifierRegistry.INSTANCE.get(Link.bbs(id));

            check(type != null, id + ": registered");

            if (type == null)
            {
                continue;
            }

            Modifier created = type.create();

            check(created != null && type.getId().equals(created.getType()), id + ": create returns its own type");
            check(type.getSupportedScopes().contains(ModifierScope.FORM), id + ": supports the Form scope");
            check(type.getSupportedScopes().contains(ModifierScope.LIMB), id + ": supports the Limb scope (the mask too, since it picks the limbs it covers)");

            Modifier copy = type.create();

            copy.fromData(created.toData());

            check(created.toData().toString().equals(copy.toData().toString()), id + ": a save and a load keep every value");
        }

        ColorMaskModifier mask = new ColorMaskModifierType().create() instanceof ColorMaskModifier m ? m : null;

        check(mask != null && mask.volume().equals(ColorMaskVolume.WHOLE_FORM), "a new mask covers the whole form");
        check(mask != null && mask.layer().op() == ColorMaskOp.UNION && mask.layer().strength() == 1F && !mask.layer().invert(), "a new mask is a plain union at full strength");

        if (mask != null)
        {
            mask.shape.set("triangle");
            mask.space.set("model");
            mask.positionY.set(0.5F);
            mask.sizeX.set(2F);
            mask.anchorBottom.set(true);
            mask.op.set("subtract");
            mask.invert.set(true);
            mask.strength.set(0.25F);
            mask.colorTargets.set(Set.of("a", "b"));

            ColorMaskModifier loaded = new ColorMaskModifier();

            loaded.fromData(mask.toData());

            check(loaded.volume().equals(mask.volume()) && loaded.volume().shape() == ColorMaskShape.TRIANGLE && loaded.volume().anchorBottom(), "the stored mask values survive a load");
            check(loaded.layer().op() == ColorMaskOp.SUBTRACT && loaded.layer().invert() && loaded.layer().strength() == 0.25F, "the stored operation survives a load");
            check(loaded.colorTargets.get().equals(Set.of("a", "b")), "the target list survives a load");
            check(loaded.layer().texture() == null && !loaded.layer().usesTexture(), "a mask has no image until one is picked");

            mask.shape.set("texture");
            mask.texture.set(Link.create("bbs:textures/heart.png"));

            ColorMaskModifier pictured = new ColorMaskModifier();

            pictured.fromData(mask.toData());

            check(pictured.layer().volume().shape() == ColorMaskShape.TEXTURE && pictured.layer().usesTexture(), "the Texture shape and its image survive a load");
            check(pictured.layer().texture().equals(Link.create("bbs:textures/heart.png")), "the image is the one that was picked");
            check(ColorMaskShape.fromId("texture") == ColorMaskShape.TEXTURE && ColorMaskShape.TEXTURE.ordinal() == 3, "the Texture shape is the fourth one, as the shader reads it");
            check(near(pictured.layer().volume().weight(0D, 0D, 0D, null), 1F) || pictured.layer().volume().space() != ColorMaskSpace.FORM, "the volume of a Texture mask is its box");

            /* The keyed image: a track of links, with the frame suffix advancing between two keys */
            pictured.instanceId.set("pic");

            ModifierKeyframeMaps frames = new ModifierKeyframeMaps("modifier_keyframes");
            KeyframeChannel<Link> track = (KeyframeChannel<Link>) frames.getOrCreate(
                ModifierKeyframePaths.path("pic", "texture"),
                KeyframeFactories.LINK
            );

            track.insert(0F, Link.create("bbs:anim/frame_1.png"));
            track.insert(10F, Link.create("bbs:anim/frame_5.png"));

            ModifierEnv start = new ModifierEnv(0F, ModifierKeyframeContext.FILM_REPLAY, frames, InstanceContext.ROOT);
            ModifierEnv end = new ModifierEnv(10F, ModifierKeyframeContext.FILM_REPLAY, frames, InstanceContext.ROOT);
            ModifierEnv defaults = new ModifierEnv(10F, ModifierKeyframeContext.FORM_DEFAULTS, frames, InstanceContext.ROOT);

            check(ModifierParamResolver.resolveLink(start.keyContext(), frames, "pic", "texture", 0F, null).path.endsWith("frame_1.png"), "a keyed image gives the first key at its tick");
            check(ModifierParamResolver.resolveLink(end.keyContext(), frames, "pic", "texture", 10F, null).path.endsWith("frame_5.png"), "a keyed image gives the last key at its tick");
            check(ModifierParamResolver.resolveLink(end.keyContext(), frames, "pic", "texture", 5F, null).path.matches(".*frame_[2-4]\\.png"), "between two keys the frame of the suffix advances");
            check(ModifierParamResolver.resolveLink(defaults.keyContext(), frames, "pic", "texture", 10F, pictured.texture.get()).equals(pictured.texture.get()), "form defaults ignore the track");
            check(ModifierParamResolver.resolveLink(start.keyContext(), null, "pic", "texture", 0F, pictured.texture.get()).equals(pictured.texture.get()), "no maps gives the stored image");
            check(new ColorMaskModifierType().getAnimatableParams().contains("texture") && !new ColorMaskModifierType().getExposedVariables().stream().anyMatch((v) -> v.id().equals("texture")), "the image is a keyed parameter but not a variable");
        }

        ColorPaintModifier paint = new ColorPaintModifier();

        check(paint.intensity.get() == 0F && paint.colorR.get() == 1F && !paint.luminous.get(), "a new paint does nothing");

        /* The plan: the effects in stack order, each with the masks that point at it */
        ModifierEnv env = new ModifierEnv(0F, ModifierKeyframeContext.FORM_DEFAULTS, null, InstanceContext.ROOT);
        ColorGradeModifier grade = new ColorGradeModifier();
        ColorTintModifier tint = new ColorTintModifier();
        ColorMaskModifier box = new ColorMaskModifier();
        ColorMaskModifier ball = new ColorMaskModifier();

        grade.instanceId.set("g");
        tint.instanceId.set("t");
        box.instanceId.set("mb");
        ball.instanceId.set("mc");
        grade.brightness.set(0.3F);
        tint.colorR.set(0.5F);
        tint.mode.set("add");
        box.colorTargets.set(Set.of("t", "g"));
        ball.colorTargets.set(Set.of("g"));
        ball.shape.set("ellipsoid");
        ball.op.set("intersect");

        ColorTable table = new ColorTable();
        ColorTarget target = new ColorTarget(null, table, "");

        tint.contributeColor(target, env);
        grade.contributeColor(target, env);
        box.contributeColor(target, env);
        ball.contributeColor(target, env);

        ColorPassPlan plan = table.plan();

        check(plan.steps().size() == 2 && plan.steps().get(0).kind() == ColorPassPlan.Kind.TINT && plan.steps().get(1).kind() == ColorPassPlan.Kind.GRADE, "a tint above a grade runs first");
        check(plan.steps().get(0).mode() == ColorPassPlan.TintMode.ADD && near(plan.steps().get(0).a(), 0.5F) && near(plan.steps().get(0).d(), 1F), "the tint values reach the plan");
        check(near(plan.steps().get(1).a(), 0.3F) && near(plan.steps().get(1).b(), 1F) && near(plan.steps().get(1).d(), 1F), "the grade values reach the plan");
        check(plan.steps().get(0).masks().size() == 1 && plan.steps().get(1).masks().size() == 2, "each effect gets the masks that point at it");
        check(plan.steps().get(1).masks().get(1).op() == ColorMaskOp.INTERSECT && plan.steps().get(1).masks().get(1).volume().shape() == ColorMaskShape.ELLIPSOID, "the masks of an effect keep stack order and their values");

        checkStackOrder(env);

        ColorTable none = new ColorTable();
        ColorGradeModifier neutral = new ColorGradeModifier();
        ColorTarget noneTarget = new ColorTarget(null, none, "");

        neutral.contributeColor(noneTarget, env);
        check(none.plan().isEmpty(), "an effect that changes nothing leaves the plan empty");

        ColorTable skipped = new ColorTable();
        ColorTarget skippedTarget = new ColorTarget(null, skipped, "");
        ColorGradeModifier off = new ColorGradeModifier();
        ColorGradeModifier muted = new ColorGradeModifier();
        ColorGradeModifier limb = new ColorGradeModifier();
        ColorGradeModifier nested = new ColorGradeModifier();

        for (ColorGradeModifier each : List.of(off, muted, limb, nested))
        {
            each.brightness.set(0.5F);
        }

        off.enabled.set(false);
        muted.muted.set(true);
        limb.targetFilter.scope.set(ModifierScope.LIMB.id);
        /* Being on is asked by the walk, before it calls the modifier */
        check(!ModifierGate.open(off, env) && !ModifierGate.open(muted, env) && ModifierGate.open(limb, env), "a disabled or muted modifier is not called");
        limb.contributeColor(skippedTarget, env);
        /* A nested form is only reached when the modifier includes the body parts (the default) */
        nested.targetFilter.includeBodyParts.set(false);
        nested.contributeColor(new ColorTarget(null, skipped, "bp/1/"), env);
        check(skipped.plan().isEmpty(), "a Limb-scope (no limb chosen) or nested-form (body parts excluded) modifier does not colour the form");

        ColorTable included = new ColorTable();
        ColorGradeModifier reaching = new ColorGradeModifier();

        reaching.brightness.set(0.5F);
        reaching.contributeColor(new ColorTarget(null, included, "bp/1/"), env);
        check(!included.plan().isEmpty(), "a modifier that includes the body parts colours the nested form");

        /* What the limits leave out is known before drawing: effects past the shader limit, and masks past the limit of an effect */
        List<Modifier> stack = new ArrayList<>();
        ColorGradeModifier[] grades = new ColorGradeModifier[3];

        for (int i = 0; i < grades.length; i++)
        {
            grades[i] = new ColorGradeModifier();
            grades[i].brightness.set(0.5F);
            stack.add(grades[i]);
        }

        ColorGradeModifier neutralGrade = new ColorGradeModifier();

        stack.add(0, neutralGrade);

        Set<String> beyond = ColorLimitOverflow.effectsBeyond(stack, 2);

        check(beyond.size() == 1 && beyond.contains(grades[2].instanceId.get()), "the effects past the shader limit are the last ones, and a neutral one takes no place");

        ColorTintModifier lastTint = new ColorTintModifier();

        lastTint.colorR.set(0.5F);

        List<Modifier> mixed = List.of(grades[0], grades[1], lastTint);

        check(ColorLimitOverflow.effectsBeyond(mixed, 2).equals(Set.of(lastTint.instanceId.get())), "a tint below two grades is the one past the limit");

        ColorTable mixedTable = new ColorTable();

        mixed.forEach((modifier) -> ((IColorModifier) modifier).contributeColor(new ColorTarget(null, mixedTable, ""), env));
        check(mixedTable.plan(new ColorLimits(2, 4)).steps().stream().allMatch((step) -> step.kind() == ColorPassPlan.Kind.GRADE), "the plan leaves out the same effect the editor warns about");

        ColorMaskModifier first = new ColorMaskModifier();
        ColorMaskModifier second = new ColorMaskModifier();
        String maskedId = grades[0].instanceId.get();

        first.colorTargets.set(Set.of(maskedId));
        second.colorTargets.set(Set.of(maskedId));
        stack.add(first);
        stack.add(second);
        check(!ColorLimitOverflow.maskBeyond(stack, first, maskedId, 1) && ColorLimitOverflow.maskBeyond(stack, second, maskedId, 1), "the masks past the limit of an effect are the later ones");

        ColorMaskModifier lonely = new ColorMaskModifier();

        lonely.contributeColor(noneTarget, env);
        check(none.plan().isEmpty(), "a mask that points at nothing contributes nothing");

        ColorTable crowded = new ColorTable();
        ColorTarget crowdedTarget = new ColorTarget(null, crowded, "");

        for (int i = 0; i < 6; i++)
        {
            ColorGradeModifier extra = new ColorGradeModifier();

            extra.instanceId.set("e" + i);
            extra.brightness.set(0.1F);
            extra.contributeColor(crowdedTarget, env);

            ColorMaskModifier extraMask = new ColorMaskModifier();

            extraMask.colorTargets.set(Set.of("e0"));
            extraMask.contributeColor(crowdedTarget, env);
        }

        check(crowded.plan().steps().size() == ColorLimits.DEFAULT.shaderEffects(), "the effects of the shader are limited to the default of " + ColorLimits.DEFAULT.shaderEffects());
        check(crowded.plan(new ColorLimits(6, 6)).steps().size() == 6 && crowded.plan(new ColorLimits(6, 6)).steps().get(0).masks().size() > ColorLimits.DEFAULT.masksPerEffect(), "a higher limit of the shader lets more effects and masks through");
        check(crowded.plan().steps().get(0).masks().size() == ColorLimits.DEFAULT.masksPerEffect(), "the masks of an effect are limited to the default of " + ColorLimits.DEFAULT.masksPerEffect());

        /* Paint, luminous paint and glow */
        ColorTable looks = new ColorTable();
        ColorTarget looksTarget = new ColorTarget(null, looks, "");
        ColorPaintModifier plain = new ColorPaintModifier();
        ColorPaintModifier shining = new ColorPaintModifier();
        ColorPaintModifier darkShining = new ColorPaintModifier();
        ColorGlowModifier glow = new ColorGlowModifier();
        ColorMaskModifier lookMask = new ColorMaskModifier();

        plain.instanceId.set("p1");
        plain.intensity.set(0.5F);
        shining.instanceId.set("p2");
        shining.intensity.set(0.75F);
        shining.luminous.set(true);
        darkShining.instanceId.set("p3");
        darkShining.intensity.set(-0.5F);
        darkShining.luminous.set(true);
        glow.instanceId.set("gl");
        glow.intensity.set(2F);
        glow.radius.set(6F);
        glow.colorG.set(0.25F);
        glow.colorMix.set(0.4F);
        lookMask.colorTargets.set(Set.of("gl", "p2"));
        plain.contributeColor(looksTarget, env);
        shining.contributeColor(looksTarget, env);
        darkShining.contributeColor(looksTarget, env);
        glow.contributeColor(looksTarget, env);
        lookMask.contributeColor(looksTarget, env);

        ColorPassPlan looksPlan = looks.plan();

        check(looksPlan.steps().size() == 4, "paint, luminous paint, the negative one and glow are in the plan");
        check(looksPlan.shaderSteps().steps().size() == 2 && looksPlan.shaderSteps().steps().get(0).kind() == ColorPassPlan.Kind.PAINT, "the shader runs the paint and the negative luminous paint (it darkens before lighting)");
        check(looksPlan.passes(ColorPassPlan.Kind.LUMINOUS).size() == 1 && near(looksPlan.passes(ColorPassPlan.Kind.LUMINOUS).get(0).d(), 0.75F), "a positive luminous paint is a pass of its own");
        check(looksPlan.passes(ColorPassPlan.Kind.LUMINOUS).get(0).masks().size() == 1, "the mask reaches the luminous paint");
        check(looksPlan.luminousOnly().steps().size() == 1 && looksPlan.luminousOnly().passes(ColorPassPlan.Kind.LUMINOUS).size() == 1 && looksPlan.withoutLuminous().passes(ColorPassPlan.Kind.LUMINOUS).isEmpty() && looksPlan.withoutLuminous().steps().size() == looksPlan.steps().size() - 1 && ColorPassPlan.EMPTY.luminousOnly().isEmpty() && ColorPassPlan.EMPTY.withoutLuminous().isEmpty(), "a plan can be split into its luminous paints and the rest, which a shader pack draws after the frame is composed");
        check(looksPlan.passes(ColorPassPlan.Kind.GLOW).size() == 1 && near(looksPlan.passes(ColorPassPlan.Kind.GLOW).get(0).e(), 6F) && near(looksPlan.passes(ColorPassPlan.Kind.GLOW).get(0).b(), 0.25F), "a glow keeps its colour and radius");
        check(near(looksPlan.passes(ColorPassPlan.Kind.GLOW).get(0).flatMix(), 0.4F) && new ColorGlowModifier().colorMix.get() == 0F, "a glow carries the mix of its colour (how much of it is drawn flat), and a new one multiplies the colours of the form");
        check(looksPlan.passes(ColorPassPlan.Kind.GLOW).get(0).masks().size() == 1 && looksPlan.shaderSteps().steps().get(0).masks().isEmpty(), "the mask reaches the glow, not the paint it does not point at");
        check(looksPlan.passes(ColorPassPlan.Kind.TINT).isEmpty(), "passes of a kind the shader runs are empty");

        ColorTable idle = new ColorTable();
        ColorTarget idleTarget = new ColorTarget(null, idle, "");

        new ColorPaintModifier().contributeColor(idleTarget, env);
        new ColorGlowModifier().contributeColor(idleTarget, env);
        check(idle.plan().isEmpty(), "a new paint and a new glow change nothing");

        ColorTable many = new ColorTable();
        ColorTarget manyTarget = new ColorTarget(null, many, "");

        for (int i = 0; i < 6; i++)
        {
            ColorGlowModifier each = new ColorGlowModifier();

            each.intensity.set(1F);
            each.contributeColor(manyTarget, env);
        }

        check(many.plan().passes(ColorPassPlan.Kind.GLOW).size() == 6, "the glows of a form have no limit (each one is a redraw)");

        /* The limits the shader is compiled with: the setting, held back by the uniform space of the card */
        check(ColorLimits.of(2, 16384).shaderEffects() == 4 && ColorLimits.of(8, 16384).shaderEffects() == 8 && ColorLimits.of(99, 16384).shaderEffects() == 16, "the setting is clamped to 4..16");
        check(ColorLimits.of(16, 4096).shaderEffects() < 16 && ColorLimits.of(16, 4096).shaderEffects() >= 4 && ColorLimits.of(16, 1024).shaderEffects() == 4, "a card with little uniform space gets a smaller limit, never below 4");
        check(ColorLimits.of(8, 16384).patch("const int BBS_FX = 4;\nconst int BBS_FX_MASKS = 4;").equals("const int BBS_FX = 8;\nconst int BBS_FX_MASKS = 8;"), "the limits are written into the shader include");

        /* Limb scope and alpha */
        ColorTable scoped = new ColorTable();
        ColorTarget scopedTarget = new ColorTarget(null, scoped, "");
        ColorGradeModifier headGrade = new ColorGradeModifier();
        ColorGradeModifier wholeGrade = new ColorGradeModifier();
        ColorAlphaModifier formAlpha = new ColorAlphaModifier();
        ColorAlphaModifier armAlpha = new ColorAlphaModifier();
        ColorAlphaModifier armSet = new ColorAlphaModifier();

        headGrade.brightness.set(0.4F);
        headGrade.targetFilter.scope.set(ModifierScope.LIMB.id);
        headGrade.targetFilter.targets.set(Set.of("limb/head"));
        wholeGrade.brightness.set(0.2F);
        formAlpha.alpha.set(0.5F);
        armAlpha.alpha.set(0.5F);
        armAlpha.targetFilter.scope.set(ModifierScope.LIMB.id);
        armAlpha.targetFilter.targets.set(Set.of("limb/arm"));
        armSet.alpha.set(0.9F);
        armSet.mode.set("set");
        armSet.targetFilter.scope.set(ModifierScope.LIMB.id);
        armSet.targetFilter.targets.set(Set.of("limb/arm"));

        for (IColorModifier each : List.<IColorModifier>of(headGrade, wholeGrade, formAlpha, armAlpha, armSet))
        {
            each.contributeColor(scopedTarget, env);
        }

        ColorPassPlan scopedPlan = scoped.plan();

        check(scopedPlan.colorLimbs().equals(Set.of("limb/head")), "the limbs with an effect of their own do not include the ones with only an alpha");
        check(scopedPlan.forLimb("limb/head").steps().size() == 2, "the head gets the effect of the whole form and its own");
        check(scopedPlan.forLimb("limb/arm").steps().size() == 1 && scopedPlan.forLimb(null).steps().size() == 1, "the rest of the form gets only the effect of the whole form");
        check(near(scopedPlan.alphaOfForm(1F), 0.5F), "the alpha of the whole form multiplies the opacity of the form");
        check(near(scopedPlan.alphaOfLimb("limb/arm", 1F), 0.9F) && near(scopedPlan.alphaOfLimb("limb/arm", 0.4F), 0.9F), "a set alpha on a limb replaces its opacity");
        check(near(scopedPlan.alphaOfLimb("limb/head", 0.7F), 0.7F), "a limb with no alpha keeps its opacity");
        check(scopedPlan.hasLimbAlpha(), "a plan with an alpha on a limb says so");
        check(!new ColorPassPlan(List.of()).hasLimbAlpha() && near(ColorPassPlan.EMPTY.alphaOfForm(0.3F), 0.3F), "an empty plan changes no opacity");

        ColorTable multiplied = new ColorTable();

        formAlpha.contributeColor(new ColorTarget(null, multiplied, ""), env);
        armAlpha.contributeColor(new ColorTarget(null, multiplied, ""), env);
        check(near(multiplied.plan().alphaOfLimb("limb/arm", 0.8F), 0.4F), "an alpha on a limb multiplies the opacity of the limb");
        check(near(multiplied.plan().alphaOfForm(0.5F), 0.25F), "the alpha of the form multiplies the opacity it already has");

        ColorTable ignored = new ColorTable();

        new ColorAlphaModifier().contributeColor(new ColorTarget(null, ignored, ""), env);
        check(ignored.plan().isEmpty(), "a new alpha changes nothing");
        check(!new ColorAlphaModifier().canBeMasked(), "an alpha is never masked");

        /* Cost: effects whose masks cannot reach the form leave the plan */
        ColorBounds person = new ColorBounds(-0.5D, 0D, -0.5D, 0.5D, 2D, 0.5D);
        ColorMaskVolume close = new ColorMaskVolume(ColorMaskShape.BOX, ColorMaskSpace.MODEL, 0D, 1D, 0D, 0D, 0D, 0D, 1D, 1D, 1D, 0F, false);
        ColorMaskVolume faraway = new ColorMaskVolume(ColorMaskShape.BOX, ColorMaskSpace.MODEL, 50D, 1D, 0D, 0D, 0D, 0D, 1D, 1D, 1D, 0F, false);
        ColorMaskVolume farForm = new ColorMaskVolume(ColorMaskShape.BOX, ColorMaskSpace.FORM, 30D, 0D, 0D, 0D, 0D, 0D, 0.5D, 0.5D, 0.5D, 0F, false);

        check(close.mayMeet(person, person, 0D) && !faraway.mayMeet(person, person, 0D), "a volume that is in the form meets it, one far away does not");
        check(!farForm.mayMeet(person, person, 0D), "a FORM volume faraway outside the bounds does not meet them");
        check(new ColorMaskVolume(ColorMaskShape.BOX, ColorMaskSpace.MODEL, 1.2D, 1D, 0D, 0D, 0D, 0D, 1D, 1D, 1D, 0F, false).mayMeet(person, person, 0.5D), "the margin lets a volume next to the form count");

        ColorMaskLayer nearLayer = layer(close, ColorMaskOp.UNION, false, 1F);
        ColorMaskLayer farLayer = layer(faraway, ColorMaskOp.UNION, false, 1F);

        check(ColorMaskComposer.canShow(List.of(), person, person, 0D), "no masks can show");
        check(!ColorMaskComposer.canShow(List.of(farLayer), person, person, 0D) && ColorMaskComposer.canShow(List.of(nearLayer), person, person, 0D), "one mask: only if it meets the form");
        check(ColorMaskComposer.canShow(List.of(farLayer, layer(close, ColorMaskOp.UNION, false, 1F)), person, person, 0D), "a union can bring the zone in");
        check(!ColorMaskComposer.canShow(List.of(nearLayer, layer(faraway, ColorMaskOp.INTERSECT, false, 1F)), person, person, 0D), "an intersection with a faraway mask leaves nothing");
        check(ColorMaskComposer.canShow(List.of(nearLayer, layer(faraway, ColorMaskOp.SUBTRACT, false, 1F)), person, person, 0D), "a subtraction is not counted as removing");
        check(ColorMaskComposer.canShow(List.of(layer(faraway, ColorMaskOp.UNION, true, 1F)), person, person, 0D), "an inverted faraway mask covers the form");
        check(!ColorMaskComposer.canShow(List.of(layer(close, ColorMaskOp.UNION, false, 0F)), person, person, 0D), "a mask with no strength shows nothing");

        ColorPassPlan.Step visible = new ColorPassPlan.Step(ColorPassPlan.Kind.GRADE, 0.5F, 1F, 0F, 1F, ColorPassPlan.TintMode.MULTIPLY, List.of(nearLayer));
        ColorPassPlan.Step hidden = new ColorPassPlan.Step(ColorPassPlan.Kind.GLOW, 1F, 1F, 1F, 1F, 4F, ColorPassPlan.TintMode.MULTIPLY, List.of(farLayer));
        ColorPassPlan.Step flat = new ColorPassPlan.Step(ColorPassPlan.Kind.PAINT, 1F, 0F, 0F, 0.5F, ColorPassPlan.TintMode.MULTIPLY, List.of());
        ColorPassPlan.Step fade = new ColorPassPlan.Step(ColorPassPlan.Kind.ALPHA, 0.5F, 0F, 0F, 0F, ColorPassPlan.TintMode.MULTIPLY, List.of());
        ColorPassPlan costly = new ColorPassPlan(List.of(visible, hidden, flat, fade));
        ColorPassPlan trimmed = costly.visibleIn(person);

        check(trimmed.steps().equals(List.of(visible, flat, fade)), "the plan drops the effect that cannot show and keeps the rest in order");
        check(costly.visibleIn(null) == costly && trimmed.visibleIn(person) == trimmed, "without bounds, or with nothing to drop, the plan is the same");
        check(new ColorPassPlan(List.of(hidden)).visibleIn(person).isEmpty(), "a plan with nothing that can show is empty");

        /* The pivot: the volume is placed, then turned around that point (measured from its centre) */
        ColorMaskVolume turned = new ColorMaskVolume(ColorMaskShape.BOX, ColorMaskSpace.MODEL, 0D, 0D, 0D, 0D, 0D, 90D, 2D, 2D, 2D, 0F, false, 1D, 0D, 0D);

        check(near(turned.weight(1.5D, -1.5D, 0D, null), 1F) && near(turned.weight(-0.5D, 0.5D, 0D, null), 0F), "a volume turned 90 degrees around a pivot to its right ends up below it");
        check(near((float) turned.frame(null).pivotX(), 1F) && near((float) turned.frame(new ColorBounds(0D, 0D, 0D, 4D, 4D, 4D)).pivotX(), 1F), "a MODEL pivot is in blocks whatever the bounds");

        ColorMaskVolume formPivot = new ColorMaskVolume(ColorMaskShape.BOX, ColorMaskSpace.FORM, 0D, 0D, 0D, 0D, 0D, 0D, 1D, 1D, 1D, 0F, false, 0.5D, 0D, 0D);

        check(near((float) formPivot.frame(new ColorBounds(0D, 0D, 0D, 4D, 4D, 4D)).pivotX(), 2F), "a FORM pivot is a fraction of the bounds");
        check(new ColorMaskVolume(ColorMaskShape.BOX, ColorMaskSpace.MODEL, 0D, 0D, 0D, 0D, 0D, 0D, 1D, 1D, 1D, 0F, false).equals(new ColorMaskVolume(ColorMaskShape.BOX, ColorMaskSpace.MODEL, 0D, 0D, 0D, 0D, 0D, 0D, 1D, 1D, 1D, 0F, false, 0D, 0D, 0D)), "no pivot is the centre");

        /* The WORLD space: blocks of the world, whatever the bounds of the form */
        ColorMaskVolume inWorld = new ColorMaskVolume(ColorMaskShape.BOX, ColorMaskSpace.WORLD, 1000D, 64D, -500D, 0D, 0D, 0D, 4D, 4D, 4D, 0F, false);

        check(ColorMaskSpace.fromId("world") == ColorMaskSpace.WORLD && ColorMaskSpace.WORLD.id.equals("world"), "the WORLD space has its id");
        check(near(inWorld.weight(1001D, 65D, -499D, null), 1F) && near(inWorld.weight(1001D, 65D, -499D, new ColorBounds(0D, 0D, 0D, 9D, 9D, 9D)), 1F), "a WORLD volume is measured in world coordinates, not in the bounds");
        check(near(inWorld.weight(0D, 0D, 0D, null), 0F) && near(inWorld.weight(1003D, 64D, -500D, null), 0F), "a WORLD volume leaves out what is not in it");
        check(inWorld.frame(null).centerX() == 1000D && inWorld.frame(null).halfY() == 2D, "a WORLD volume has the position and half size it was given");
        check(inWorld.mayMeet(person, person, 0D), "a WORLD volume is never dropped from the plan by the bounds of the form");

        /* The pick mode that chooses modifier instances on the timeline */
        InstancePickState pick = new InstancePickState();
        List<String> chosen = new ArrayList<>();
        int[] ended = {0};

        check(!pick.pick("a") && !pick.isActive(), "pick: an inactive mode consumes nothing");
        check(!pick.highlights("a"), "pick: nothing is highlighted while inactive");
        pick.begin((id) -> id.startsWith("fx"), chosen::add, () -> ended[0]++);
        check(pick.isActive() && pick.highlights("fx1") && !pick.highlights("mask"), "pick: the eligible instances are highlighted");
        check(pick.pick("fx1") && pick.pick("mask") && pick.pick("") && chosen.equals(List.of("fx1")), "pick: every click is consumed and only the eligible one is chosen");
        check(pick.pick("fx1") && chosen.equals(List.of("fx1", "fx1")) && pick.isActive(), "pick: the mode stays active so more can be chosen");
        pick.cancel();
        check(!pick.isActive() && ended[0] == 1 && !pick.highlights("fx1"), "pick: cancel leaves the mode and tells who started it");
        pick.cancel();
        check(ended[0] == 1, "pick: cancelling twice tells once");
        pick.hover("fx2");
        check(pick.highlights("fx2") && !pick.highlights("fx1"), "pick: a hovered instance is highlighted without the mode");
        pick.clearHover("fx1");
        check(pick.highlights("fx2"), "pick: clearing another instance keeps the hover");
        pick.clearHover("fx2");
        check(!pick.highlights("fx2"), "pick: clearing the hovered instance removes it");

        System.out.println(failures == 0 ? "ColorModifiersCheck OK" : failures + " failure(s)");

        if (failures != 0)
        {
            System.exit(1);
        }
    }
}
