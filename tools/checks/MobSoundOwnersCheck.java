import mchorse.bbs_mod.film.capture.MobSoundFilter;
import mchorse.bbs_mod.film.capture.SoundDedup;
import mchorse.bbs_mod.film.capture.SoundOwners;

import java.util.List;

/** Checks who owns a sound: the closest captured entity, never the player who records, once per tick. */
public final class MobSoundOwnersCheck
{
    private static int failures;

    public static void main(String[] args)
    {
        List<SoundOwners.Candidate> candidates = List.of(
            new SoundOwners.Candidate(1, 0D, 0D, 0D),
            new SoundOwners.Candidate(2, 10D, 0D, 0D)
        );

        expect("closest wins", SoundOwners.nearest(9D, 0D, 0D, candidates, null) == 2);
        expect("near the first", SoundOwners.nearest(1D, 0D, 0D, candidates, null) == 1);
        expect("too far has no owner", SoundOwners.nearest(5D, 0D, 0D, candidates, null) == -1);
        expect("edge counts", SoundOwners.nearest(3D, 0D, 0D, candidates, null) == 1);
        expect("height counts", SoundOwners.nearest(0D, 4D, 0D, candidates, null) == -1);

        SoundOwners.Candidate player = new SoundOwners.Candidate(-5, 0.5D, 0D, 0D);

        expect("the player that is closer takes the sound", SoundOwners.nearest(0.6D, 0D, 0D, candidates, player) == -1);
        expect("a farther player does not", SoundOwners.nearest(-0.2D, 0D, 0D, candidates, new SoundOwners.Candidate(-5, 2D, 0D, 0D)) == 1);
        expect("nothing near, nothing taken", SoundOwners.nearest(50D, 0D, 0D, List.of(), player) == -1);

        SoundDedup dedup = new SoundDedup();

        expect("first is accepted", dedup.accept(5, 1, "entity.cow.ambient"));
        expect("same again is dropped", !dedup.accept(5, 1, "entity.cow.ambient"));
        expect("other entity is accepted", dedup.accept(5, 2, "entity.cow.ambient"));
        expect("other sound is accepted", dedup.accept(5, 1, "entity.cow.hurt"));
        expect("next tick is accepted", dedup.accept(6, 1, "entity.cow.ambient"));

        expect("hostile is an entity category", MobSoundFilter.isEntityCategory("HOSTILE"));
        expect("players is an entity category", MobSoundFilter.isEntityCategory("PLAYERS"));
        expect("blocks is not", !MobSoundFilter.isEntityCategory("BLOCKS"));
        expect("music is not", !MobSoundFilter.isEntityCategory("MUSIC"));

        if (failures > 0)
        {
            throw new IllegalStateException(failures + " check(s) failed");
        }

        System.out.println("MobSoundOwnersCheck passed");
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
