import mchorse.bbs_mod.collab.film.FilmEditLog;
import mchorse.bbs_mod.collab.film.FilmPathResolver;
import mchorse.bbs_mod.collab.film.FilmSyncPaths;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

import java.util.List;
import java.util.UUID;

/** Checks the value paths that the live film sync sends and the log that guards the collaborative undo. */
public final class FilmSyncPathCheck
{
    private static int failures;

    public static void main(String[] args)
    {
        relativePaths();
        predicates();
        editLog();
        resolving();

        if (failures > 0)
        {
            throw new IllegalStateException(failures + " check(s) failed");
        }

        System.out.println("FilmSyncPathCheck passed");
    }

    private static void relativePaths()
    {
        expect("the film id is dropped", FilmSyncPaths.relative(List.of("film", "replays", "0"), "film").equals(List.of("replays", "0")));
        expect("only once", FilmSyncPaths.relative(List.of("replays", "replays"), "replays").equals(List.of("replays")));
        expect("the whole film", FilmSyncPaths.relative(List.of("film"), "film").isEmpty() && FilmSyncPaths.relative(null, "film").isEmpty());
        expect("tracked values", FilmSyncPaths.isServerTracked(List.of("film", "replays", "0")) && FilmSyncPaths.isServerTracked(List.of("film", "camera"))
            && FilmSyncPaths.isServerTracked(List.of("film")));
        expect("the work timer is not tracked", !FilmSyncPaths.isServerTracked(List.of("film", "time_spent_active")) && !FilmSyncPaths.isServerTracked(List.of()));
    }

    private static void predicates()
    {
        expect("replay paths", FilmSyncPaths.isReplayPath(List.of("replays", "0")) && !FilmSyncPaths.isReplayPath(List.of("replays"))
            && !FilmSyncPaths.isReplayPath(List.of("camera", "0")));
        expect("replay structure", FilmSyncPaths.isReplayStructure(List.of("replays")) && FilmSyncPaths.isReplayStructure(List.of("replays", "0"))
            && !FilmSyncPaths.isReplayStructure(List.of("replays", "0", "form")) && !FilmSyncPaths.isReplayStructure(List.of()));
        expect("channel lists", FilmSyncPaths.changesChannelList(List.of("replays", "0")) && FilmSyncPaths.changesChannelList(List.of("replays", "0", "properties"))
            && !FilmSyncPaths.changesChannelList(List.of("replays", "0", "keyframes")));
        expect("keyframes only", FilmSyncPaths.isKeyframeOnly(List.of("replays", "0", "keyframes")) && FilmSyncPaths.isKeyframeOnly(List.of("replays", "0", "properties", "a"))
            && FilmSyncPaths.isKeyframeOnly(List.of("camera", "0", "channels", "a")) && !FilmSyncPaths.isKeyframeOnly(List.of("camera", "0", "duration"))
            && !FilmSyncPaths.isKeyframeOnly(List.of("inventory", "x")));
        expect("camera replacement", FilmSyncPaths.isCameraReplacement(List.of("camera")) && !FilmSyncPaths.isCameraReplacement(List.of("camera", "0")));
    }

    private static void editLog()
    {
        UUID one = new UUID(0L, 1L);
        UUID two = new UUID(0L, 2L);
        List<String> channel = List.of("replays", "0", "keyframes", "x");
        List<String> replay = List.of("replays", "0");
        List<String> other = List.of("replays", "1", "keyframes", "x");
        FilmEditLog log = new FilmEditLog();

        expect("nobody wrote anything", !log.isChangedByOther(channel, one));

        log.record(channel, one);
        expect("an own edit is not a conflict", !log.isChangedByOther(channel, one) && !log.isChangedByOther(replay, one));
        expect("it is one for the others", log.isChangedByOther(channel, two) && log.isChangedByOther(replay, two) && !log.isChangedByOther(other, two));

        log.record(replay, two);
        expect("a later edit around it conflicts", log.isChangedByOther(channel, one));

        log.record(channel, one);
        expect("writing it again takes it back", !log.isChangedByOther(channel, one));
        expect("but not what lies around it", log.isChangedByOther(replay, one));

        log.record(List.of("replays"), one);
        expect("a write of the list covers the replays", !log.isChangedByOther(replay, one) && log.isChangedByOther(other, two));
    }

    /** The ids of the roots spell like segments that lie below them */
    private static void resolving()
    {
        for (String id : new String[] {"film", "folder/film", "replays", "keyframes", "x"})
        {
            ValueGroup root = new ValueGroup(id);
            ValueGroup replays = new ValueGroup("replays");
            ValueGroup keyframes = new ValueGroup("keyframes");
            ValueInt x = new ValueInt("x", 0);

            root.add(replays);
            replays.add(keyframes);
            keyframes.add(x);

            List<String> path = x.getPath().strings;

            expect(id + ": a value path starts with the id of its root", path.equals(List.of(id, "replays", "keyframes", "x")));
            expect(id + ": only that id is dropped", FilmSyncPaths.relative(path, id).equals(List.of("replays", "keyframes", "x")));
            expect(id + ": the path leads back to the value", FilmPathResolver.resolveValue(root, path) == x);
        }
    }

    private static void expect(String what, boolean passed)
    {
        if (!passed)
        {
            failures++;
            System.err.println("FAILED: " + what);
        }
    }
}
