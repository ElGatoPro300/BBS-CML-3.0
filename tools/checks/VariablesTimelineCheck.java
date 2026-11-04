import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.variables.VariableCatalog;
import mchorse.bbs_mod.film.variables.VariableKind;
import mchorse.bbs_mod.film.variables.VariableScope;
import mchorse.bbs_mod.film.variables.VariableTrack;
import mchorse.bbs_mod.film.variables.VariableTrackNames;
import mchorse.bbs_mod.film.variables.VariableTracks;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueList;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.List;
import java.util.Random;

/**
 * Checks (VT1, VT1b) the domain of the variables timeline: names (valid, invalid, duplicated, rename), the random colour of a
 * new track, the save and load of global tracks on the film and local tracks on a replay, sparse data (no key while
 * there are no tracks, old films without the key), tracks of an unknown value type, the catalog of formula names and the two kinds of track (float and int).
 * Nothing here needs the client; the film and the replay are stood in for by owners wired as they are.
 */
public class VariablesTimelineCheck
{
    private static int failures;

    /**
     * {@code Film} and {@code Replay} cannot be built without the game (their clips read the factories of {@code BBSMod}), so
     * these owners wire their tracks exactly as they do: {@code clearIfAbsent} before loading, {@code persists} in
     * {@code canPersist}.
     */
    private static class ReplayOwner extends ValueGroup
    {
        private final ValueString label = new ValueString("label", "");
        private final VariableTracks localVariables = new VariableTracks("local_variables");

        ReplayOwner(String id)
        {
            super(id);

            this.add(this.label);
            this.add(this.localVariables);
        }

        @Override
        public void fromData(BaseType data)
        {
            this.localVariables.clearIfAbsent(data);

            super.fromData(data);
        }

        @Override
        protected boolean canPersist(BaseValue value)
        {
            return VariableTracks.persists(value) && super.canPersist(value);
        }
    }

    private static class FilmOwner extends ValueGroup
    {
        private final ValueString description = new ValueString("description", "");
        private final VariableTracks globalVariables = new VariableTracks("global_variables");
        private final ValueList<ReplayOwner> replays = new ValueList<>("replays")
        {
            @Override
            protected ReplayOwner create(String id)
            {
                return new ReplayOwner(id);
            }
        };

        FilmOwner()
        {
            super("");

            this.add(this.description);
            this.add(this.globalVariables);
            this.add(this.replays);
        }

        ReplayOwner addReplay()
        {
            ReplayOwner replay = new ReplayOwner(String.valueOf(this.replays.getList().size()));

            this.replays.add(replay);

            return replay;
        }

        @Override
        public void fromData(BaseType data)
        {
            this.globalVariables.clearIfAbsent(data);

            super.fromData(data);
        }

        @Override
        protected boolean canPersist(BaseValue value)
        {
            return VariableTracks.persists(value) && super.canPersist(value);
        }
    }

