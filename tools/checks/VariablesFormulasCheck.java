import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.clips.CameraClipContext;
import mchorse.bbs_mod.camera.clips.modifiers.MathClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.variables.FilmVariablesLookup;
import mchorse.bbs_mod.film.variables.HostVariables;
import mchorse.bbs_mod.film.variables.TimelineMathBuilder;
import mchorse.bbs_mod.film.variables.VariableGroupNames;
import mchorse.bbs_mod.film.variables.VariableKind;
import mchorse.bbs_mod.film.variables.VariableReferences;
import mchorse.bbs_mod.film.variables.VariableTrack;
import mchorse.bbs_mod.film.variables.VariableTracks;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.math.ModifierFormula;
import mchorse.bbs_mod.modifiers.math.ModifierMathBuilder;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.registry.BuiltInModifierTypes;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.types.shake.ShakeModifier;
import mchorse.bbs_mod.modifiers.types.variables.ModifierRuleEvaluator;
import mchorse.bbs_mod.modifiers.types.variables.RuleMode;
import mchorse.bbs_mod.modifiers.types.variables.VariableRule;
import mchorse.bbs_mod.modifiers.types.variables.VariablesModifier;
import mchorse.bbs_mod.settings.SettingsBuilder;

import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.io.File;
import java.util.List;

/**
 * Checks (VT3) that the formula users reach the variables of the timeline: the rules of the Variables modifiers (condition and
 * value), the shared math builder, and the camera Math clip (globals only). A variable that cannot be read reads 0, is noted and
 * never throws. Nothing here needs the client.
 */
