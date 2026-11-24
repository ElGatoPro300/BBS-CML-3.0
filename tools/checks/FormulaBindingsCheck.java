import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.FormPropertyPaths;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.PoseTarget;
import mchorse.bbs_mod.modifiers.formula.FormulaModifier;
import mchorse.bbs_mod.modifiers.formula.MathModifier;
import mchorse.bbs_mod.modifiers.formula.ReplaceModifier;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBindingKind;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.registry.BuiltInModifierTypes;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.runtime.ModifierReplayOverlay;
import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.utils.pose.Pose;

import java.io.File;
import java.util.Set;

/**
 * Checks the Math and Replace modifiers on the replay bindings and the clip overlay (MR4): the numeric tracks of the entity folded in
 * stack order (a Replace hides what is before it, a Math after it adds to the replaced value), the scope, the envelope and the switch,
 * the pose-track and form-value bindings and the clip numeric tracks of one clip.
 */
public class FormulaBindingsCheck
{
    private static final float EPS = 1.0E-4F;

    private static int failures;

    private static void check(boolean condition, String name)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAIL " + name);
        }
    }

    private static boolean near(double a, double b)
    {
        return Math.abs(a - b) < EPS;
    }

    private static <T extends FormulaModifier> T bound(T modifier, String formula, ModifierReplayBindingKind kind, String target)
    {
        ModifierReplayBinding binding = new ModifierReplayBinding("binding");

        modifier.formula.set(formula);
        modifier.targetFilter.scope.set(kind == ModifierReplayBindingKind.CLIP_NUMERIC_TRACK ? ModifierScope.CLIP.id : ModifierScope.REPLAY.id);
        binding.setKind(kind);
        binding.targetPath.set(target);
        /* A pose binding has no channels of its own: it uses the default mask of the type */
        binding.channels.set(kind == ModifierReplayBindingKind.POSE_TRACK ? Set.of() : Set.of("*"));
        modifier.replayBindings.add(binding);

        return modifier;
    }

    private static MathModifier math(String formula, String track)
    {
        return bound(new MathModifier(), formula, ModifierReplayBindingKind.NUMERIC_TRACK, track);
    }

    private static ReplaceModifier replace(String formula, String track)
    {
        return bound(new ReplaceModifier(), formula, ModifierReplayBindingKind.NUMERIC_TRACK, track);
    }

    private static Form stackOf(FormulaModifier... modifiers)
    {
        Form form = new LabelForm();

        for (FormulaModifier modifier : modifiers)
        {
            form.modifiers.add(modifier);
        }

        return form;
    }

    private static double track(Form form, String track, double base, float tick)
    {
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");

        return ModifierReplayOverlay.resolveNumericTrackValue(
            track, base, ModifierKeyframeContext.FILM_REPLAY, maps, tick, form.modifiers, null, null, InstanceContext.ROOT
        );
    }

    private static void numericTracks()
    {
        check(near(track(stackOf(math("2", "x")), "x", 5D, 3F), 7D), "a Math bound to a track adds its formula to the track");
        check(near(track(stackOf(math("2", "x")), "y", 5D, 3F), 5D), "and leaves the other tracks");
        check(near(track(stackOf(math("var.tick", "x")), "x", 5D, 3F), 8D), "the formula reads the tick of the walk");
        check(near(track(stackOf(replace("10", "x")), "x", 5D, 3F), 10D), "a Replace sets the track to its formula");
        check(near(track(stackOf(replace("var.value * 2", "x")), "x", 5D, 3F), 10D), "and var.value is the base of the track");

        ReplaceModifier half = replace("10", "x");

        half.envelope.set(0.5F);

        check(near(track(stackOf(half), "x", 5D, 3F), 7.5D), "the envelope mixes a Replace from the base to the value");

        MathModifier off = math("2", "x");

        off.enabled.set(false);

        check(near(track(stackOf(off), "x", 5D, 3F), 5D), "a modifier that is switched off leaves the track");

        check(near(track(stackOf(math("1", "x"), replace("10", "x")), "x", 5D, 3F), 10D), "a Replace after a Math hides it (stack order, as in the pose walk)");
        check(near(track(stackOf(replace("10", "x"), math("1", "x")), "x", 5D, 3F), 11D), "and a Math after a Replace adds to the replaced value");

        MathModifier form = math("2", "x");

        form.targetFilter.scope.set(ModifierScope.FORM.id);

        check(near(track(stackOf(form), "x", 5D, 3F), 5D), "a modifier of another scope does not touch the replay tracks");

        MathModifier axes = math("1, 2, 3", "z");

        check(near(track(stackOf(axes), "z", 5D, 3F), 8D) && near(track(stackOf(math("1, 2, 3", "y")), "y", 5D, 3F), 7D), "the tracks x, y and z read the first, second and third values");
        check(near(track(stackOf(math("1, 2, 3", "yaw")), "yaw", 5D, 3F), 6D), "any other track reads the first");
    }

    /** The entity itself needs the engine classes (positions are Minecraft vectors), so it is checked in the game; here the tracks it reads. */
    private static void entityTracks()
    {
        Form form = stackOf(replace("10", "x"), math("2", "yaw"), replace("var.value * 3", "z"));

        check(ModifierReplayOverlay.entityTransformTracks(form.modifiers, null).containsAll(Set.of("x", "yaw", "z")), "the transform tracks bound by a Math or a Replace are the ones the engine must not write");
        check(near(track(form, "z", 4D, 3F), 12D), "a Replace that reads var.value triples the position");
    }

    private static void properties()
    {
        Form plain = new LabelForm();
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");

        plain.modifierPlayback.set(ModifierKeyframeContext.FILM_REPLAY, maps, 3F);
        ModifierReplayOverlay.applyPropertyOverlays(plain, ModifierKeyframeContext.FILM_REPLAY, maps, 3F, null);

        double base = ((Number) FormPropertyPaths.getProperty(plain, "lighting").get()).doubleValue();

        check(near(lighting(bound(new MathModifier(), "0.25", ModifierReplayBindingKind.FORM_VALUE, "lighting")), base + 0.25D), "a Math bound to a value of the form adds to it");
        check(near(lighting(bound(new ReplaceModifier(), "0.25", ModifierReplayBindingKind.FORM_VALUE, "lighting")), 0.25D), "a Replace sets it");
        check(near(lighting(bound(new ReplaceModifier(), "var.value + 1", ModifierReplayBindingKind.FORM_VALUE, "lighting")), base + 1D), "and var.value is the value the form had");
    }

    private static double lighting(FormulaModifier modifier)
    {
        Form form = stackOf(modifier);
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");

        form.modifierPlayback.set(ModifierKeyframeContext.FILM_REPLAY, maps, 3F);
        ModifierReplayOverlay.applyPropertyOverlays(form, ModifierKeyframeContext.FILM_REPLAY, maps, 3F, null);

        return ((Number) FormPropertyPaths.getProperty(form, "lighting").get()).doubleValue();
    }

    private static void poses()
    {
        ModifierEnv env = new ModifierEnv(3F, ModifierKeyframeContext.FILM_REPLAY, new ModifierKeyframeMaps("modifier_keyframes"), InstanceContext.ROOT);
        MathModifier math = bound(new MathModifier(), "1, 2, 0", ModifierReplayBindingKind.POSE_TRACK, "pose");
        Pose pose = new Pose();

        math.replayBindings.getAllTyped().get(0).bones.set(Set.of("arm"));
        pose.get("arm");
        pose.get("leg");
        math.applyPose(new PoseTarget(null, null, pose, null, null, "", ""), env);

        check(near(pose.get("arm").translate.x, 1D) && near(pose.get("arm").translate.y, 2D) && near(pose.get("leg").translate.x, 0D), "a Math bound to a pose adds to the bones of the binding only");

        ReplaceModifier replace = bound(new ReplaceModifier(), "7, 0, 0", ModifierReplayBindingKind.POSE_TRACK, "pose");
        Pose other = new Pose();

        replace.replayBindings.getAllTyped().get(0).bones.set(Set.of("arm"));
        other.get("arm").translate.set(1F, 1F, 1F);
        other.get("leg").translate.set(1F, 1F, 1F);
        replace.applyPose(new PoseTarget(null, null, other, null, null, "", ""), env);

        check(near(other.get("arm").translate.x, 7D) && near(other.get("arm").translate.y, 0D) && near(other.get("leg").translate.x, 1D), "a Replace sets the mask components of the bones of the binding");

        Pose nested = new Pose();

        nested.get("arm");
        math.applyPose(new PoseTarget(null, null, nested, null, null, "bp/a/", "a/"), env);

        check(near(nested.get("arm").translate.x, 0D), "a binding on the pose of the owner does not reach the pose of a nested form");
    }

    private static void clips()
    {
        ModifierEnv env = new ModifierEnv(5F, ModifierKeyframeContext.FILM_CLIP, new ModifierKeyframeMaps("modifier_keyframes"), InstanceContext.ROOT);
        MathModifier math = bound(new MathModifier(), "2", ModifierReplayBindingKind.CLIP_NUMERIC_TRACK, "fov");
        ReplaceModifier replace = bound(new ReplaceModifier(), "40", ModifierReplayBindingKind.CLIP_NUMERIC_TRACK, "fov");

        math.replayBindings.getAllTyped().get(0).clipId.set("uid");
        replace.replayBindings.getAllTyped().get(0).clipId.set("uid");

        check(near(math.applyClipTrack("uid", "fov", 70D, env), 72D), "a Math bound to a clip track adds to it");
        check(near(replace.applyClipTrack("uid", "fov", 70D, env), 40D), "a Replace sets it");
        check(near(math.applyClipTrack("other", "fov", 70D, env), 70D) && near(math.applyClipTrack("uid", "yaw", 70D, env), 70D), "only the track of its clip");
        check(near(bound(new MathModifier(), "2", ModifierReplayBindingKind.NUMERIC_TRACK, "fov").applyClipTrack("uid", "fov", 70D, env), 70D), "a replay binding is not a clip binding");

        /* The walk of a film needs the engine classes (Film), so it is checked in the game; the fold is the same two calls in stack order */
        double mathFirst = clipReplace().applyClipTrack("uid", "fov", clipMath().applyClipTrack("uid", "fov", 70D, env), env);
        double replaceFirst = clipMath().applyClipTrack("uid", "fov", clipReplace().applyClipTrack("uid", "fov", 70D, env), env);

        check(near(mathFirst, 40D), "a Replace after a Math on a clip track hides it");
        check(near(replaceFirst, 42D), "and a Math after a Replace adds to the replaced value");
    }

    private static MathModifier clipMath()
    {
        MathModifier math = bound(new MathModifier(), "2", ModifierReplayBindingKind.CLIP_NUMERIC_TRACK, "fov");

        math.replayBindings.getAllTyped().get(0).clipId.set("uid");

        return math;
    }

    private static ReplaceModifier clipReplace()
    {
        ReplaceModifier replace = bound(new ReplaceModifier(), "40", ModifierReplayBindingKind.CLIP_NUMERIC_TRACK, "fov");

        replace.replayBindings.getAllTyped().get(0).clipId.set("uid");

        return replace;
    }

    public static void main(String[] args)
    {
        BBSSettings.register(new SettingsBuilder(null, "bbs", new File(System.getProperty("java.io.tmpdir"), "formula-bindings-check.json")));
        BBSSettings.modifiersEnabled.set(true);
        BuiltInModifierTypes.register(ModifierRegistry.INSTANCE);

        numericTracks();
        entityTracks();
        properties();
        poses();
        clips();

        if (failures > 0)
        {
            System.out.println(failures + " failure(s)");
            System.exit(1);
        }

        System.out.println("FormulaBindingsCheck ok");
    }
}
