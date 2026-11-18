import mchorse.bbs_mod.modifiers.trail.CopyVariantRoster;

import java.util.List;

/**
 * Checks the roster of the copies that have an animator variant (AO5b): the cap, who gets a place, the release of a copy that stops
 * differing, and the expiry of a copy that is not drawn any more.
 */
public class CopyVariantRosterCheck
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
        CopyVariantRoster<List<Integer>> roster = new CopyVariantRoster<>(2, 3L);

        check(roster.admit(List.of(1), 0L) && roster.admit(List.of(2), 0L), "the copies get a place while there is room");
        check(!roster.admit(List.of(3), 0L) && !roster.has(List.of(3)), "past the cap a copy gets none and keeps the baked pose");
        check(roster.admit(List.of(1), 1L) && roster.size() == 2, "a copy that has a place keeps it when it is drawn again");

        check(roster.release(List.of(1)) && !roster.release(List.of(1)), "a copy that stops differing gives its place back, once");
        check(roster.admit(List.of(3), 1L) && roster.has(List.of(3)), "and the next copy can take it");

        check(roster.expire(3L).isEmpty(), "within the grace period nothing expires");
        check(roster.admit(List.of(3), 4L), "a copy drawn again stays");

        List<List<Integer>> gone = roster.expire(5L);

        check(gone.equals(List.of(List.of(2))) && !roster.has(List.of(2)) && roster.has(List.of(3)), "a copy not drawn for more than the grace period loses its place");

        check(roster.admit(List.of(1, 0), 5L) && roster.has(List.of(1, 0)) && !roster.has(List.of(1)), "nested generators are told apart by the path of their indices");

        roster.clear();

        check(roster.size() == 0, "clearing empties it");
        check(!new CopyVariantRoster<List<Integer>>(0, 3L).admit(List.of(1), 0L), "a cap of zero admits none");

        if (failures > 0)
        {
            System.out.println(failures + " failure(s)");
            System.exit(1);
        }

        System.out.println("CopyVariantRosterCheck ok");
    }
}
