import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.effects.color.SurfaceColor;
import mchorse.bbs_mod.effects.color.mask.SpatialColorMask;
import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.modifiers.ColorMigration;
import mchorse.bbs_mod.modifiers.color.ColorGlowModifier;
import mchorse.bbs_mod.modifiers.color.ColorGradeModifier;
import mchorse.bbs_mod.modifiers.color.ColorMaskModifier;
import mchorse.bbs_mod.modifiers.color.ColorPaintModifier;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.ColorTable;
import mchorse.bbs_mod.modifiers.effects.ColorTarget;
import mchorse.bbs_mod.modifiers.effects.IColorModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.io.File;
import java.util.Set;

/** Checks the migration of the old color_effects value and tracks into colour modifiers, with the old data as fixtures. */
public class ColorMigrationCheck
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
        return Math.abs(a - b) < 0.0001F;
    }

    private static <T extends Modifier> T find(ModelForm form, String id, Class<T> type)
    {
        for (Modifier modifier : form.modifiers.getAllTyped())
        {
            if (id.equals(modifier.instanceId.get()) && type.isInstance(modifier))
            {
                return type.cast(modifier);
            }
        }

        return null;
    }

    private static SpatialColorMask mask(SpatialColorMask.Shape shape, float x)
    {
        return new SpatialColorMask(true, shape, new SpatialColorMask.Vector(x, 2F, 3F), new SpatialColorMask.Vector(10F, 20F, 30F), new SpatialColorMask.Vector(4F, 5F, 6F), 0.25F);
    }

    /** Whether a form has a paint and a grade, the paint above. */
    private static boolean paintAboveGrade(ModelForm form)
    {
        int paint = -1;
        int grade = -1;

        for (int i = 0; i < form.modifiers.getAllTyped().size(); i++)
        {
            Modifier modifier = form.modifiers.getAllTyped().get(i);

            paint = modifier instanceof ColorPaintModifier ? i : paint;
            grade = modifier instanceof ColorGradeModifier ? i : grade;
        }

        return paint >= 0 && paint < grade;
    }

    /** An old track with a paint and a grade on. */
    private static FormProperties paintAndGrade()
    {
        FormProperties properties = new FormProperties("properties");
        KeyframeChannel<ColorEffects> track = new KeyframeChannel<>(ColorMigration.KEY, KeyframeFactories.COLOR_EFFECTS);

        track.insert(0F, new ColorEffects(1F, 1F, 0F, 1F, SpatialColorMask.DISABLED, new SurfaceColor(1F, 0F, 0F, 0.5F, SpatialColorMask.DISABLED), SurfaceColor.DISABLED));
        properties.properties.put(ColorMigration.KEY, track);
        properties.add(track);

        return properties;
    }

    private static KeyframeChannel<?> keyed(ModifierKeyframeMaps maps, Modifier modifier, String param)
    {
        String id = modifier.instanceId.get();

        return maps.get(ModifierKeyframePaths.path(id, param));
    }

    public static void main(String[] args)
    {
        BBSSettings.register(new SettingsBuilder(null, "bbs", new File(System.getProperty("java.io.tmpdir"), "color-migration-check.json")));

        /* The static value of an old form */
        SurfaceColor paint = new SurfaceColor(1F, 0F, 0F, 0.5F, SpatialColorMask.DISABLED);
        SurfaceColor glow = new SurfaceColor(0F, 1F, 0F, 2F, mask(SpatialColorMask.Shape.ELLIPSOID, 7F), 6F);
        ColorEffects effects = new ColorEffects(0.2F, 1.5F, 90F, 0.8F, mask(SpatialColorMask.Shape.BOX, 1F), paint, glow);
        MapType raw = new MapType();

        raw.put(ColorMigration.KEY, KeyframeFactories.COLOR_EFFECTS.toData(effects));

        ModelForm form = new ModelForm();

        ColorMigration.migrateForm(form, raw);

        ColorGradeModifier grade = find(form, ColorMigration.GRADE_ID, ColorGradeModifier.class);
        ColorPaintModifier paintModifier = find(form, ColorMigration.PAINT_ID, ColorPaintModifier.class);
        ColorGlowModifier glowModifier = find(form, ColorMigration.GLOW_ID, ColorGlowModifier.class);
        ColorMaskModifier gradeMask = find(form, ColorMigration.maskId(0), ColorMaskModifier.class);
        ColorMaskModifier paintMask = find(form, ColorMigration.maskId(1), ColorMaskModifier.class);
        ColorMaskModifier glowMask = find(form, ColorMigration.maskId(2), ColorMaskModifier.class);

        check(grade != null && near(grade.brightness.get(), 0.2F) && near(grade.contrast.get(), 1.5F) && near(grade.hue.get(), 90F) && near(grade.saturation.get(), 0.8F), "the grade keeps its four numbers");
        check(paintModifier != null && near(paintModifier.colorR.get(), 1F) && near(paintModifier.colorG.get(), 0F) && near(paintModifier.intensity.get(), 0.5F) && !paintModifier.luminous.get(), "the paint keeps its colour and intensity and is not luminous");
        check(glowModifier != null && near(glowModifier.colorG.get(), 1F) && near(glowModifier.intensity.get(), 2F) && near(glowModifier.radius.get(), 6F), "the glow keeps its colour, intensity and radius");
        check(gradeMask != null && gradeMask.space.get().equals("model") && gradeMask.shape.get().equals("box") && near(gradeMask.positionX.get(), 1F) && near(gradeMask.rotationZ.get(), 30F) && near(gradeMask.sizeY.get(), 5F) && near(gradeMask.softness.get(), 0.5F), "the mask of the grade is in the MODEL space with its values (the softness as a width: 0.25 of a half size of 2)");
        check(gradeMask != null && gradeMask.colorTargets.get().equals(Set.of(ColorMigration.GRADE_ID)), "the mask points at its grade");
        check(paintMask == null, "a mask that was off is not migrated");
        check(glowMask != null && glowMask.shape.get().equals("ellipsoid") && glowMask.colorTargets.get().equals(Set.of(ColorMigration.GLOW_ID)), "the mask of the glow keeps its shape and points at the glow");
        check(form.legacy.has(ColorMigration.KEY), "the old value stays in the legacy data of the form");

        int count = form.modifiers.getAllTyped().size();

        ColorMigration.migrateForm(form, raw);
        check(form.modifiers.getAllTyped().size() == count && count == 5, "loading the same data twice adds nothing");

        ModifierEnv env = new ModifierEnv(0F, ModifierKeyframeContext.FORM_DEFAULTS, null, InstanceContext.ROOT);
        ColorTable table = new ColorTable();
        ColorTarget target = new ColorTarget(null, table, "");

        for (Modifier modifier : form.modifiers.getAllTyped())
        {
            ((IColorModifier) modifier).contributeColor(target, env);
        }

        ColorPassPlan plan = table.plan();
        long masked = plan.steps().stream().filter((step) -> step.masks().size() == 1).count();

        check(plan.steps().size() == 3 && plan.steps().get(0).kind() == ColorPassPlan.Kind.PAINT, "the migrated modifiers make a plan with the paint, the grade and the glow");
        check(masked == 2, "the grade and the glow get their masks, the paint none");
        check(paintAboveGrade(form), "the paint goes above the grade, as the old shader painted first");

        /* Neutral and absent values */
        ModelForm neutral = new ModelForm();
        MapType neutralRaw = new MapType();

        neutralRaw.put(ColorMigration.KEY, KeyframeFactories.COLOR_EFFECTS.toData(ColorEffects.DEFAULT));
        ColorMigration.migrateForm(neutral, neutralRaw);
        ColorMigration.migrateForm(neutral, new MapType());
        check(neutral.modifiers.getAllTyped().isEmpty(), "a neutral value or no value adds no modifier");

        /* The old track */
        ModelForm tracked = new ModelForm();
        FormProperties properties = new FormProperties("properties");
        KeyframeChannel<ColorEffects> track = new KeyframeChannel<>(ColorMigration.KEY, KeyframeFactories.COLOR_EFFECTS);

        track.insert(0F, ColorEffects.DEFAULT);
        track.insert(10F, new ColorEffects(1F, 1F, 0F, 1F, mask(SpatialColorMask.Shape.ELLIPSOID, 3F), new SurfaceColor(0.5F, 0.25F, 1F, 0.75F, SpatialColorMask.DISABLED), SurfaceColor.DISABLED));
        properties.properties.put(ColorMigration.KEY, track);
        properties.add(track);

        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");

        ColorMigration.migrateTracks(tracked, properties, maps);

        ColorGradeModifier trackedGrade = find(tracked, ColorMigration.GRADE_ID, ColorGradeModifier.class);
        ColorPaintModifier trackedPaint = find(tracked, ColorMigration.PAINT_ID, ColorPaintModifier.class);
        ColorMaskModifier trackedMask = find(tracked, ColorMigration.maskId(0), ColorMaskModifier.class);

        check(properties.properties.isEmpty(), "the old track is gone from the properties");
        check(paintAboveGrade(tracked), "the paint of a track goes above its grade");
        check(trackedGrade != null && trackedPaint != null && trackedMask != null && find(tracked, ColorMigration.GLOW_ID, ColorGlowModifier.class) == null, "the effects the track used get a modifier, the others do not");
        check(trackedMask != null && trackedMask.shape.get().equals("ellipsoid") && trackedMask.colorTargets.get().equals(Set.of(ColorMigration.GRADE_ID)), "a mask that only the track had takes the first shape and points at its grade");

        KeyframeChannel<?> brightness = keyed(maps, trackedGrade, "brightness");
        KeyframeChannel<?> enabled = keyed(maps, trackedMask, "enabled");
        KeyframeChannel<?> positionX = keyed(maps, trackedMask, "position_x");
        KeyframeChannel<?> intensity = keyed(maps, trackedPaint, "intensity");

        check(brightness != null && brightness.getKeyframes().size() == 2 && near((Float) brightness.getKeyframes().get(1).getValue(), 1F) && near(brightness.getKeyframes().get(1).getTick(), 10F), "a channel keeps its ticks and values");
        check(enabled != null && enabled.getKeyframes().size() == 2 && Boolean.FALSE.equals(enabled.getKeyframes().get(0).getValue()) && Boolean.TRUE.equals(enabled.getKeyframes().get(1).getValue()), "the switch of the old mask becomes the keyed enabled of the Color Mask");
        check(positionX != null && near((Float) positionX.getKeyframes().get(1).getValue(), 3F), "the mask position is keyed");
        check(intensity != null && near((Float) intensity.getKeyframes().get(1).getValue(), 0.75F), "the paint intensity is keyed");

        /* A form that only had the grade, whose film keys the paint */
        ModelForm graded = new ModelForm();
        MapType gradedRaw = new MapType();

        gradedRaw.put(ColorMigration.KEY, KeyframeFactories.COLOR_EFFECTS.toData(new ColorEffects(0.2F, 1F, 0F, 1F)));
        ColorMigration.migrateForm(graded, gradedRaw);
        ColorMigration.migrateTracks(graded, paintAndGrade(), new ModifierKeyframeMaps("modifier_keyframes"));
        check(paintAboveGrade(graded), "a paint that only a track has goes above the grade the form already had");

        if (failures > 0)
        {
            System.exit(1);
        }

        System.out.println("ColorMigrationCheck OK");
    }
}
