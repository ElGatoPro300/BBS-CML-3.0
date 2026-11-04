import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.variables.FilmVariablesLookup;
import mchorse.bbs_mod.film.variables.HostVariables;
import mchorse.bbs_mod.film.variables.VariableKind;
import mchorse.bbs_mod.film.variables.VariableTrack;
import mchorse.bbs_mod.film.variables.VariableTracks;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.math.FieldExpression;
import mchorse.bbs_mod.modifiers.math.FieldExpressionLiterals;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.List;
import java.util.Set;

/**
 * Checks (VT3f) the field expressions of the modifier parameters in the domain: the last numeric literal of a text, the
 * expression with the variables of the timeline, the expressions saved sparsely in the keyframe maps, the expression that
 * drives a parameter and makes its keys be ignored, the variables of a host following the tracks, and the cases that give 0
 * without an exception. Nothing here needs the client.
 */
public class VariablesExpressionsCheck
{
    private static final String ID = "instance-a";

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

    private static void checkLiterals()
    {
        FieldExpressionLiterals.Literal sum = FieldExpressionLiterals.last("16 + bbs.global.variable_de_ejemplo");

        check(sum != null && sum.start() == 0 && sum.end() == 2 && near(sum.value(), 16D), "the literal before a variable is the last one");
        check(FieldExpressionLiterals.add("16 + bbs.global.x", 1D).equals("17 + bbs.global.x"), "a step changes the 16 and keeps the rest");
        check(FieldExpressionLiterals.add("bbs.global.x * 0.5", 0.25D).equals("bbs.global.x * 0.75"), "a decimal literal at the end");
        check(FieldExpressionLiterals.add("bbs.global.x * 0.5", -1D).equals("bbs.global.x * -0.5"), "a literal can go negative");
        check(FieldExpressionLiterals.add("2 * 3 + 4", 1D).equals("2 * 3 + 5"), "the last of several literals");
        check(FieldExpressionLiterals.add("16 - 3", 1D).equals("16 - 2"), "after a subtraction dragging up makes the result larger");
        check(FieldExpressionLiterals.add("16 - 3", 5D).equals("16 + 2"), "and passing zero turns the subtraction into an addition");
        check(FieldExpressionLiterals.add("bbs.global.x + 2", -3D).equals("bbs.global.x - 1"), "and an addition into a subtraction");
        check(near(FieldExpressionLiterals.offset("bbs.global.x - 3"), -3D) && near(FieldExpressionLiterals.offset("bbs.global.x + 3"), 3D) && near(FieldExpressionLiterals.offset("16 + bbs.global.x"), 16D) && near(FieldExpressionLiterals.offset("bbs.global.x * 2"), 2D), "the value a drag edits has the sign of its operator");
        check(FieldExpressionLiterals.add("-5 + bbs.local.a", 2D).equals("-3 + bbs.local.a"), "a sign at the start belongs to the literal");
        check(FieldExpressionLiterals.add("4 * -2", 1D).equals("4 * -1"), "a sign after an operator belongs to the literal");
        check(FieldExpressionLiterals.add("max(bbs.global.x, 10)", 5D).equals("max(bbs.global.x, 15)"), "a literal inside a call");
        check(FieldExpressionLiterals.add("(3 + bbs.global.x)", 1D).equals("(4 + bbs.global.x)"), "a literal inside parentheses");
        check(FieldExpressionLiterals.add("7", 1D).equals("8") && FieldExpressionLiterals.add("7.5", 0.5D).equals("8"), "a plain number is one literal");
        check(FieldExpressionLiterals.add(".25 + bbs.global.x", 0.25D).equals("0.5 + bbs.global.x"), "a literal that starts with a dot");

        check(FieldExpressionLiterals.last("bbs.global.x") == null && near(FieldExpressionLiterals.offset("bbs.global.x"), 0D), "no literal: the drag value is 0");
        check(FieldExpressionLiterals.add("bbs.global.x", 1D).equals("bbs.global.x + 1") && FieldExpressionLiterals.add("bbs.global.x", -1.5D).equals("bbs.global.x - 1.5"), "no literal: a drag adds a sum or a subtraction at the end");
        check(FieldExpressionLiterals.set("bbs.global.x", 0D).equals("bbs.global.x") && FieldExpressionLiterals.set("bbs.global.x + 4", 0D).equals("bbs.global.x + 0"), "a value of 0 adds nothing to a text with no literal, and keeps the one that is there");
        check(FieldExpressionLiterals.set("math.sin(bbs.global.x) ", 2D).equals("math.sin(bbs.global.x) + 2") && FieldExpressionLiterals.set("bbs.global.x*bbs.local.y", -2D).equals("bbs.global.x*bbs.local.y - 2"), "the added term follows the whole expression");
        check(FieldExpressionLiterals.add(FieldExpressionLiterals.add("bbs.global.x", 1D), 1D).equals("bbs.global.x + 2"), "the next drag edits the term that was added");
        check(FieldExpressionLiterals.last("bbs.global.x2") == null && FieldExpressionLiterals.last("bbs.local.a1 + bbs.global.b22") == null, "a number inside a name is no literal");
        check(FieldExpressionLiterals.add("bbs.global.x2 + 3", 1D).equals("bbs.global.x2 + 4"), "a name with a number does not hide the literal after it");
        check(FieldExpressionLiterals.last("") == null && FieldExpressionLiterals.last(null) == null, "empty text has no literal");
        check(FieldExpressionLiterals.format(17D).equals("17") && FieldExpressionLiterals.format(0.1D + 0.2D).equals("0.3") && FieldExpressionLiterals.format(-0.0001D).equals("0"), "literals are written with up to three decimals");

        check(FieldExpressionLiterals.isPlainNumber("12.5") && FieldExpressionLiterals.isPlainNumber(" -3 ") && !FieldExpressionLiterals.isPlainNumber("2*3") && !FieldExpressionLiterals.isPlainNumber("") && !FieldExpressionLiterals.isPlainNumber(null), "what is a plain number");
        check(FieldExpressionLiterals.hasName("16 + bbs.global.x") && FieldExpressionLiterals.hasName("sin(3)") && !FieldExpressionLiterals.hasName("2 * (3 + 4)"), "what names something (an expression) and what is plain arithmetic");
    }

