import mchorse.bbs_mod.film.variables.FilmVariablesLookup;

import mchorse.bbs_mod.film.replays.ReplayMoment;
import mchorse.bbs_mod.film.variables.FilmVariablesResolver;
import mchorse.bbs_mod.film.variables.VariableKind;
import mchorse.bbs_mod.film.variables.VariableTrack;
import mchorse.bbs_mod.film.variables.VariableTracks;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.List;

/**
 * Checks (VT2) the evaluation of the variables timeline in the domain: the value of a float and of an int track at a tick
 * (between keys, before the first, after the last, no keys), the locals of the host and only those, the globals of the film,
 * the contexts with no host or no film, the names that cannot be read (0, noted, never an exception) and the cache of the
 * tick. Nothing here needs the client.
 */
public class VariablesResolverCheck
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

    private static void checkTracks()
    {
        VariableTracks globals = new VariableTracks("globals");
        VariableTrack wave = globals.addTrack("wave", 0);

        wave.keyframes.insert(10F, 4D);
        wave.keyframes.insert(30F, 8D);

        FilmVariablesResolver resolver = new FilmVariablesResolver(null, globals);

        check(near(resolver.at(10D).value("bbs.global.wave"), 4D), "at its first key a track has the value of the key");
        check(near(resolver.at(30D).value("bbs.global.wave"), 8D), "at its last key a track has the value of the key");
        check(near(resolver.at(0D).value("bbs.global.wave"), 4D), "before the first key the first value holds");
        check(near(resolver.at(-5D).value("bbs.global.wave"), 4D), "before the film starts the first value holds");
        check(near(resolver.at(500D).value("bbs.global.wave"), 8D), "after the last key the last value holds");

        double between = resolver.at(20D).value("bbs.global.wave");

        check(between > 4D && between < 8D, "between two keys the value is interpolated (" + between + ")");
        check(near(between, wave.keyframes.interpolate(20F).doubleValue()), "the value is what the channel interpolates");
        check(near(wave.sample(20D), between), "a track samples what the lookup reads");
        check(resolver.at(20.5D).value("bbs.global.wave") > between, "the fraction of a tick (the transition) counts");

        VariableTrack empty = globals.addTrack("empty", 0);
        VariableTrack single = globals.addTrack("single", 0);

        single.keyframes.insert(50F, 3D);

        FilmVariablesResolver more = new FilmVariablesResolver(null, globals);

        check(more.at(12D).value("bbs.global.empty") == 0D && empty.sample(99D) == 0D, "a track with no keys reads 0");
        check(near(more.at(0D).value("bbs.global.single"), 3D) && near(more.at(99D).value("bbs.global.single"), 3D), "a track with one key holds it everywhere");

        /* An int track: sampled as a double, a whole number at every tick */
        VariableTracks locals = new VariableTracks("locals");
        VariableTrack steps = locals.addTrack("steps", VariableKind.INT);

        steps.intKeyframes.insert(0F, 2);
        steps.intKeyframes.insert(30F, 9);

        FilmVariablesResolver ints = new FilmVariablesResolver(locals, null);

        check(near(ints.at(0D).value("bbs.local.steps"), 2D) && near(ints.at(30D).value("bbs.local.steps"), 9D) && near(ints.at(80D).value("bbs.local.steps"), 9D), "an int track reads its keys as doubles");

        for (double tick = 0D; tick <= 30D; tick += 3.7D)
        {
            double value = ints.at(tick).value("bbs.local.steps");

            check(value == Math.rint(value) && value >= 2D && value <= 9D, "an int track reads a whole number between its keys at " + tick + " (" + value + ")");
        }

        check(steps.getChannel().getFactory() == KeyframeFactories.INTEGER, "the int track samples its integer channel");

        /* A bool track: 1 or 0, in steps, so a formula can use it as a number or as a condition */
        VariableTrack flag = locals.addTrack("flag", VariableKind.BOOL);

        flag.boolKeyframes.insert(0F, false);
        flag.boolKeyframes.insert(10F, true);

        FilmVariablesResolver bools = new FilmVariablesResolver(locals, null);

        check(bools.at(0D).value("bbs.local.flag") == 0D && bools.at(9.9D).value("bbs.local.flag") == 0D && bools.at(10D).value("bbs.local.flag") == 1D && bools.at(80D).value("bbs.local.flag") == 1D, "a bool track reads 1 or 0 at the tick of its keys");
        check(bools.at(0D).has("bbs.local.flag") && bools.at(0D).missing().isEmpty(), "a bool track is a variable the context can read");
    }

    private static void checkHosts()
    {
        VariableTracks globals = new VariableTracks("globals");
        VariableTracks first = new VariableTracks("first");
        VariableTracks second = new VariableTracks("second");

        globals.addTrack("shared", 0).keyframes.insert(0F, 7D);
        first.addTrack("speed", 0).keyframes.insert(0F, 1D);
        second.addTrack("speed", 0).keyframes.insert(0F, 2D);
        second.addTrack("only_second", 0).keyframes.insert(0F, 5D);

        FilmVariablesLookup a = new FilmVariablesResolver(first, globals).at(0D);
        FilmVariablesLookup b = new FilmVariablesResolver(second, globals).at(0D);

        check(near(a.value("bbs.local.speed"), 1D) && near(b.value("bbs.local.speed"), 2D), "each host reads its own local of the same name");
        check(near(a.value("bbs.global.shared"), 7D) && near(b.value("bbs.global.shared"), 7D), "every host reads the globals of the film");
        check(a.value("bbs.local.only_second") == 0D && !a.has("bbs.local.only_second") && a.missing().equals(List.of("bbs.local.only_second")), "the locals of another replay are not visible to the host");
        check(b.has("bbs.local.only_second") && near(b.value("bbs.local.only_second"), 5D), "the replay that owns a local reads it");
        check(a.value("bbs.global.speed") == 0D, "a local is not read as a global");
        check(a.value("bbs.local.shared") == 0D, "a global is not read as a local");

        /* Contexts: no host (the camera Math clip) and no film (a state in the live world) */
        FilmVariablesLookup camera = new FilmVariablesResolver(null, globals).at(0D);
        FilmVariablesLookup live = new FilmVariablesResolver(first, null).at(0D);
        FilmVariablesLookup nothing = new FilmVariablesResolver(null, null).at(0D);

        check(near(camera.value("bbs.global.shared"), 7D) && camera.value("bbs.local.speed") == 0D && !camera.has("bbs.local.speed"), "with no host there are no locals, the globals are read");
        check(near(live.value("bbs.local.speed"), 1D) && live.value("bbs.global.shared") == 0D && !live.has("bbs.global.shared"), "with no film there are no globals, the locals are read");
        check(nothing.value("bbs.local.speed") == 0D && nothing.value("bbs.global.shared") == 0D, "with no stores everything reads 0");
        check(FilmVariablesLookup.NONE.value("bbs.global.shared") == 0D && !FilmVariablesLookup.NONE.has("bbs.global.shared") && FilmVariablesLookup.NONE.missing().isEmpty(), "the empty lookup reads 0");
    }

    private static void checkMissing()
    {
        VariableTracks globals = new VariableTracks("globals");

        globals.addTrack("wave", 0).keyframes.insert(0F, 1D);

        FilmVariablesLookup lookup = new FilmVariablesResolver(null, globals).at(0D);

        check(lookup.value("bbs.global.nothing") == 0D, "a variable that does not exist reads 0");
        check(lookup.value("var.index") == 0D && lookup.value("bbs.global.") == 0D && lookup.value("bbs.global.a.b") == 0D && lookup.value("") == 0D && lookup.value(null) == 0D, "a name that is no timeline variable reads 0, never an exception");
        check(!lookup.has(null) && !lookup.has("var.index") && lookup.has("bbs.global.wave"), "has says whether the context can read the variable");

        lookup.value("bbs.global.nothing");
        lookup.value("bbs.global.wave");

        check(lookup.missing().equals(List.of("bbs.global.nothing", "var.index", "bbs.global.", "bbs.global.a.b", "")), "the names that could not be read are noted once each, in order (" + lookup.missing() + ")");

        /* Tracks loaded with a name formulas cannot use are not readable; the first of a repeated name wins */
        VariableTracks loaded = new VariableTracks("loaded");
        VariableTrack one = loaded.addTrack("dup", 0);

        one.keyframes.insert(0F, 3D);

        mchorse.bbs_mod.data.types.ListType list = (mchorse.bbs_mod.data.types.ListType) loaded.toData();
        mchorse.bbs_mod.data.types.MapType bad = new mchorse.bbs_mod.data.types.MapType();
        mchorse.bbs_mod.data.types.MapType repeated = new mchorse.bbs_mod.data.types.MapType();

        bad.putString("name", "bad name");
        repeated.putString("name", "dup");
        list.add(bad);
        list.add(repeated);
        loaded.fromData(list);

        FilmVariablesLookup reading = new FilmVariablesResolver(null, loaded).at(0D);

        check(near(reading.value("bbs.global.dup"), 3D), "the first track of a repeated name is the one read");
        check(!reading.has("bbs.global.bad name"), "a track with an invalid name cannot be read");
    }

    private static void checkCache()
    {
        VariableTracks globals = new VariableTracks("globals");
        VariableTrack wave = globals.addTrack("wave", 0);

        wave.keyframes.insert(0F, 1D);
        wave.keyframes.insert(10F, 5D);

        FilmVariablesResolver resolver = new FilmVariablesResolver(null, globals);
        FilmVariablesLookup tick = resolver.at(4D);

        check(resolver.at(4D) == tick, "the same tick gives the same lookup");
        check(resolver.at(5D) != tick && resolver.at(5D) != null, "another tick gives another lookup");

        FilmVariablesLookup again = resolver.at(4D);

        check(again != tick, "the lookup of a tick that is not the last one is made again");

        double before = again.value("bbs.global.wave");

        wave.keyframes.insert(0F, 100D);

        check(near(again.value("bbs.global.wave"), before), "the value of a tick is sampled once: a change of the keys does not change what the lookup read");
        check(resolver.at(4D) == again && near(resolver.at(4D).value("bbs.global.wave"), before), "without an invalidation the lookup of the tick is kept");

        resolver.invalidate();

        check(resolver.at(4D) != again && resolver.at(4D).value("bbs.global.wave") > before, "after an invalidation the tracks are sampled again");

        /* A track added after the lookup was made is not in it, and is in the next one */
        FilmVariablesLookup old = resolver.at(4D);

        globals.addTrack("late", 0).keyframes.insert(0F, 9D);

        check(!old.has("bbs.global.late"), "a lookup does not see a track added after it was made");

        resolver.invalidate();

        check(near(resolver.at(4D).value("bbs.global.late"), 9D), "the next lookup does");
    }

    /** A film made from a moment has the variables with the value they had then, and the first one does not change. */
    private static void checkMoment()
    {
        VariableTracks tracks = new VariableTracks("tracks");
        VariableTracks copies = new VariableTracks("copies");

        tracks.addTrack("wave", 0).keyframes.insert(10F, 4D);
        tracks.find("wave").keyframes.insert(30F, 8D);
        tracks.addTrack("steps", VariableKind.INT).intKeyframes.insert(0F, 2);
        tracks.find("steps").intKeyframes.insert(20F, 9);
        tracks.addTrack("empty", 0);
        ReplayMoment.copyVariables(tracks, copies, 20);

        check(copies.size() == 3 && copies.find("empty").keyframes.isEmpty(), "every track is there");
        check(copies.find("wave").keyframes.getKeyframes().size() == 1 && Math.abs(copies.find("wave").keyframes.interpolate(0F) - 6D) < 1E-6D && Math.abs(copies.find("wave").keyframes.interpolate(90F) - 6D) < 1E-6D, "with the value of the moment");
        check(copies.find("steps").intKeyframes.interpolate(0F) == 9, "a whole number too");
        check(tracks.find("wave").keyframes.getKeyframes().size() == 2, "the ones it was made from are as they were");
    }

    public static void main(String[] args)
    {
        KeyframeFactories.setup();

        checkTracks();
        checkHosts();
        checkMissing();
        checkCache();
        checkMoment();

        System.out.println(failures == 0 ? "VariablesResolverCheck ok" : "VariablesResolverCheck FAILED (" + failures + ")");

        if (failures != 0)
        {
            System.exit(1);
        }
    }
}
