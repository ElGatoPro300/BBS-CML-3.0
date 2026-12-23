package mchorse.bbs_mod.modifiers;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.effects.color.SurfaceColor;
import mchorse.bbs_mod.effects.color.mask.SpatialColorMask;
import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.states.AnimationState;
import mchorse.bbs_mod.modifiers.color.ColorGlowModifier;
import mchorse.bbs_mod.modifiers.color.ColorGradeModifier;
import mchorse.bbs_mod.modifiers.color.ColorMaskModifier;
import mchorse.bbs_mod.modifiers.color.ColorPaintModifier;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskShape;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskSpace;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import com.mojang.logging.LogUtils;

import org.slf4j.Logger;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Converts the {@code color_effects} property that model forms used to have (and the tracks that keyed it in films and
 * animation states) into colour modifiers, when the data is loaded. It follows {@link OutlineMigration}:
 * <ul>
 *     <li>the form reader hands it the raw data; what it finds is kept in {@link Form#legacy} and the effects that were
 *     active become a Color Grade, a Color Paint and a Color Glow with fixed instance ids, each with a Color Mask in the
 *     MODEL space (the space the old masks were in) when its mask was on;</li>
 *     <li>the holders of keyed tracks hand it their tracks, and each channel moves to the keyed parameters of those
 *     modifiers (the switch of the old mask becomes the keyed {@code enabled} of the Color Mask);</li>
 *     <li>nothing is written back: the old key and tracks are gone from memory, so the next save drops them.</li>
 * </ul>
 * The old paint was never luminous: it was the shader paint. The old shader painted first and graded the result, so the paint goes above
 * the grade in the stack. Colour channels above 1 are clamped by the new parameters.
 */
public final class ColorMigration
{
    public static final String KEY = "color_effects";

    public static final String GRADE_ID = "legacy_color_grade";
    public static final String PAINT_ID = "legacy_color_paint";
    public static final String GLOW_ID = "legacy_color_glow";

    /** Index of the mask of the grade, the paint and the glow. */
    private static final int MASK_GRADE = 0;
    private static final int MASK_PAINT = 1;
    private static final int MASK_GLOW = 2;

    private static final List<String> VECTOR_PARAMS = List.of(
        "position_x", "position_y", "position_z", "rotation_x", "rotation_y", "rotation_z", "size_x", "size_y", "size_z", "softness"
    );

    private static final Logger LOGGER = LogUtils.getLogger();

    private ColorMigration()
    {}

    /** @return the id of the Color Mask that restricts one effect of the old value */
    public static String maskId(int index)
    {
        return "legacy_color_mask_" + index;
    }

    /** @return whether a property id (the last segment of a track path) is the old one */
    public static boolean isLegacyKey(String leaf)
    {
        return KEY.equals(leaf);
    }

    public static boolean isGradeActive(ColorEffects effects)
    {
        return effects.brightness() != 0F || effects.contrast() != 1F || effects.hue() % 360F != 0F || effects.saturation() != 1F;
    }

    /** The form reader calls this with the raw data of every form it loads. Model forms had the property, and the other forms have it from master (the effects they kept in the form itself are colour modifiers here). */
    public static void migrateForm(Form form, MapType data)
    {
        if (form == null || data == null)
        {
            return;
        }

        if (data.has(KEY))
        {
            form.legacy.put(KEY, data.get(KEY).copy());
            applyStatic(form, KeyframeFactories.COLOR_EFFECTS.fromData(data.get(KEY)));
        }

        /* An animation state keys the properties of the form that owns it */
        for (AnimationState state : form.states.getAllTyped())
        {
            migrateTracks(form, state.properties, state.modifierKeyframes);
        }
    }

    /** The modifiers the static value stands for: only the effects that were on, and the masks of those. */
    private static void applyStatic(Form form, ColorEffects effects)
    {
        if (isGradeActive(effects) && find(form, GRADE_ID) == null)
        {
            ColorGradeModifier grade = grade(form);

            grade.brightness.set(effects.brightness());
            grade.contrast.set(effects.contrast());
            grade.hue.set(effects.hue());
            grade.saturation.set(effects.saturation());
            applyMask(form, MASK_GRADE, GRADE_ID, effects.mask());
        }

        SurfaceColor paint = effects.paint();

        if (paint.intensity() != 0F && find(form, PAINT_ID) == null)
        {
            ColorPaintModifier modifier = paint(form);

            modifier.colorR.set(paint.red());
            modifier.colorG.set(paint.green());
            modifier.colorB.set(paint.blue());
            modifier.intensity.set(paint.intensity());
            applyMask(form, MASK_PAINT, PAINT_ID, paint.mask());
        }

        SurfaceColor glow = effects.glow();

        if (glow.intensity() != 0F && find(form, GLOW_ID) == null)
        {
            ColorGlowModifier modifier = glow(form);

            modifier.colorR.set(glow.red());
            modifier.colorG.set(glow.green());
            modifier.colorB.set(glow.blue());
            modifier.intensity.set(glow.intensity());
            modifier.radius.set(glow.radius());
            applyMask(form, MASK_GLOW, GLOW_ID, glow.mask());
        }
    }

    private static void applyMask(Form form, int index, String targetId, SpatialColorMask legacy)
    {
        if (!legacy.enabled())
        {
            return;
        }

        ColorMaskModifier mask = mask(form, index, targetId);

        mask.shape.set(shapeOf(legacy).id);
        mask.positionX.set(legacy.position().x());
        mask.positionY.set(legacy.position().y());
        mask.positionZ.set(legacy.position().z());
        mask.rotationX.set(legacy.rotation().x());
        mask.rotationY.set(legacy.rotation().y());
        mask.rotationZ.set(legacy.rotation().z());
        mask.sizeX.set(legacy.size().x());
        mask.sizeY.set(legacy.size().y());
        mask.sizeZ.set(legacy.size().z());
        /* The old softness was a fraction of the half size; the new one is a width in blocks (the smallest half size stands for all) */
        mask.softness.set(legacy.softness() * Math.min(legacy.size().x(), Math.min(legacy.size().y(), legacy.size().z())) / 2F);
    }

    private static ColorMaskShape shapeOf(SpatialColorMask legacy)
    {
        return legacy.shape() == SpatialColorMask.Shape.ELLIPSOID ? ColorMaskShape.ELLIPSOID : ColorMaskShape.BOX;
    }

    /**
     * Moves the old tracks of a holder (a replay, an animation state) onto the modifiers of the forms they belonged to.
     * The path of a track is the chain of body part indices from {@code root} and the property id.
     */
    public static void migrateTracks(Form root, FormProperties properties, ModifierKeyframeMaps maps)
    {
        if (root == null || properties == null || maps == null)
        {
            return;
        }

        Map<String, KeyframeChannel<?>> legacy = new LinkedHashMap<>();

        for (Map.Entry<String, KeyframeChannel> entry : properties.properties.entrySet())
        {
            if (isLegacyKey(OutlineMigration.leafOf(entry.getKey())))
            {
                legacy.put(entry.getKey(), entry.getValue());
            }
        }

        if (legacy.isEmpty())
        {
            return;
        }

        Set<String> claimed = new HashSet<>();

        for (Map.Entry<String, KeyframeChannel<?>> entry : legacy.entrySet())
        {
            String path = entry.getKey();
            Form form = resolve(root, OutlineMigration.prefixOf(path));

            if (form != null)
            {
                copyTrack(entry.getValue(), form, maps, claimed);
            }
            else
            {
                LOGGER.warn("Color effects track {} dropped: the form it belonged to is gone", path);
            }

            properties.properties.remove(path);
            properties.remove(entry.getValue());
        }
    }

    /** Two forms of one holder cannot share an instance id: their keys would mix. */
    private static void claim(Modifier modifier, Set<String> claimed)
    {
        if (!claimed.add(modifier.instanceId.get()))
        {
            modifier.regenerateInstanceId();
            claimed.add(modifier.instanceId.get());
        }
    }

    /** What a channel needs: an effect is created when some keyframe has it on, a mask when some keyframe has it enabled. */
    private static void copyTrack(KeyframeChannel<?> track, Form form, ModifierKeyframeMaps maps, Set<String> claimed)
    {
        boolean[] needs = new boolean[6];
        SpatialColorMask[] first = new SpatialColorMask[3];

        for (Object object : track.getKeyframes())
        {
            if (!(((Keyframe<?>) object).getValue() instanceof ColorEffects fx))
            {
                continue;
            }

            needs[0] |= isGradeActive(fx);
            needs[1] |= fx.paint().intensity() != 0F;
            needs[2] |= fx.glow().intensity() != 0F;
            note(fx.mask(), MASK_GRADE, needs, first);
            note(fx.paint().mask(), MASK_PAINT, needs, first);
            note(fx.glow().mask(), MASK_GLOW, needs, first);
        }

        /* A mask without its effect does nothing, and an effect that only a mask asks for still has to exist */
        for (int i = 0; i < 3; i++)
        {
            needs[i] |= needs[3 + i];
        }

        /* The paint first: it goes above the grade */
        if (needs[1])
        {
            ColorPaintModifier modifier = paint(form);

            copyEffect(track, maps, modifier, claimed, MASK_PAINT, needs, first, form, (fx) -> fx.paint().mask());
            copySurface(track, maps, modifier.instanceId.get(), (fx) -> fx.paint());
        }

        if (needs[0])
        {
            ColorGradeModifier modifier = grade(form);

            copyEffect(track, maps, modifier, claimed, MASK_GRADE, needs, first, form, (fx) -> fx.mask());

            String id = modifier.instanceId.get();

            copyFloat(track, maps, id, "brightness", (fx) -> fx.brightness());
            copyFloat(track, maps, id, "contrast", (fx) -> fx.contrast());
            copyFloat(track, maps, id, "hue", (fx) -> fx.hue());
            copyFloat(track, maps, id, "saturation", (fx) -> fx.saturation());
        }

        if (needs[2])
        {
            ColorGlowModifier modifier = glow(form);

            copyEffect(track, maps, modifier, claimed, MASK_GLOW, needs, first, form, (fx) -> fx.glow().mask());
            copySurface(track, maps, modifier.instanceId.get(), (fx) -> fx.glow());
            copyFloat(track, maps, modifier.instanceId.get(), "radius", (fx) -> fx.glow().radius());
        }
    }

    private static void note(SpatialColorMask mask, int index, boolean[] needs, SpatialColorMask[] first)
    {
        if (mask.enabled())
        {
            needs[3 + index] = true;
            first[index] = first[index] == null ? mask : first[index];
        }
    }

    /** Registers the effect in the claimed ids and, when its mask is keyed, creates the mask and moves its channels. */
    private static void copyEffect(KeyframeChannel<?> track, ModifierKeyframeMaps maps, Modifier effect, Set<String> claimed, int index,
        boolean[] needs, SpatialColorMask[] first, Form form, Function<ColorEffects, SpatialColorMask> maskOf)
    {
        claim(effect, claimed);

        if (!needs[3 + index])
        {
            return;
        }

        boolean existed = find(form, maskId(index)) != null;
        ColorMaskModifier mask = mask(form, index, effect.instanceId.get());

        claim(mask, claimed);

        /* The mask follows the id its effect has now; the shape cannot be keyed, so a new mask takes the first one the track had */
        mask.colorTargets.set(Set.of(effect.instanceId.get()));

        if (!existed && first[index] != null)
        {
            mask.shape.set(shapeOf(first[index]).id);
        }

        String id = mask.instanceId.get();

        OutlineMigration.copy(track, maps, id, "enabled", KeyframeFactories.BOOLEAN, (v) -> maskOf.apply((ColorEffects) v).enabled());

        for (String param : VECTOR_PARAMS)
        {
            OutlineMigration.copy(track, maps, id, param, KeyframeFactories.FLOAT, (v) -> vector(maskOf.apply((ColorEffects) v), param));
        }
    }

    private static Float vector(SpatialColorMask mask, String param)
    {
        return switch (param)
        {
            case "position_x" -> mask.position().x();
            case "position_y" -> mask.position().y();
            case "position_z" -> mask.position().z();
            case "rotation_x" -> mask.rotation().x();
            case "rotation_y" -> mask.rotation().y();
            case "rotation_z" -> mask.rotation().z();
            case "size_x" -> mask.size().x();
            case "size_y" -> mask.size().y();
            case "size_z" -> mask.size().z();
            default -> mask.softness() * Math.min(mask.size().x(), Math.min(mask.size().y(), mask.size().z())) / 2F;
        };
    }

    private static void copySurface(KeyframeChannel<?> track, ModifierKeyframeMaps maps, String id, Function<ColorEffects, SurfaceColor> surface)
    {
        copyFloat(track, maps, id, "color_r", (fx) -> surface.apply(fx).red());
        copyFloat(track, maps, id, "color_g", (fx) -> surface.apply(fx).green());
        copyFloat(track, maps, id, "color_b", (fx) -> surface.apply(fx).blue());
        copyFloat(track, maps, id, "intensity", (fx) -> surface.apply(fx).intensity());
    }

    private static void copyFloat(KeyframeChannel<?> track, ModifierKeyframeMaps maps, String id, String param, Function<ColorEffects, Float> value)
    {
        OutlineMigration.copy(track, maps, id, param, KeyframeFactories.FLOAT, (v) -> value.apply((ColorEffects) v));
    }

    /** @return the form at the end of a chain of body part indices, or {@code null} */
    private static Form resolve(Form root, String prefix)
    {
        List<Integer> indices = OutlineMigration.indicesOf(prefix);

        if (indices == null)
        {
            return null;
        }

        Form current = root;

        for (int index : indices)
        {
            List<BodyPart> parts = current.parts.getAllTyped();

            if (index < 0 || index >= parts.size() || parts.get(index).getForm() == null)
            {
                return null;
            }

            current = parts.get(index).getForm();
        }

        return current;
    }

    private static Modifier find(Form form, String id)
    {
        for (Modifier modifier : form.modifiers.getAllTyped())
        {
            if (id.equals(modifier.instanceId.get()))
            {
                return modifier;
            }
        }

        return null;
    }

    private static ColorGradeModifier grade(Form form)
    {
        Modifier found = find(form, GRADE_ID);

        if (found instanceof ColorGradeModifier grade)
        {
            return grade;
        }

        ColorGradeModifier created = new ColorGradeModifier();

        created.instanceId.set(GRADE_ID);
        form.modifiers.addModifier(created);

        return created;
    }

    private static ColorPaintModifier paint(Form form)
    {
        Modifier found = find(form, PAINT_ID);

        if (found instanceof ColorPaintModifier paint)
        {
            return paint;
        }

        ColorPaintModifier created = new ColorPaintModifier();
        Modifier grade = find(form, GRADE_ID);

        created.instanceId.set(PAINT_ID);

        if (grade == null)
        {
            form.modifiers.addModifier(created);
        }
        else
        {
            form.modifiers.addModifier(form.modifiers.getAllTyped().indexOf(grade), created);
        }

        return created;
    }

    private static ColorGlowModifier glow(Form form)
    {
        Modifier found = find(form, GLOW_ID);

        if (found instanceof ColorGlowModifier glow)
        {
            return glow;
        }

        ColorGlowModifier created = new ColorGlowModifier();

        created.instanceId.set(GLOW_ID);
        form.modifiers.addModifier(created);

        return created;
    }

    private static ColorMaskModifier mask(Form form, int index, String targetId)
    {
        Modifier found = find(form, maskId(index));

        if (found instanceof ColorMaskModifier mask)
        {
            return mask;
        }

        ColorMaskModifier created = new ColorMaskModifier();

        created.instanceId.set(maskId(index));
        created.space.set(ColorMaskSpace.MODEL.id);
        created.colorTargets.set(Set.of(targetId));
        form.modifiers.addModifier(created);

        return created;
    }
}