    private static VariableTracks globalsWithStrength()
    {
        VariableTracks globals = new VariableTracks("globals");
        VariableTrack strength = globals.addTrack("strength", 0);

        strength.keyframes.insert(0F, 0D);
        strength.keyframes.insert(20F, 10D);

        return globals;
    }

    private static void checkExpression()
    {
        VariableTracks globals = globalsWithStrength();
        VariableTracks locals = new VariableTracks("locals");
        VariableTrack steps = locals.addTrack("steps", VariableKind.INT);

        steps.intKeyframes.insert(0F, 2);

        HostVariables host = new HostVariables(() -> locals, () -> globals);
        FilmVariablesLookup at20 = host.lookup(20D);

        check(near(new FieldExpression("16 + bbs.global.strength").evaluate(at20, 20D), 26D), "an expression reads a global at the tick");
        check(near(new FieldExpression("16 + bbs.global.strength").evaluate(host.lookup(0D), 0D), 16D), "and at another tick");
        check(near(new FieldExpression("bbs.global.strength * 0.5 + bbs.local.steps").evaluate(at20, 20D), 7D), "it reads global and local variables, an int track as a number");
        check(near(new FieldExpression("max(bbs.global.strength, 4) + var.tick").evaluate(at20, 20D), 30D), "functions of the profile and var.tick work");
        check(near(new FieldExpression("12").evaluate(at20, 20D), 12D), "a plain number is an expression too");

        FieldExpression bad = new FieldExpression("16 +");

        check(!bad.isValid() && bad.evaluate(at20, 20D) == 0D, "an expression that does not parse reads 0");
        check(new FieldExpression("sqrt(0 - 1)").evaluate(at20, 20D) == 0D && new FieldExpression("10 ^ 400").evaluate(at20, 20D) == 0D, "a result that is not finite reads 0");

        FilmVariablesLookup fresh = host.lookup(20D);
        double missing = new FieldExpression("5 + bbs.global.nothing").evaluate(fresh, 20D);

        check(near(missing, 5D) && fresh.missing().contains("bbs.global.nothing"), "a variable that is not there reads 0 and is noted");
        check(new FieldExpression("bbs.local.strength").evaluate(at20, 20D) == 0D, "a global is not read as a local");

        /* The same text evaluated at two ticks gives two values: nothing is kept from the last evaluation */
        FieldExpression twice = new FieldExpression("bbs.global.strength");

        check(near(twice.evaluate(host.lookup(0D), 0D), 0D) && near(twice.evaluate(host.lookup(10D), 10D), 5D) && near(twice.evaluate(host.lookup(20D), 20D), 10D), "one expression follows the variable through the ticks");
    }