    private static void check(boolean condition, String name)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAIL " + name);
        }
    }

    private static void checkNames()
    {
        List<String> others = List.of("speed");

        check(VariableTrackNames.check("strength", others) == VariableTrackNames.Result.OK, "a plain identifier is a valid name");
        check(VariableTrackNames.check("_a1", others) == VariableTrackNames.Result.OK, "underscores and digits after the first letter are valid");
        check(VariableTrackNames.check("", others) == VariableTrackNames.Result.EMPTY, "an empty name is rejected");
        check(VariableTrackNames.check(null, others) == VariableTrackNames.Result.EMPTY, "no name is rejected");

        for (String invalid : new String[] {"1a", "my var", "a.b", "bbs.local.x", "velocidad\u00e1", "a-b"})
        {
            check(VariableTrackNames.check(invalid, others) == VariableTrackNames.Result.INVALID, "not an identifier: " + invalid);
        }

        check(VariableTrackNames.check("speed", others) == VariableTrackNames.Result.DUPLICATE, "a taken name is a duplicate");
        check(VariableTrackNames.check("Speed", others) == VariableTrackNames.Result.OK, "names are case-sensitive, as formulas");

        VariableTracks tracks = new VariableTracks("tracks");
        VariableTrack speed = tracks.addTrack("speed", 0x112233);
        VariableTrack power = tracks.addTrack("power", 0x445566);

        check(speed != null && power != null && tracks.size() == 2, "valid names add tracks");
        check(tracks.addTrack("speed", 0) == null && tracks.addTrack("my var", 0) == null && tracks.size() == 2, "invalid or taken names add nothing");
        check(tracks.find("power") == power && tracks.find("missing") == null, "tracks are found by name");
        check("0".equals(speed.getId()) && "1".equals(power.getId()), "tracks get their list index as id");

        check(tracks.rename(power, "speed") == VariableTrackNames.Result.DUPLICATE && "power".equals(power.getName()), "a rename to a taken name is refused");
        check(tracks.rename(power, "bad name") == VariableTrackNames.Result.INVALID && "power".equals(power.getName()), "a rename to an invalid name is refused");
        check(tracks.rename(power, "power") == VariableTrackNames.Result.OK, "a track keeps its own name");
        check(tracks.rename(power, "force") == VariableTrackNames.Result.OK && tracks.find("force") == power, "a valid rename applies");
        check(tracks.rename(new VariableTrack("x"), "other") == VariableTrackNames.Result.INVALID, "a track of another list is not renamed");

        check("force".equals(power.getDisplayLabel()), "without a label the name is shown");
        power.label.set("  Force (N)  ");
        check("Force (N)".equals(power.getDisplayLabel()), "the label may be prettier than the name");

        tracks.removeTrack(speed);
        check(tracks.size() == 1 && tracks.find("speed") == null && "0".equals(power.getId()), "removing a track keeps the ids in order");
        check(tracks.addTrack("speed", 0) != null, "a removed name is free again");
    }

    private static void checkColors()
    {
        Random random = new Random(42L);

        for (int i = 0; i < 200; i++)
        {
            int color = VariableTrack.randomColor(random);
            int max = Math.max((color >> 16) & 0xFF, Math.max((color >> 8) & 0xFF, color & 0xFF));
            int min = Math.min((color >> 16) & 0xFF, Math.min((color >> 8) & 0xFF, color & 0xFF));

            check((color & 0xFF000000) == 0, "a random colour is RGB, no alpha");
            check(max >= 200 && min < max, "a random colour is bright and not grey");
        }

        check(VariableTrack.randomColor(new Random(7L)) == VariableTrack.randomColor(new Random(7L)), "the colour follows the random source");

        VariableTracks tracks = new VariableTracks("tracks");
        VariableTrack a = tracks.addTrack("a");
        VariableTrack b = tracks.addTrack("b");

        check(a.color.get() != VariableTrack.DEFAULT_COLOR || b.color.get() != VariableTrack.DEFAULT_COLOR, "a new track gets a random colour");
    }

    private static void checkFilmRoundTrip()
    {
        FilmOwner film = new FilmOwner();
        VariableTrack strength = film.globalVariables.addTrack("strength", 0xE77D73);

        strength.label.set("Strength");
        strength.keyframes.insert(0F, 0D);
        strength.keyframes.insert(20F, 1D);
        strength.keyframes.insert(40F, 0.25D);
        film.globalVariables.addTrack("empty", 0x63B4E7);

        ReplayOwner first = film.addReplay();
        ReplayOwner second = film.addReplay();
        VariableTrack local = first.localVariables.addTrack("wave", 0x64C78B);

        local.keyframes.insert(5F, 3D);

        MapType data = film.toData().asMap();

        check(data.has("global_variables"), "a film with global tracks writes them");

        FilmOwner restored = new FilmOwner();

        restored.fromData(data.copy());

        VariableTrack restoredStrength = restored.globalVariables.find("strength");
        VariableTrack restoredEmpty = restored.globalVariables.find("empty");

        check(restored.globalVariables.size() == 2 && restoredStrength != null && restoredEmpty != null, "global tracks load by name");
        check(restoredStrength != null && "Strength".equals(restoredStrength.label.get()) && restoredStrength.color.get() == 0xE77D73, "label and colour load");
        check(restoredStrength != null && restoredStrength.keyframes.toData().equals(strength.keyframes.toData()), "keys load as saved");
        check(restoredStrength != null && restoredStrength.keyframes.getFactory() == KeyframeFactories.DOUBLE, "tracks load as float tracks");
        check(restoredEmpty != null && restoredEmpty.keyframes.isEmpty() && restoredEmpty.color.get() == 0x63B4E7, "a track without keys is the user's data and is kept");

        ReplayOwner restoredFirst = restored.replays.getList().get(0);
        ReplayOwner restoredSecond = restored.replays.getList().get(1);
        VariableTrack restoredWave = restoredFirst.localVariables.find("wave");

        check(restoredWave != null && restoredWave.keyframes.toData().equals(local.keyframes.toData()), "local tracks load on their replay");
        check(restoredSecond.localVariables.isEmpty(), "the other replay has no local tracks");

        MapType firstData = restoredFirst.toData().asMap();
        MapType secondData = restoredSecond.toData().asMap();

        check(firstData.has("local_variables") && !secondData.has("local_variables"), "only a replay with local tracks writes them");
        check(restored.toData().equals(data), "a film saves again as it was loaded");
        check(second.toData().asMap().equals(secondData), "a replay without local tracks writes what it wrote before");
    }

    private static void checkSparse()
    {
        FilmOwner film = new FilmOwner();
        ReplayOwner replay = film.addReplay();
        MapType before = film.toData().asMap();

        check(!before.has("global_variables"), "a new film writes no global tracks key");
        check(!replay.toData().asMap().has("local_variables"), "a new replay writes no local tracks key");

        VariableTrack track = film.globalVariables.addTrack("temp", 0);

        film.globalVariables.removeTrack(track);
        check(film.toData().equals(before), "adding and removing a track leaves the film data as it was");

        /* A film saved before the timeline: no keys at all */
        FilmOwner loaded = new FilmOwner();

        loaded.fromData(before.copy());
        check(loaded.globalVariables.isEmpty() && loaded.replays.getList().get(0).localVariables.isEmpty(), "an old film loads with no tracks");
        check(loaded.toData().equals(before), "an old film saves as it was");

        /* Loading data without the key into a film that has tracks (an undo, a reload) leaves none behind */
        FilmOwner reused = new FilmOwner();
        ReplayOwner reusedReplay = reused.addReplay();

        reused.globalVariables.addTrack("stale", 0);
        reusedReplay.localVariables.addTrack("stale", 0);
        reused.fromData(before.copy());
        check(reused.globalVariables.isEmpty(), "reloading a film without the key clears the global tracks");
        check(reused.replays.getList().get(0).localVariables.isEmpty(), "reloading a replay without the key clears the local tracks");

        /* Copying a replay copies its local tracks */
        ReplayOwner source = film.addReplay();

        source.localVariables.addTrack("copied", 0x123456).keyframes.insert(0F, 2D);

        ReplayOwner copy = film.addReplay();

        copy.copy(source);
        check(copy.localVariables.find("copied") != null && copy.localVariables.find("copied").color.get() == 0x123456, "copying a replay copies its local tracks");
        copy.copy(replay);
        check(copy.localVariables.isEmpty(), "copying a replay without tracks clears them");
    }

    private static void checkForeignData()
    {
        MapType track = new MapType();
        MapType channel = new MapType();

        channel.putString("type", "boolean");
        channel.put("keyframes", new ListType());
        track.putString("name", "flag");
        track.putInt("color", 0x00FF00);
        track.put("keyframes", channel);

        MapType unknown = new MapType();
        MapType unknownChannel = new MapType();

        unknownChannel.putString("type", "texture_of_the_future");
        unknownChannel.put("keyframes", new ListType());
        unknown.putString("name", "future");
        unknown.put("keyframes", unknownChannel);

        ListType list = new ListType();

        list.add(track);
        list.add(unknown);

        VariableTracks tracks = new VariableTracks("tracks");

        tracks.fromData(list);

        VariableTrack flag = tracks.find("flag");
        VariableTrack future = tracks.find("future");

        check(flag != null && flag.keyframes.getFactory() == KeyframeFactories.DOUBLE && flag.keyframes.isEmpty(), "keys of another value type are not read: an empty float track");
        check(future != null && future.keyframes.getFactory() == KeyframeFactories.DOUBLE, "an unknown value type does not break the load");
        check(flag != null && flag.color.get() == 0x00FF00, "the rest of the track still loads");
    }

    private static void checkCatalog()
    {
        VariableTracks locals = new VariableTracks("locals");
        VariableTracks globals = new VariableTracks("globals");

        locals.addTrack("wave", 0);
        globals.addTrack("strength", 0);
        globals.addTrack("wave", 0);

        /* Loaded data may hold names the API refuses: they are kept, but formulas cannot read them */
        ListType list = (ListType) globals.toData();
        MapType bad = new MapType();
        MapType repeated = new MapType();

        bad.putString("name", "bad name");
        repeated.putString("name", "strength");
        list.add(bad);
        list.add(repeated);
        globals.fromData(list);

        check(globals.size() == 4, "tracks with a bad or repeated name are kept");
        check(globals.validNames().equals(List.of("strength", "wave")), "only valid names, each once, are readable");
        check(globals.find("strength") == globals.getList().get(0), "the first track of a repeated name wins");

        List<String> names = VariableCatalog.formulaNames(locals, globals);

        check(names.equals(List.of("bbs.local.wave", "bbs.global.strength", "bbs.global.wave")), "the catalog lists locals then globals");
        check(VariableCatalog.formulaNames(null, globals).equals(List.of("bbs.global.strength", "bbs.global.wave")), "without a host only globals are listed (camera Math)");
        check(VariableCatalog.formulaNames(locals, null).equals(List.of("bbs.local.wave")), "without a film only locals are listed (live state)");
        check(VariableCatalog.formulaNames(null, null).isEmpty(), "no stores, no names");

        check(VariableScope.of("bbs.local.wave") == VariableScope.LOCAL && VariableScope.of("bbs.global.wave") == VariableScope.GLOBAL, "a formula name tells its scope");
        check(VariableScope.of("var.index") == null && VariableScope.of("bbs.local.") == null && VariableScope.of("bbs.local.a.b") == null, "other names are no timeline variable");
        check("wave".equals(VariableScope.GLOBAL.trackName("bbs.global.wave")) && VariableScope.LOCAL.trackName("bbs.global.wave") == null, "a formula name gives its track name in its own scope only");
        check("bbs.global.speed".equals(VariableScope.GLOBAL.formulaName("speed")), "a track name gives its formula name");
    }

    private static void checkKinds()
    {
        FilmOwner film = new FilmOwner();
        VariableTrack steps = film.globalVariables.addTrack("steps", 0x112233, VariableKind.INT);
        VariableTrack level = film.globalVariables.addTrack("level", 0x445566);

        check(steps != null && steps.getKind() == VariableKind.INT && steps.isInt(), "an int track is created with its kind");
        check(level != null && level.getKind() == VariableKind.FLOAT && !level.isInt(), "a track created without a kind is a float track");
        check(film.globalVariables.addTrack("steps", VariableKind.INT) == null, "the names are shared by both kinds: a taken name is refused");
        check(steps.intKeyframes.getFactory() == KeyframeFactories.INTEGER && steps.getChannel() == steps.intKeyframes, "an int track keeps its keys in an integer channel");
        check(level.getChannel() == level.keyframes && level.keyframes.getFactory() == KeyframeFactories.DOUBLE, "a float track keeps its keys in a double channel");

        steps.intKeyframes.insert(0F, 2);
        steps.intKeyframes.insert(30F, 9);
        level.keyframes.insert(0F, 0.5D);

        MapType data = film.toData().asMap();
        ListType tracks = data.getList("global_variables");
        MapType savedSteps = tracks.get(0).asMap();
        MapType savedLevel = tracks.get(1).asMap();

        check("int".equals(savedSteps.getString("kind")) && savedSteps.has("int_keyframes") && !savedSteps.has("keyframes"), "an int track writes its kind and its own channel only");
        check(!savedLevel.has("kind") && !savedLevel.has("int_keyframes") && savedLevel.has("keyframes"), "a float track writes what it wrote before the kinds (no kind, no int channel)");

        FilmOwner restored = new FilmOwner();

        restored.fromData(data);

        VariableTrack restoredSteps = restored.globalVariables.find("steps");
        VariableTrack restoredLevel = restored.globalVariables.find("level");

        check(restoredSteps != null && restoredSteps.isInt() && restoredSteps.intKeyframes.toData().equals(steps.intKeyframes.toData()), "an int track loads with its kind and its keys");
        check(restoredLevel != null && !restoredLevel.isInt() && restoredLevel.keyframes.toData().equals(level.keyframes.toData()), "a float track loads as a float track");
        check(restored.toData().equals(data), "a film with both kinds saves again as it was loaded");

        /* A track saved by VT1 (no kind key at all) is a float track and saves as it did */
        MapType old = new MapType();
        MapType oldChannel = new MapType();
        ListType oldKeys = new ListType();

        oldChannel.putString("type", "double");
        oldChannel.put("keyframes", oldKeys);
        old.putString("name", "legacy");
        old.putInt("color", 0xABCDEF);
        old.put("keyframes", oldChannel);

        ListType legacyList = new ListType();

        legacyList.add(old);

        VariableTracks legacy = new VariableTracks("legacy");

        legacy.fromData(legacyList);

        VariableTrack legacyTrack = legacy.find("legacy");

        check(legacyTrack != null && legacyTrack.getKind() == VariableKind.FLOAT && legacyTrack.keyframes.getFactory() == KeyframeFactories.DOUBLE, "a track without a kind loads as a float track");
        MapType resaved = ((ListType) legacy.toData()).get(0).asMap();

        check(!resaved.has("kind") && !resaved.has("int_keyframes") && resaved.has("keyframes") && resaved.getInt("color") == 0xABCDEF, "a track saved before the kinds saves with no kind and its double channel");

        /* Reloading a float track over an int one leaves a float track */
        steps.fromData(old);

        check(!steps.isInt() && steps.intKeyframes.isEmpty(), "a track reloaded without a kind is a float track again");

        /* Foreign data: a kind of a later version, and keys of the wrong type in the channel of the kind */
        MapType future = new MapType();

        future.putString("name", "later");
        future.putString("kind", "color");
        future.put("keyframes", oldChannel);

        MapType wrong = new MapType();

        wrong.putString("name", "wrong");
        wrong.putString("kind", "int");
        wrong.put("int_keyframes", oldChannel);

        ListType foreign = new ListType();

        foreign.add(future);
        foreign.add(wrong);

        VariableTracks others = new VariableTracks("others");

        others.fromData(foreign);

        check(others.find("later") != null && others.find("later").getKind() == VariableKind.FLOAT && others.find("later").keyframes.isEmpty(), "a kind of a later version loads as an empty float track");
        check(others.find("wrong") != null && others.find("wrong").isInt() && others.find("wrong").intKeyframes.isEmpty(), "an int track with keys of another type loads empty and stays an int track");
        check(VariableKind.of("int") == VariableKind.INT && VariableKind.of("float") == VariableKind.FLOAT && VariableKind.of("bool") == VariableKind.BOOL && VariableKind.of("color") == null, "the ids of the kinds");

        /* The catalog tells the kind of each variable */
        VariableTracks locals = new VariableTracks("locals");
        VariableTracks globals = new VariableTracks("globals");

        locals.addTrack("count", VariableKind.INT);
        globals.addTrack("wave", VariableKind.FLOAT);
        globals.addTrack("tier", VariableKind.INT);

        List<VariableCatalog.Entry> entries = VariableCatalog.entries(locals, globals);

        check(entries.equals(List.of(
            new VariableCatalog.Entry("bbs.local.count", VariableKind.INT),
            new VariableCatalog.Entry("bbs.global.wave", VariableKind.FLOAT),
            new VariableCatalog.Entry("bbs.global.tier", VariableKind.INT)
        )), "the catalog lists each variable with its kind");
        check(VariableCatalog.formulaNames(locals, globals).equals(List.of("bbs.local.count", "bbs.global.wave", "bbs.global.tier")), "the names of the catalog do not change with the kinds");
        check(globals.validTracks().size() == 2 && globals.validTracks().get(1).isInt(), "the readable tracks keep their kind");

        /* A copy of a replay copies int tracks too */
        ReplayOwner source = film.addReplay();
        VariableTrack local = source.localVariables.addTrack("beat", 0x010203, VariableKind.INT);

        local.intKeyframes.insert(4F, 7);

        ReplayOwner copy = new ReplayOwner("copy");

        copy.copy(source);

        check(copy.localVariables.find("beat") != null && copy.localVariables.find("beat").isInt() && copy.localVariables.find("beat").intKeyframes.toData().equals(local.intKeyframes.toData()), "copying a replay copies its int tracks");
    }

    private static void checkBools()
    {
        VariableTracks tracks = new VariableTracks("tracks");
        VariableTrack flag = tracks.addTrack("flag", 0x010203, VariableKind.BOOL);
        VariableTrack level = tracks.addTrack("level", 0x040506);

        check(flag != null && flag.getKind() == VariableKind.BOOL && flag.isBool() && !flag.isInt(), "a bool track is created with its kind");
        check(flag.boolKeyframes.getFactory() == KeyframeFactories.BOOLEAN && flag.getChannel() == flag.boolKeyframes, "a bool track keeps its keys in a boolean channel");
        check(tracks.addTrack("flag", VariableKind.BOOL) == null, "the names are shared with the bool kind");

        flag.boolKeyframes.insert(0F, false);
        flag.boolKeyframes.insert(10F, true);

        check(flag.sample(0D) == 0D && flag.sample(5D) == 0D && flag.sample(10D) == 1D && flag.sample(99D) == 1D, "a bool track samples 1 or 0, in steps");

        MapType saved = (MapType) tracks.toData().asList().get(0);
        MapType savedLevel = (MapType) tracks.toData().asList().get(1);

        check("bool".equals(saved.getString("kind")) && saved.has("bool_keyframes") && !saved.has("keyframes") && !saved.has("int_keyframes"), "a bool track writes its kind and its own channel only");
        check(!savedLevel.has("kind") && !savedLevel.has("bool_keyframes"), "a float track does not write the bool channel");

        VariableTracks restored = new VariableTracks("tracks");

        restored.fromData(tracks.toData());

        check(restored.find("flag") != null && restored.find("flag").isBool() && restored.find("flag").boolKeyframes.toData().equals(flag.boolKeyframes.toData()), "a bool track loads with its kind and its keys");
        check(restored.toData().equals(tracks.toData()), "tracks with a bool track save again as they were loaded");

        /* Conversion: from 0.5 up is true, a boolean is 1 or 0 */
        level.keyframes.insert(0F, 0.49D);
        level.keyframes.insert(10F, 0.5D);
        level.keyframes.insert(20F, 3D);
        level.keyframes.insert(30F, -2D);

        check(level.convertTo(VariableKind.BOOL) && level.isBool() && level.keyframes.isEmpty(), "a float track converts to bool and leaves its double channel");
        check(level.sample(0D) == 0D && level.sample(10D) == 1D && level.sample(20D) == 1D && level.sample(30D) == 0D, "a number is true from 0.5 up, false below");
        check(level.convertTo(VariableKind.INT) && level.sample(10D) == 1D && level.sample(30D) == 0D && level.boolKeyframes.isEmpty(), "a bool track converts to int as 1 or 0");
        check(level.convertTo(VariableKind.FLOAT) && level.sample(20D) == 1D && level.intKeyframes.isEmpty(), "and back to float as 1 or 0");

        /* Foreign data: bool keys in the channel of a float track, and doubles in the channel of a bool track */
        MapType wrong = new MapType();

        wrong.putString("name", "wrong");
        wrong.putString("kind", "bool");
        wrong.put("bool_keyframes", ((MapType) tracks.toData().asList().get(1)).get("keyframes"));

        ListType foreign = new ListType();

        foreign.add(wrong);

        VariableTracks others = new VariableTracks("others");

        others.fromData(foreign);

        check(others.find("wrong") != null && others.find("wrong").isBool() && others.find("wrong").boolKeyframes.isEmpty(), "a bool track with keys of another type loads empty and stays a bool track");

        /* Loading a track (what undo and redo do) is silent: a notification would be recorded as a new change in the undo history */
        VariableTracks watched = new VariableTracks("watched");
        VariableTrack target = watched.addTrack("target", 0x010203);

        target.keyframes.insert(0F, 1D);

        BaseType asFloat = target.toData();

        target.convertTo(VariableKind.BOOL);

        BaseType asBool = target.toData();
        int[] notifications = {0};

        watched.preCallback((changed, mode) -> notifications[0]++);
        target.fromData(asFloat);
        target.fromData(asBool);
        target.fromData(asFloat);

        check(notifications[0] == 0 && target.getKind() == VariableKind.FLOAT && target.keyframes.toData().equals(((MapType) asFloat).get("keyframes")), "loading a track of another kind notifies nothing and restores its keys (" + notifications[0] + ")");
    }

    public static void main(String[] args)
    {
        KeyframeFactories.setup();

        checkNames();
        checkColors();
        checkFilmRoundTrip();
        checkSparse();
        checkForeignData();
        checkCatalog();
        checkKinds();
        checkBools();

        System.out.println(failures == 0 ? "VariablesTimelineCheck ok" : "VariablesTimelineCheck FAILED (" + failures + ")");

        if (failures != 0)
        {
            System.exit(1);
        }
    }
}
