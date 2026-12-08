import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/**
 * Checks phase R3 of the modifiers audit: the compact keyframe bank is gone, every path is under {@code expanded/}, and a save
 * made while the compact bank existed is read as it played. The channels of an instance that played the compact bank move to
 * the expanded bank (replacing what was there); the compact channels of the other instances were never seen and are dropped;
 * the field expressions follow the same rule; and nothing of the old bank is written back.
 */
public class ModifierCompactBankCheck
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

    private static void key(ModifierKeyframeMaps maps, String path, float value)
    {
        KeyframeChannel<Float> channel = (KeyframeChannel<Float>) maps.getOrCreate(path, KeyframeFactories.FLOAT);

        channel.insert(0F, value);
    }

    private static float value(ModifierKeyframeMaps maps, String path)
    {
        KeyframeChannel<?> channel = maps.get(path);

        return channel == null || channel.isEmpty() ? Float.NaN : ((Number) channel.interpolate(0F)).floatValue();
    }

    public static void main(String[] args)
    {
        KeyframeFactories.setup();

        check("instances/a/expanded/amount".equals(ModifierKeyframePaths.path("a", "amount")), "every path is in the expanded bank");
        check("amount".equals(ModifierKeyframePaths.extractParamId("instances/a/expanded/amount")), "the param of an expanded path");
        check("amount".equals(ModifierKeyframePaths.extractParamId("instances/a/compact/amount")), "a compact path is still read");

        /* A save of the time of the two banks: "a" played the compact bank, "b" the expanded one, "c" never chose */
        ModifierKeyframeMaps old = new ModifierKeyframeMaps("modifier_keyframes");

        key(old, "instances/a/compact/amount", 1F);
        key(old, "instances/a/expanded/amount", 2F);
        key(old, "instances/a/compact/speed", 3F);
        key(old, "instances/b/compact/amount", 4F);
        key(old, "instances/b/expanded/amount", 5F);
        key(old, "instances/c/compact/amount", 6F);
        key(old, "instances/c/expanded/speed", 7F);

        MapType data = (MapType) old.toData();
        MapType banks = new MapType();
        MapType expressions = new MapType();

        banks.putString("a", "compact");
        banks.putString("b", "expanded");
        data.put("__active_banks", banks);
        expressions.putString("instances/a/compact/phase", "1 + 1");
        expressions.putString("instances/b/compact/phase", "2 + 2");
        data.put("__expressions", expressions);

        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");

        maps.fromData(data);

        check(value(maps, "instances/a/expanded/amount") == 1F, "the compact bank an instance played replaces its expanded channel");
        check(value(maps, "instances/a/expanded/speed") == 3F, "a compact channel with nothing under it moves");
        check(value(maps, "instances/b/expanded/amount") == 5F, "an instance that played the expanded bank keeps it");
        check(value(maps, "instances/c/expanded/speed") == 7F, "an instance with no bank chosen played the expanded one");
        check(maps.get("instances/c/expanded/amount") == null, "the compact channel nobody played is dropped");
        check("1 + 1".equals(maps.getExpression("instances/a/expanded/phase")), "an expression of the compact bank it played moves");
        check(!maps.hasExpression("instances/b/expanded/phase"), "an expression of a compact bank never played is dropped");

        int[] compact = {0};

        maps.forEachPath((path) -> compact[0] += path.contains("/compact/") ? 1 : 0);

        check(compact[0] == 0, "no compact path is left in memory");

        MapType saved = (MapType) maps.toData();

        check(!saved.has("__active_banks"), "the active banks are not written any more");

        ModifierKeyframeMaps again = new ModifierKeyframeMaps("modifier_keyframes");

        again.fromData(saved);
        check(value(again, "instances/a/expanded/amount") == 1F && value(again, "instances/a/expanded/speed") == 3F, "a second load keeps what the first read");

        System.out.println(failures == 0 ? "ModifierCompactBankCheck OK" : failures + " failure(s)");

        if (failures != 0)
        {
            System.exit(1);
        }
    }
}