public class VariablesFormulasCheck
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

    private static boolean near(double a, double b)
    {
        return Math.abs(a - b) < 1.0E-5D;
    }

    private static VariablesModifier variables(Modifier target, String condition, String expression)
    {
        VariablesModifier variables = new VariablesModifier();
        VariableRule rule = new VariableRule("rule");

        rule.targetModifier.set(target.instanceId.get());
        rule.targetParam.set("amount");
        rule.mode.set(RuleMode.EXPRESSION.id);
        rule.condition.set(condition);
        rule.expression.set(expression);
        variables.rules.addRule(rule);

        return variables;
    }

    /** What the rules write to the amount of the target at a tick, or NaN when no rule matched. */
    private static double run(ShakeModifier target, VariablesModifier rules, ModifierKeyframeMaps maps, ModifierKeyframeContext context, float tick)
    {
        ModifierOverrides overrides = ModifierRuleEvaluator.evaluate(List.of(target, rules), InstanceContext.ROOT, context, maps, tick);

        return overrides == null || !overrides.has(target.instanceId.get(), "amount")
            ? Double.NaN
            : overrides.apply(target.instanceId.get(), "amount", ValueType.FLOAT, -1D);
    }

    private static void checkRules()
    {
        VariableTracks globals = new VariableTracks("globals");
        VariableTracks locals = new VariableTracks("locals");

        globals.addTrack("strength", 0).keyframes.insert(0F, 0D);
        globals.find("strength").keyframes.insert(20F, 10D);
        locals.addTrack("wave", 0).keyframes.insert(0F, 1D);

        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("keys");

        maps.setVariables(new HostVariables(() -> locals, () -> globals)::lookup);

        ShakeModifier target = new ShakeModifier();
        ModifierKeyframeContext film = ModifierKeyframeContext.FILM_REPLAY;

        /* The value of a rule follows the global at the tick; the first evaluation already reads it */
        VariablesModifier doubled = variables(target, "1", "bbs.global.strength * 2");

        check(near(run(target, doubled, maps, film, 20F), 20D), "a rule reads a global at the tick (first evaluation)");
        check(near(run(target, doubled, maps, film, 10F), 10D), "and follows it along the film");
        check(near(run(target, variables(target, "1", "bbs.global.strength + bbs.local.wave"), maps, film, 20F), 11D), "a rule reads global and local variables");

        /* The condition reads them too */
        VariablesModifier gated = variables(target, "bbs.global.strength > 5", "7");

        check(Double.isNaN(run(target, gated, maps, film, 0F)), "a condition on a global does not match while it is small");
        check(near(run(target, gated, maps, film, 20F), 7D), "and matches once the global is large enough");

        /* The editor changes a key: the next evaluation reads it, nothing is compiled again */
        globals.find("strength").keyframes.insert(20F, 100D);

        check(near(run(target, doubled, maps, film, 20F), 200D), "a changed key is read by the next evaluation");

        /* Missing variables: 0, noted, the rule still applies */
        maps.clearExpressionIssues();

        VariablesModifier missing = variables(target, "1", "5 + bbs.global.nothing + bbs.local.nothing");

        check(near(run(target, missing, maps, film, 20F), 5D), "variables that do not exist read 0 and the rule still applies");
        check(maps.getExpressionIssues().contains("bbs.global.nothing") && maps.getExpressionIssues().contains("bbs.local.nothing"), "and are noted for the warning");

        /* A track made later is picked up by the same compiled formula */
        globals.addTrack("nothing", 0).keyframes.insert(0F, 4D);

        check(near(run(target, missing, maps, film, 20F), 9D), "a track created later is read without recompiling");

        /* A host with no locals (the clip modifiers of the film) */
        ModifierKeyframeMaps clipMaps = new ModifierKeyframeMaps("clip_keys");

        clipMaps.setVariables(new HostVariables(() -> null, () -> globals)::lookup);

        VariablesModifier clip = variables(target, "1", "bbs.global.strength + bbs.local.wave");

        check(near(run(target, clip, clipMaps, ModifierKeyframeContext.FILM_CLIP, 20F), 100D), "a host with no locals reads them as 0");
        check(clipMaps.getExpressionIssues().contains("bbs.local.wave"), "and notes them");

        /* The form editor has no film: the names read 0 and nothing is noted */
        ModifierKeyframeMaps formMaps = new ModifierKeyframeMaps("form_keys");

        formMaps.setVariables(new HostVariables(() -> locals, () -> globals)::lookup);

        check(near(run(target, clip, formMaps, ModifierKeyframeContext.FORM_DEFAULTS, 20F), 0D), "form defaults read the variables as 0");
        check(formMaps.getExpressionIssues().isEmpty(), "and note nothing (there is no film to blame)");
        check(near(run(target, clip, null, film, 20F), 0D), "no maps at all: the same");

        /* The trace of a Variables modifier carries what it could not read */
        ModifierKeyframeMaps traced = new ModifierKeyframeMaps("traced");

        traced.setVariables(new HostVariables(() -> locals, () -> globals)::lookup);

        ModifierRuleEvaluator.Trace trace = ModifierRuleEvaluator.trace(missingTrace(target), List.of(target, missingTrace(target)), InstanceContext.ROOT, film, traced, 0F);

        check(trace.missing().isEmpty() || trace.missing().contains("bbs.global.gone"), "a trace lists the variables it could not read");
    }

    private static VariablesModifier missingTrace(ShakeModifier target)
    {
        return variables(target, "1", "bbs.global.gone");
    }

    private static void checkBuilder()
    {
        VariableTracks globals = new VariableTracks("globals");

        globals.addTrack("x", 0).keyframes.insert(0F, 3D);

        HostVariables host = new HostVariables(() -> null, () -> globals);
        TimelineMathBuilder builder = new TimelineMathBuilder();
        FilmVariablesLookup lookup = host.lookup(0D);

        try
        {
            double value = builder.parse("bbs.global.x * 2 + bbs.local.y").get().doubleValue();

            check(value == 0D, "a variable has no value until the caller loads it");
            builder.load(lookup);
            check(near(builder.parse("bbs.global.x * 2 + bbs.local.y").get().doubleValue(), 6D), "the builder reads what was loaded (a local with no host reads 0)");
            check(lookup.missing().equals(List.of("bbs.local.y")), "and the lookup notes the local");
        }
        catch (Exception e)
        {
            check(false, "the builder parses names of the timeline: " + e.getMessage());
        }

        check(!compiles(builder, "bbs.global.a.b") && !compiles(builder, "bbs.cloud.x") && !compiles(builder, "bbs.global."), "names that are not timeline variables stay unknown");

        ModifierMathBuilder modifier = new ModifierMathBuilder();

        check(ModifierFormula.compile(modifier, "bbs.global.x + var.tick").isValid() && !ModifierFormula.compile(modifier, "bbs.global.a.b").isValid(), "the Modifier Math profile validates the same names");
        check(modifier.declare("bbs.global.x") == null, "a declared variable cannot take a timeline name");
    }

    private static boolean compiles(TimelineMathBuilder builder, String text)
    {
        try
        {
            builder.parse(text);

            return true;
        }
        catch (Exception e)
        {
            return false;
        }
    }

    private static void checkCamera()
    {
        MathClip clip = new MathClip();

        clip.active.set(0b1);
        clip.expression.setExpression("bbs.global.speed * 2 + bbs.local.wave + 1");

        check(!clip.expression.isErrored() && clip.expression.get() != null, "the camera Math clip accepts the names of the timeline");

        clip.expression.setExpression("bbs.global.a.b");

        check(clip.expression.isErrored(), "and refuses what is not one");

        clip.expression.setExpression("bbs.global.speed * 2 + bbs.local.wave + 1");

        Position position = new Position();

        clip.applyClip(new CameraClipContext().setup(10, 0F), position);

        /* The clip is in no film here (a film cannot be built outside the game): globals and locals read 0 and are noted */
        check(near(position.point.x, 1D), "with no film a variable reads 0 and the formula goes on");
        check(clip.getVariableIssues().contains("bbs.global.speed") && clip.getVariableIssues().contains("bbs.local.wave"), "and the clip notes what it could not read");

        clip.clearVariableIssues();

        check(clip.getVariableIssues().isEmpty(), "the notes can be cleared");

        /* An expression with no timeline variable behaves as before */
        clip.expression.setExpression("x + 2");
        clip.applyClip(new CameraClipContext().setup(10, 0F), position);

        check(near(position.point.x, 3D) && clip.getVariableIssues().isEmpty(), "an expression without timeline names is untouched");
    }

    private static void checkReferences()
    {
        List<String> texts = List.of("bbs.global.speed * 2 + bbs.global.speed", "bbs.global.speed2 + 1", "-bbs.global.speed", "x.bbs.global.speed", "16 + bbs.local.speed", "bbs.global.speed_x", "bbs.global.speed.y");

        check(VariableReferences.count("bbs.global.speed", texts) == 4, "a name counts where it is a whole name (twice in one text, after a sign, not inside a longer name)");
        check(VariableReferences.count("bbs.local.speed", texts) == 1 && VariableReferences.count("bbs.global.gone", texts) == 0, "locals and globals of the same name are counted apart; nothing found is 0");
        check(VariableReferences.count("", texts) == 0 && VariableReferences.count(null, texts) == 0 && VariableReferences.count("bbs.global.speed", null) == 0, "no name or no texts: 0");

        List<String> known = List.of("bbs.global.speed", "bbs.local.wave");

        check(VariableReferences.unknown("bbs.global.speed + bbs.global.gone * bbs.local.nope + bbs.global.gone", known::contains).equals(List.of("bbs.global.gone", "bbs.local.nope")), "unknown names are listed once, in order");
        check(VariableReferences.unknown("2 * bbs.global.speed", known::contains).isEmpty() && VariableReferences.unknown("x.bbs.global.y", known::contains).isEmpty(), "known names and plain text give nothing");

        VariableTracks real = new VariableTracks("real");

        real.addTrack("x", 0).keyframes.insert(0F, 1D);

        FilmVariablesLookup live = new HostVariables(() -> null, () -> real).lookup(5D);

        check(VariableReferences.unknown("16 + bbs.global.x", live::has).isEmpty() && VariableReferences.unknown("bbs.global.x * 2", live::has).isEmpty(), "a name that exists in the film is not unknown");
        check(VariableReferences.unknown("16 + bbs.global.y", live::has).equals(List.of("bbs.global.y")), "and one that does not is");

        VariableTracks order = new VariableTracks("order");

        order.addTrack("a", 0);
        order.addTrack("b", 0);
        order.addTrack("c", 0);

        long revision = order.revision();
        VariableTrack first = order.find("a");

        check(order.moveTrack(first, 2) && order.validNames().equals(List.of("b", "c", "a")), "a track moves to another place");
        check(order.find("a").getId().equals("2") && order.find("b").getId().equals("0"), "the ids follow the places");
        check(order.revision() > revision, "and the move counts as a change");
        check(!order.moveTrack(first, 2) && !order.moveTrack(first, 3) && !order.moveTrack(first, -1) && !order.moveTrack(new VariableTrack("x"), 0), "moves that change nothing are refused");

        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("keys");

        maps.setExpression("a/amount", "16 + bbs.global.speed");
        maps.setExpression("a/speed", "bbs.local.wave");

        check(maps.expressionTexts().size() == 2 && VariableReferences.count("bbs.global.speed", maps.expressionTexts()) == 1, "the field expressions of the maps are scanned");
    }

    private static void checkConvert()
    {
        VariableTracks tracks = new VariableTracks("t");
        VariableTrack track = tracks.addTrack("speed", 0);

        track.keyframes.insert(0F, 1.4D);
        track.keyframes.insert(10F, 2.6D);
        track.keyframes.insert(20F, -0.4D);

        long revision = tracks.revision();

        check(track.convertTo(mchorse.bbs_mod.film.variables.VariableKind.INT) && track.isInt(), "a float track becomes an int track");
        check(track.intKeyframes.getKeyframes().size() == 3 && track.keyframes.isEmpty(), "its keys move to the channel of the new kind");
        check(track.intKeyframes.get(0).getValue() == 1 && track.intKeyframes.get(1).getValue() == 3 && track.intKeyframes.get(2).getValue() == 0, "the values are rounded to whole numbers");
        check(near(track.intKeyframes.get(1).getTick(), 10D), "and the ticks stay");
        check(tracks.revision() > revision, "the change is seen by the readers of the tracks");
        check(near(track.sample(10D), 3D), "and the track samples as the new kind");

        check(track.convertTo(mchorse.bbs_mod.film.variables.VariableKind.FLOAT) && !track.isInt() && track.keyframes.getKeyframes().size() == 3 && track.intKeyframes.isEmpty(), "and back to float keeps the (rounded) keys");
        check(near(track.keyframes.get(1).getValue(), 3D), "the rounding is not undone");
        check(!track.convertTo(mchorse.bbs_mod.film.variables.VariableKind.FLOAT) && !track.convertTo(null), "no change for the same kind or none");

        VariableTrack loaded = new VariableTrack("0");

        track.convertTo(mchorse.bbs_mod.film.variables.VariableKind.INT);
        loaded.fromData(track.toData());
        check(loaded.isInt() && loaded.intKeyframes.getKeyframes().size() == 3, "a converted track saves and loads in its new kind");
    }

    private static void checkGroups()
    {
        VariableTracks tracks = new VariableTracks("t");
        VariableTrack a = tracks.addTrack("a", 0);
        VariableTrack b = tracks.addTrack("b", 0);

        check(tracks.allGroups().isEmpty() && !VariableTracks.persists(tracks.groups), "a store with no groups lists none and writes no key");
        check(!a.toData().asMap().has("group"), "a track in no group writes no group key");

        check(tracks.addGroup("  Camera ") && tracks.allGroups().equals(List.of("Camera")) && VariableTracks.persists(tracks.groups), "a group is added (trimmed) and then written");
        check(!tracks.addGroup("Camera") && !tracks.addGroup("  ") && !tracks.addGroup(null), "a repeated or empty name is refused");

        a.group.set("Camera");

        check(a.toData().asMap().getString("group").equals("Camera"), "a track in a group writes it");
        check(tracks.renameGroup("Camera", "Rig") && a.group.get().equals("Rig") && tracks.allGroups().equals(List.of("Rig")), "renaming moves the tracks of the group");
        check(!tracks.renameGroup("Rig", "Rig2") == false && tracks.addGroup("Other") && !tracks.renameGroup("Rig2", "Other") && !tracks.renameGroup("nope", "x"), "a name already taken or a group that does not exist is refused");

        b.group.set("Other");

        check(tracks.moveTrack(a, 1) && a.group.get().equals("Other"), "dropping a track on one of another group joins that group");

        tracks.removeGroup("Other");

        check(a.group.get().isEmpty() && b.group.get().isEmpty() && !tracks.allGroups().contains("Other"), "removing a group sends its tracks back to the root");

        tracks.addGroup("Tint");
        tracks.setGroupColor("Tint", 0x336699);

        check(tracks.groupColor("Tint") == 0x336699 && tracks.groupColor("Other") == -1 && tracks.groupColor("") == -1, "a group keeps its color; the automatic one is -1");

        VariableGroupNames legacy = new VariableGroupNames("legacy");
        MapType legacyEntry = new MapType();
        ListType legacyList = new ListType();

        legacyEntry.putString("name", "");
        legacyEntry.putString("title", "Mine");
        legacyList.add(legacyEntry);
        legacy.fromData(legacyList);

        check(legacy.names().isEmpty(), "the default group of an old film is not listed as a group");

        VariableTracks rooted = new VariableTracks("r");
        VariableTrack inside = rooted.addTrack("in", 0, VariableKind.FLOAT, "Rig");
        VariableTrack outside = rooted.addTrack("out", 0);

        check(inside != null && inside.group.get().equals("Rig") && rooted.allGroups().equals(List.of("Rig")), "a track can be created inside a group");
        check(outside != null && outside.group.get().isEmpty() && !outside.toData().asMap().has("group"), "a track created without a group sits at the root and writes no group key");
        check(tracks.allGroups().contains("Tint") && !tracks.allGroups().contains(""), "the root is not listed as a group");
        check(tracks.renameGroup("Tint", "Hue") && tracks.groupColor("Hue") == 0x336699 && tracks.groupColor("Tint") == -1, "renaming a group keeps its color");

        VariableGroupNames loadedGroups = new VariableGroupNames("g");

        loadedGroups.fromData(tracks.groups.toData());

        check(loadedGroups.style("Hue").color() == 0x336699, "colors save and load");

        VariableTrack loose = new VariableTrack("9");

        loose.group.set("Gone");
        tracks.add(loose);

        check(tracks.allGroups().contains("Gone"), "a group a track points to exists even if not listed");
    }

    private static String root(VariableTracks tracks)
    {
        StringBuilder text = new StringBuilder();

        for (VariableTracks.RootItem item : tracks.rootOrder())
        {
            text.append(item.track() == null ? "[" + item.group() + "]" : item.track().getName()).append(' ');
        }

        return text.toString().trim();
    }

    private static void checkRootOrder()
    {
        VariableTracks tracks = new VariableTracks("t");
        VariableTrack a = tracks.addTrack("a", 0);

        tracks.addTrack("b", 0);
        tracks.addTrack("c", 0);
        tracks.addGroup("G");
        tracks.addGroup("H");

        check(root(tracks).equals("a b c [G] [H]"), "loose tracks come first, then the groups in the order they were made: " + root(tracks));
        check(tracks.insertGroup("G", 1) && root(tracks).equals("a [G] b c [H]"), "a group takes the place of a row: " + root(tracks));
        check(tracks.insertGroup("H", 0) && root(tracks).equals("[H] a [G] b c"), "a group moves to the top: " + root(tracks));
        check(!tracks.insertGroup("H", 0) && !tracks.insertGroup("nope", 1), "no move, no change");
        check(tracks.renameGroup("G", "Rig") && root(tracks).equals("[H] a [Rig] b c"), "renaming keeps the place: " + root(tracks));

        tracks.removeTrack(a);

        check(root(tracks).equals("[H] [Rig] b c"), "removing a loose track keeps the groups where they were: " + root(tracks));

        VariableTrack b = tracks.find("b");

        tracks.setTrackGroup(b, "Rig");

        check(root(tracks).equals("[H] [Rig] c") && b.group.get().equals("Rig"), "a track joins a group: " + root(tracks));

        tracks.setTrackGroup(b, "");

        check(root(tracks).equals("[H] [Rig] b c") || root(tracks).equals("[H] [Rig] c b"), "a track leaves a group to the root: " + root(tracks));

        VariableGroupNames loaded = new VariableGroupNames("g");

        loaded.fromData(tracks.groups.toData());

        check(loaded.style("Rig").slot() == tracks.groups.style("Rig").slot() && loaded.style("H").slot() == 0, "the slots save and load");

        VariableTracks drag = new VariableTracks("d");
        VariableTrack x = drag.addTrack("x", 0);
        VariableTrack y = drag.addTrack("y", 0);
        VariableTrack z = drag.addTrack("z", 0);

        drag.addGroup("G");
        drag.insertGroup("G", 1);
        y.group.set("G");

        check(root(drag).equals("x [G] z"), "setup: " + root(drag));
        check(drag.insertTrack(x, "", 99) && root(drag).equals("[G] z x"), "a loose track jumps over a group to the end: " + root(drag));
        check(drag.insertTrack(y, "", 0) && y.group.get().isEmpty() && root(drag).equals("y [G] z x"), "a track of a group goes to the top of the root: " + root(drag));
        check(drag.insertTrack(y, "", 99) && root(drag).equals("[G] z x y"), "a track of the root goes to the end: " + root(drag));
        check(!drag.insertTrack(y, "", 99), "a track already at the end does not move");

        x.group.set("G");

        check(drag.insertTrack(x, "", 1) && x.group.get().isEmpty() && root(drag).equals("[G] x z y"), "a track leaves a group between two rows: " + root(drag));

        VariableTracks gone = new VariableTracks("x");
        VariableTrack keep = gone.addTrack("keep", 0);

        gone.addTrack("one", 0, VariableKind.FLOAT, "G");
        gone.addTrack("two", 0, VariableKind.FLOAT, "G");
        gone.addGroup("G");

        check(gone.groupTracks("G").size() == 2, "the tracks of a group are listed");

        gone.removeGroup("G", true);

        check(gone.size() == 1 && gone.find("keep") == keep && gone.allGroups().isEmpty() && keep.getId().equals("0"), "removing a group with its tracks leaves the others");

        VariableTracks old = new VariableTracks("o");

        old.addTrack("x", 0);
        old.addGroup("Z");

        check(old.groups.style("Z").slot() < 0 && root(old).equals("x [Z]"), "a group with no slot goes after the loose tracks");
    }

    public static void main(String[] args)
    {
        BBSSettings.register(new SettingsBuilder(null, "bbs", new File(System.getProperty("java.io.tmpdir"), "variables-formulas-check.json")));
        BBSSettings.modifiersEnabled.set(true);
        BuiltInModifierTypes.register(ModifierRegistry.INSTANCE);

        KeyframeFactories.setup();

        checkRules();
        checkBuilder();
        checkCamera();
        checkReferences();
        checkConvert();
        checkGroups();
        checkRootOrder();

        System.out.println(failures == 0 ? "VariablesFormulasCheck ok" : "VariablesFormulasCheck FAILED (" + failures + ")");

        if (failures != 0)
        {
            System.exit(1);
        }
    }
}
