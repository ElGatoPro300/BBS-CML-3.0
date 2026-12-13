import mchorse.bbs_mod.collab.film.RecordingTakes;

import java.util.List;
import java.util.UUID;

/** Checks the baseline guard of the takes and the lookup of the replay of a finished take. */
public final class RecordingTakesCheck
{
    private static int failures;

    public static void main(String[] args)
    {
        RecordingTakes takes = new RecordingTakes();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();

        expect("the first take starts", takes.begin("film", a, 0L));
        expect("the same player may start again", takes.begin("film", a, 10L));
        expect("another player may not while one runs", !takes.begin("film", b, 20L));
        expect("another film is free", takes.begin("other", b, 20L));

        takes.end("film", a);

        expect("after the take ends the other may start", takes.begin("film", b, 30L));
        expect("a take that was abandoned stops counting", takes.begin("film", a, 30L + RecordingTakes.STALE_MS + 1L));

        List<String> uids = List.of("u0", "u1", "", "u3");

        expect("found by uid", RecordingTakes.resolve(uids, 0, "u3") == 3);
        expect("the index of the client is not trusted when the uid is known", RecordingTakes.resolve(uids, 1, "u3") == 3);
        expect("a replay that was removed is not found", RecordingTakes.resolve(uids, 1, "gone") == -1);
        expect("a uid the server does not hold falls back to a replay without uid at that index", RecordingTakes.resolve(uids, 2, "new") == 2);
        expect("no fallback onto a replay that has a uid", RecordingTakes.resolve(uids, 1, "new") == -1);
        expect("no uid, no index in the film", RecordingTakes.resolve(uids, 9, "") == -1);

        if (failures > 0)
        {
            throw new IllegalStateException(failures + " check(s) failed");
        }

        System.out.println("RecordingTakesCheck passed");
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
