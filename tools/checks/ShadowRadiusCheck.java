import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.replays.ShadowRadiusMigration;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

public class ShadowRadiusCheck
{
    public static void main(String[] args)
    {
        KeyframeFactories.setup();

        KeyframeChannel<Float> x = new KeyframeChannel<>("shadow_size", KeyframeFactories.FLOAT);

        x.insert(0F, 1F);
        x.insert(10F, 3F);

        MapType tracks = new MapType();
        MapType replay = new MapType();

        tracks.put("shadow_size", x.toData());
        replay.putFloat("shadow_size_z", 2F);
        replay.put("keyframes", tracks);

        MapType result = ShadowRadiusMigration.migrate(replay).asMap().getMap("keyframes");
        MapType channel = result.getMap("shadow_size");
        ListType last = channel.getList("keyframes").get(1).asMap().getList("value");

        check(channel.getString("type").equals("vector2f"), "type");
        check(last.getFloat(0) == 3F && last.getFloat(1) == 2F, "values");
        check(tracks.getMap("shadow_size").getString("type").equals("float"), "the source is not touched");

        MapType again = new MapType();

        again.put("keyframes", result);
        check(ShadowRadiusMigration.migrate(again) == again, "joined data is left as it is");
        System.out.println("Shadow radius checks passed");
    }

    private static void check(boolean ok, String message)
    {
        if (!ok)
        {
            throw new AssertionError(message);
        }
    }
}
