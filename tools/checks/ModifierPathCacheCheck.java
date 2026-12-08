import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;

/**
 * Checks phase R4 of the modifiers audit: a parameter path is built once per instance and parameter and then handed back as
 * the same string, with the same text it always had; invalid inputs still give an empty path.
 */
public class ModifierPathCacheCheck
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

    public static void main(String[] args)
    {
        String first = ModifierKeyframePaths.path("shake-1", "amount");

        check("instances/shake-1/expanded/amount".equals(first), "the text of the path");
        check(first == ModifierKeyframePaths.path("shake-1", "amount"), "the same path is handed back");
        check(first == ModifierKeyframePaths.path(new String("shake-1"), new String("amount")), "equal strings give the same path");
        check("instances/shake-1/expanded/speed".equals(ModifierKeyframePaths.path("shake-1", "speed")), "another parameter of the instance");
        check("instances/glint-2/expanded/amount".equals(ModifierKeyframePaths.path("glint-2", "amount")), "the same parameter of another instance");
        check(ModifierKeyframePaths.path("", "amount").isEmpty() && ModifierKeyframePaths.path(null, "amount").isEmpty(), "no instance, no path");
        check(ModifierKeyframePaths.path("shake-1", "").isEmpty() && ModifierKeyframePaths.path("shake-1", null).isEmpty(), "no parameter, no path");

        /* Many instances: the cache starts over and keeps giving the right text */
        for (int i = 0; i < 5000; i++)
        {
            check(ModifierKeyframePaths.path("many-" + i, "amount").equals("instances/many-" + i + "/expanded/amount"), "path of many instances " + i);
        }

        check("instances/shake-1/expanded/amount".equals(ModifierKeyframePaths.path("shake-1", "amount")), "a path after the cache started over");

        System.out.println(failures == 0 ? "ModifierPathCacheCheck OK" : failures + " failure(s)");

        if (failures != 0)
        {
            System.exit(1);
        }
    }
}