    private static String pathOf(ModifierKeyframeMaps maps, String param)
    {
        return ModifierKeyframePaths.path(ID, maps.getActiveBank(ID), param);
    }

    private static void checkMaps()
    {
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("keys");
        String path = pathOf(maps, "amount");

        check(!maps.hasExpression(path) && maps.getExpression(path).isEmpty(), "a parameter has no expression until it is given one");
        check(!maps.toData().asMap().has("__expressions"), "no expressions, no key in the data");

        maps.setExpression(path, "  16 + bbs.global.x ");

        check(maps.hasExpression(path) && maps.getExpression(path).equals("16 + bbs.global.x"), "an expression is stored trimmed");

        MapType data = maps.toData().asMap();

        check(data.has("__expressions") && data.getMap("__expressions").getString(path).equals("16 + bbs.global.x"), "an expression is saved by the path of its parameter");

        ModifierKeyframeMaps restored = new ModifierKeyframeMaps("keys");

        restored.fromData(data);

        check(restored.getExpression(path).equals("16 + bbs.global.x"), "an expression loads");
        check(restored.toData().equals(data), "the maps save again as they were loaded");

        maps.setExpression(path, "");

        check(!maps.hasExpression(path) && !maps.toData().asMap().has("__expressions"), "an empty text removes the expression and the key");
        check(!new ModifierKeyframeMaps("keys").toData().asMap().has("__expressions"), "maps without expressions save what they saved before");

        /* Maps saved before the expressions load unchanged, and reloading clears the ones that were there */
        ModifierKeyframeMaps old = new ModifierKeyframeMaps("keys");

        old.setExpression(path, "3 + bbs.local.a");
        old.fromData(new MapType());

        check(!old.hasExpression(path), "loading data without the key leaves no expressions behind");

        MapType junk = new MapType();
        MapType expressions = new MapType();

        expressions.putString("blank", "   ");
        expressions.putInt("number", 4);
        junk.put("__expressions", expressions);
        old.fromData(junk);

        check(!old.hasExpression("blank") && !old.hasExpression("number"), "blank or non-text entries are not loaded");
        check(old.get("__expressions") == null, "the reserved key is not a channel");
    }

    private static void checkResolve()
    {
        VariableTracks globals = globalsWithStrength();
        VariableTracks locals = new VariableTracks("locals");
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("keys");
        HostVariables host = new HostVariables(() -> locals, () -> globals);

        maps.setVariables(host::lookup);

        String path = pathOf(maps, "amount");

        /* The parameter has keys: 2 at tick 0, 8 at tick 20 */
        @SuppressWarnings("unchecked")
        KeyframeChannel<Float> keys = (KeyframeChannel<Float>) maps.getOrCreate(path, KeyframeFactories.FLOAT);

        keys.insert(0F, 2F);
        keys.insert(20F, 8F);

        float keyed = ModifierParamResolver.resolveFloatHost(ModifierKeyframeContext.FILM_REPLAY, maps, ID, "amount", 20F, 1F);

        check(near(keyed, 8D), "without an expression the keys drive the parameter");

        maps.setExpression(path, "16 + bbs.global.strength");

        check(near(ModifierParamResolver.resolveFloatHost(ModifierKeyframeContext.FILM_REPLAY, maps, ID, "amount", 20F, 1F), 26D), "with an expression it drives the parameter and its keys are ignored");
        check(near(ModifierParamResolver.resolveFloatHost(ModifierKeyframeContext.FILM_REPLAY, maps, ID, "amount", 0F, 1F), 16D), "it follows the variable at the tick it is asked for");
        check(near(ModifierParamResolver.resolveFloatHost(ModifierKeyframeContext.FILM_REPLAY, maps, ID, "amount", 10.5F, 1F), 21.25D), "the fraction of a tick counts");
        check(ModifierParamResolver.resolveInt(ModifierKeyframeContext.FILM_REPLAY, maps, null, ID, "amount", 10F, 1) == 21, "an int parameter converts the final value");
        check(near(ModifierParamResolver.resolveFloatHost(ModifierKeyframeContext.FORM_DEFAULTS, maps, ID, "amount", 20F, 1F), 1D), "the form editor (no film) stays numeric");
        check(ModifierParamResolver.resolveFloatHost(ModifierKeyframeContext.FILM_REPLAY, null, ID, "amount", 20F, 1F) == 1F, "no maps: the form value");

        /* Another parameter of the same modifier is not touched */
        check(near(ModifierParamResolver.resolveFloatHost(ModifierKeyframeContext.FILM_REPLAY, maps, ID, "speed", 20F, 3F), 3D), "only the parameter with the expression follows it");

        /* The variable changes: the next read follows without anyone asking */
        globals.find("strength").keyframes.insert(20F, 100D);

        check(near(ModifierParamResolver.resolveFloatHost(ModifierKeyframeContext.FILM_REPLAY, maps, ID, "amount", 20F, 1F), 116D), "a change of the variable is read at once");

        /* Clearing the expression brings the keys back */
        maps.setExpression(path, "");

        check(near(ModifierParamResolver.resolveFloatHost(ModifierKeyframeContext.FILM_REPLAY, maps, ID, "amount", 20F, 1F), 8D), "clearing the expression restores the keys");

        /* Invalid expressions and absent variables: 0, noted, no exception */
        maps.clearExpressionIssues();
        maps.setExpression(path, "16 +");

        check(ModifierParamResolver.resolveFloatHost(ModifierKeyframeContext.FILM_REPLAY, maps, ID, "amount", 20F, 1F) == 0F, "an invalid expression reads 0");
        check(maps.getExpressionIssues().contains("16 +"), "and is noted");

        maps.clearExpressionIssues();
        maps.setExpression(path, "4 + bbs.global.gone");

        check(near(ModifierParamResolver.resolveFloatHost(ModifierKeyframeContext.FILM_REPLAY, maps, ID, "amount", 20F, 1F), 4D) && maps.getExpressionIssues().contains("bbs.global.gone"), "an absent variable reads 0 and is noted");

        maps.clearExpressionIssues();

        check(maps.getExpressionIssues().isEmpty(), "the issues can be cleared");

        /* Maps with no host variables: the names read 0 */
        ModifierKeyframeMaps alone = new ModifierKeyframeMaps("alone");

        alone.setExpression(pathOf(alone, "amount"), "7 + bbs.global.strength");

        check(near(ModifierParamResolver.resolveFloatHost(ModifierKeyframeContext.FILM_REPLAY, alone, ID, "amount", 20F, 1F), 7D), "with no host the variables read 0");
    }

