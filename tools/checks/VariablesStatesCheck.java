import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.variables.VariableTracks;
import mchorse.bbs_mod.forms.states.AnimationState;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/**
 * Checks (VT6) the local variables of an animation state: they are saved sparsely, read as {@code bbs.local.*} at the state time by
 * the expressions of the state, the globals come only from an attached film (read-only), and nothing throws without one.
 */
public class VariablesStatesCheck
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

    private static double amount(AnimationState state, float tick)
    {
        return ModifierParamResolver.resolveFloatHost(ModifierKeyframeContext.ANIMATION_STATE, state.modifierKeyframes, "m", "amount", tick, -1F);
    }

    public static void main(String[] args)
    {
        KeyframeFactories.setup();

        AnimationState state = new AnimationState("0");

        check(!state.toData().asMap().has("local_variables"), "a state with no variables writes no key");

        state.localVariables.addTrack("wave", 0).keyframes.insert(0F, 0D);
        state.localVariables.find("wave").keyframes.insert(20F, 10D);

        String path = ModifierKeyframePaths.path("m", state.modifierKeyframes.getActiveBank("m"), "amount");

        state.modifierKeyframes.setExpression(path, "1 + bbs.local.wave");

        check(near(amount(state, 20F), 11D) && near(amount(state, 10F), 6D), "an expression of the state reads its local at the state time");

        /* Saved and loaded */
        MapType data = state.toData().asMap();

        check(data.has("local_variables"), "a state with variables writes them");

        AnimationState copy = new AnimationState("1");

        copy.fromData(data);

        check(near(copy.localVariables.find("wave").sample(20D), 10D), "the variables load with the state");

        copy.fromData(new MapType());

        check(copy.localVariables.isEmpty(), "loading data without the key clears the variables");

        /* Globals: none without a film, read-only from an attached one */
        state.modifierKeyframes.setExpression(path, "bbs.global.g + 2");
        state.modifierKeyframes.clearExpressionIssues();

        check(near(amount(state, 0F), 2D) && state.modifierKeyframes.getExpressionIssues().contains("bbs.global.g"), "with no film a global reads 0 and is noted");

        VariableTracks globals = new VariableTracks("globals");

        globals.addTrack("g", 0).keyframes.insert(0F, 5D);
        state.attachFilm(() -> globals);

        check(near(amount(state, 0F), 7D), "with a film attached the global is read");
        check(state.localVariables.find("g") == null && globals.find("wave") == null, "neither store receives the other's tracks");

        System.out.println(failures == 0 ? "VariablesStatesCheck ok" : "VariablesStatesCheck FAILED (" + failures + ")");

        if (failures != 0)
        {
            System.exit(1);
        }
    }
}
