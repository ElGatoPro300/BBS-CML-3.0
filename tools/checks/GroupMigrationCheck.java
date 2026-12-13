import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.replays.ReplayGroupMigrator;

/** Checks how the groups of a 2.2 film reach 3.0: ids, paths, old folder names and leftovers. */
public final class GroupMigrationCheck
{
    private static final String G1 = "11111111-1111-1111-1111-111111111111";
    private static final String G2 = "22222222-2222-2222-2222-222222222222";
    private static final String GONE = "99999999-9999-9999-9999-999999999999";

    private static int failures;

    public static void main(String[] args)
    {
        ListType replays = new ListType();

        replays.add(replay(G1, true, ""));
        replays.add(replay(G2, true, G1));
        replays.add(replay("m1", false, G1 + "/" + G2));
        replays.add(replay("m2", false, G1));
        replays.add(replay("m3", false, "Zombies"));
        replays.add(replay("m4", false, GONE));
        replays.add(replay("m5", false, G1 + "/" + GONE));
        replays.add(replay("m6", false, ""));

        ReplayGroupMigrator.apply(replays);

        expect("the uuid becomes the uid", ((MapType) replays.get(0)).getString("uid").equals(G1) && !((MapType) replays.get(0)).has("uuid"));
        expect("members get a uid too", ((MapType) replays.get(2)).getString("uid").equals("m1"));
        expect("a group is still a group", ((MapType) replays.get(1)).getBool("is_group"));
        expect("a nested group keeps its path", ((MapType) replays.get(1)).getString("group").equals(G1));
        expect("a member keeps the path of its groups", ((MapType) replays.get(2)).getString("group").equals(G1 + "/" + G2));
        expect("a member of one group keeps it", ((MapType) replays.get(3)).getString("group").equals(G1));
        expect("an old folder name becomes a category", !((MapType) replays.get(4)).has("group") && ((MapType) replays.get(4)).getString("category").equals("Zombies"));
        expect("a uuid that was never a group is dropped", !((MapType) replays.get(5)).has("group") && !((MapType) replays.get(5)).has("category"));
        expect("a path with a missing group is dropped", !((MapType) replays.get(6)).has("group"));
        expect("a replay in no group is untouched", !((MapType) replays.get(7)).has("category"));

        if (failures > 0)
        {
            throw new IllegalStateException(failures + " check(s) failed");
        }

        System.out.println("GroupMigrationCheck passed");
    }

    private static MapType replay(String uuid, boolean group, String path)
    {
        MapType replay = new MapType();

        replay.putString("uuid", uuid);
        replay.putBool("is_group", group);

        if (!path.isEmpty())
        {
            replay.putString("group", path);
        }

        return replay;
    }

    private static void expect(String name, boolean condition)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAILED: " + name);
        }
    }
}