    private static void checkHost()
    {
        VariableTracks globals = globalsWithStrength();
        VariableTracks locals = new VariableTracks("locals");
        VariableTracks other = new VariableTracks("other");
        VariableTracks[] current = {globals};

        locals.addTrack("wave", 0).keyframes.insert(0F, 1D);
        other.addTrack("strength", 0).keyframes.insert(0F, 99D);

        HostVariables host = new HostVariables(() -> locals, () -> current[0]);

        check(near(host.lookup(20D).value("bbs.global.strength"), 10D) && near(host.lookup(20D).value("bbs.local.wave"), 1D), "a host reads its locals and its globals");
        check(host.lookup(20D) == host.lookup(20D), "the same tick gives the same lookup while nothing changes");

        long before = globals.revision();

        globals.find("strength").keyframes.insert(20F, 50D);

        check(globals.revision() > before, "a change of a key counts as a change of the tracks");
        check(near(host.lookup(20D).value("bbs.global.strength"), 50D), "the host reads the new value");

        locals.addTrack("added", 0).keyframes.insert(0F, 3D);

        check(near(host.lookup(20D).value("bbs.local.added"), 3D), "a track added later is read");

        locals.rename(locals.find("added"), "renamed");

        check(host.lookup(20D).value("bbs.local.added") == 0D && near(host.lookup(20D).value("bbs.local.renamed"), 3D), "a renamed track is read by its new name");

        current[0] = other;

        check(near(host.lookup(20D).value("bbs.global.strength"), 99D), "a host moved to another film reads that film's globals");

        current[0] = null;

        check(host.lookup(20D).value("bbs.global.strength") == 0D, "a host in no film has no globals");
        check(near(host.lookup(20D).value("bbs.local.wave"), 1D), "but keeps its locals");
        check(List.of("bbs.global.strength").equals(host.lookup(20D).missing()) || host.lookup(20D).missing().contains("bbs.global.strength"), "and notes the globals it could not read");
    }

    public static void main(String[] args)
    {
        KeyframeFactories.setup();

        checkLiterals();
        checkExpression();
        checkMaps();
        checkResolve();
        checkHost();

        System.out.println(failures == 0 ? "VariablesExpressionsCheck ok" : "VariablesExpressionsCheck FAILED (" + failures + ")");

        if (failures != 0)
        {
            System.exit(1);
        }
    }
}
