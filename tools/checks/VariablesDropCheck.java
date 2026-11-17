import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.variables.VariableDropZones;
import mchorse.bbs_mod.film.variables.VariableDropZones.Kind;
import mchorse.bbs_mod.film.variables.VariableDropZones.Row;
import mchorse.bbs_mod.film.variables.VariableDropZones.Zone;
import mchorse.bbs_mod.film.variables.VariableGroupNames;
import mchorse.bbs_mod.film.variables.VariableKind;
import mchorse.bbs_mod.film.variables.VariableTrack;
import mchorse.bbs_mod.film.variables.VariableTracks;
import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.io.File;
import java.util.List;

/**
 * Drop of rows in the variables timeline: the positional insert of {@link VariableTracks} (a gap of the root or of a group) and the
 * zones {@link VariableDropZones} gives from the mouse. Nothing here needs the client.
 */
public class VariablesDropCheck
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

    private static String root(VariableTracks tracks)
    {
        StringBuilder text = new StringBuilder();

        for (VariableTracks.RootItem item : tracks.rootOrder())
        {
            if (item.track() == null)
            {
                text.append("[").append(item.group());

                for (VariableTrack inside : tracks.groupTracks(item.group()))
                {
                    text.append(" ").append(inside.getName());
                }

                text.append("] ");
            }
            else
            {
                text.append(item.track().getName()).append(' ');
            }
        }

        return text.toString().trim();
    }

    private static void checkInsert()
    {
        VariableTracks tracks = new VariableTracks("t");
        VariableTrack v = tracks.addTrack("v", 0);

        tracks.addGroup("A");
        tracks.addGroup("B");

        check(root(tracks).equals("v [A] [B]"), "setup: " + root(tracks));
        check(tracks.insertTrack(v, "", 3) && root(tracks).equals("[A] [B] v"), "a loose track goes under the last group: " + root(tracks));
        check(tracks.insertTrack(v, "", 0) && root(tracks).equals("v [A] [B]"), "a loose track goes above the first group: " + root(tracks));
        check(tracks.insertTrack(v, "", 2) && root(tracks).equals("[A] v [B]"), "a loose track goes between two groups: " + root(tracks));
        check(!tracks.insertTrack(v, "", 1) && !tracks.insertTrack(v, "", 2), "the gaps around a track do not move it");

        check(tracks.insertTrack(v, "A", 0) && root(tracks).equals("[A v] [B]") && v.group.get().equals("A"), "a track goes into a group: " + root(tracks));

        VariableTrack w = tracks.addTrack("w", 0);

        check(tracks.insertTrack(w, "A", 0) && root(tracks).equals("[A w v] [B]"), "a track goes first in a group: " + root(tracks));
        check(tracks.insertTrack(w, "A", 2) && root(tracks).equals("[A v w] [B]"), "a track goes last in a group: " + root(tracks));
        check(!tracks.insertTrack(w, "A", 2) && !tracks.insertTrack(w, "A", 1), "the gaps around a track of a group do not move it");
        check(tracks.insertTrack(v, "", 0) && root(tracks).equals("v [A w] [B]") && v.group.get().isEmpty(), "a track leaves a group above it: " + root(tracks));
        check(tracks.insertTrack(w, "", 3) && root(tracks).equals("v [A] [B] w"), "a track leaves a group below the others: " + root(tracks));
        check(tracks.insertTrack(w, "B", 0) && tracks.insertTrack(v, "B", 1) && root(tracks).equals("[A] [B w v]"), "tracks go from the root to another group: " + root(tracks));

        check(tracks.insertGroup("B", 0) && root(tracks).equals("[B w v] [A]"), "a group goes above another: " + root(tracks));
        check(tracks.insertGroup("B", 2) && root(tracks).equals("[A] [B w v]"), "a group goes under another: " + root(tracks));
        check(!tracks.insertGroup("B", 1) && !tracks.insertGroup("B", 2), "the gaps around a group do not move it");

        VariableTracks single = new VariableTracks("s");
        VariableTrack only = single.addTrack("only", 0, VariableKind.FLOAT, "G");

        single.addGroup("G");

        check(single.insertTrack(only, "", 0) && root(single).equals("only [G]"), "the only track of the only group can leave it: " + root(single));
    }

    private static void checkLocks()
    {
        VariableTracks tracks = new VariableTracks("t");
        VariableTrack loose = tracks.addTrack("loose", 0);
        VariableTrack in = tracks.addTrack("in", 0, VariableKind.FLOAT, "A");
        VariableTrack in2 = tracks.addTrack("in2", 0, VariableKind.FLOAT, "A");

        tracks.addGroup("A");
        tracks.addGroup("B");

        check(!tracks.groupLocked("A"), "a group starts unlocked");

        tracks.setGroupLocked("A", true);

        check(tracks.groupLocked("A") && !tracks.groupLocked("B"), "a group can be locked");
        check(!tracks.insertGroup("A", 0), "a locked group does not move: " + root(tracks));
        check(!tracks.insertTrack(loose, "A", 0) && loose.group.get().isEmpty(), "a locked group takes no track");
        check(!tracks.insertTrack(in, "", 0) && !tracks.insertTrack(in, "B", 0) && in.group.get().equals("A"), "a locked group gives no track back");

        tracks.setTrackGroup(in, "");
        tracks.setTrackGroup(loose, "A");

        check(in.group.get().equals("A") && loose.group.get().isEmpty(), "the menu moves respect the padlock too");
        check(tracks.insertTrack(in2, "A", 0) && root(tracks).contains("[A in2 in]"), "the tracks of a locked group can be reordered inside it: " + root(tracks));
        check(tracks.insertGroup("B", 0), "the other groups still move around it");

        VariableGroupNames loaded = new VariableGroupNames("g");

        loaded.fromData(tracks.groups.toData());

        check(loaded.style("A").locked() && !loaded.style("B").locked(), "the padlock saves and loads");

        tracks.setGroupLocked("A", false);

        check(!tracks.groups.toData().asList().get(0).asMap().has("locked") && tracks.insertGroup("A", 0), "an unlocked group writes no key and moves again");
    }

    private static List<Row> rows()
    {
        /* Rows of 20: loose x, open group G (a, b), collapsed group H (one track), loose y */
        return List.of(
            new Row(Kind.ROOT_TRACK, "", 0, 20, 0, false),
            new Row(Kind.GROUP, "G", 20, 20, 2, true),
            new Row(Kind.GROUP_TRACK, "G", 40, 20, 0, false),
            new Row(Kind.GROUP_TRACK, "G", 60, 20, 0, false),
            new Row(Kind.GROUP, "H", 80, 20, 1, false),
            new Row(Kind.ROOT_TRACK, "", 100, 20, 0, false)
        );
    }

    private static boolean is(Zone zone, String group, int gap, int lineY, boolean into)
    {
        return zone != null && zone.group().equals(group) && zone.gap() == gap && zone.lineY() == lineY && zone.into() == into;
    }

    private static void checkZones()
    {
        List<Row> rows = rows();

        check(VariableDropZones.at(List.of(), 5, false, false) == null, "no rows, no zone");
        check(is(VariableDropZones.at(rows, -10, false, false), "", 0, 0, false), "above everything is the first line");
        check(is(VariableDropZones.at(rows, 500, false, false), "", 4, 120, false), "under everything is the end of the root");
        check(is(VariableDropZones.at(rows, 3, false, false), "", 0, 0, false), "upper half of a loose track: the line before it");
        check(is(VariableDropZones.at(rows, 15, false, false), "", 1, 20, false), "lower half of a loose track: the line after it");

        check(is(VariableDropZones.at(rows, 22, false, false), "", 1, 20, false), "upper quarter of a group: before the group");
        check(is(VariableDropZones.at(rows, 30, false, false), "G", 2, 20, true), "middle of a group: into it");
        check(VariableDropZones.at(rows, 30, false, false).highlight() == 1, "the group row is the one to mark");
        check(is(VariableDropZones.at(rows, 37, false, false), "G", 0, 40, false), "lower quarter of an open group: first place inside");

        check(is(VariableDropZones.at(rows, 43, false, false), "G", 0, 40, false), "upper half of a track of a group: before it");
        check(is(VariableDropZones.at(rows, 55, false, false), "G", 1, 60, false), "lower half of a track of a group: after it, inside");
        check(is(VariableDropZones.at(rows, 75, true, false), "G", 2, 80, false), "under the last track, indented: the end of the group");
        check(is(VariableDropZones.at(rows, 75, false, false), "", 2, 80, false), "under the last track, not indented: after the group");

        check(is(VariableDropZones.at(rows, 97, false, false), "", 3, 100, false), "lower quarter of a closed group: after the group");
        check(VariableDropZones.at(rows, 97, false, false).depth() == 0 && VariableDropZones.at(rows, 55, false, false).depth() == 1, "the lines of a group are indented");

        check(is(VariableDropZones.at(rows, 25, false, true), "", 1, 20, false), "a group over the upper half of a group: before it");
        check(is(VariableDropZones.at(rows, 35, false, true), "", 1, 20, false), "a group over the header of an open group: the upper half of the block, before it");
        check(is(VariableDropZones.at(rows, 45, false, true), "", 1, 20, false), "a group over a track in the upper half of the block: before that group");
        check(is(VariableDropZones.at(rows, 55, false, true), "", 2, 80, false), "a group over a track in the lower half of the block: after the group");
        check(is(VariableDropZones.at(rows, 70, false, true), "", 2, 80, false), "a group over its last track: after the group");

        for (int y = 20; y < 50; y += 5)
        {
            check(is(VariableDropZones.at(rows, y, false, true), "", 1, 20, false), "the line does not jump while the mouse goes over the upper half of a block: y " + y);
        }

        for (int y = 50; y < 80; y += 5)
        {
            check(is(VariableDropZones.at(rows, y, false, true), "", 2, 80, false), "...nor over the lower half: y " + y);
        }

        List<Row> empty = List.of(
            new Row(Kind.GROUP, "A", 0, 20, 0, true),
            new Row(Kind.GROUP, "B", 20, 20, 0, true),
            new Row(Kind.ROOT_TRACK, "", 40, 20, 0, false)
        );

        check(is(VariableDropZones.at(empty, -5, false, false), "", 0, 0, false), "a track can go above the first of two empty groups");
        check(is(VariableDropZones.at(empty, 36, false, false), "", 2, 40, false), "a track can go under the last of two empty groups");
        check(is(VariableDropZones.at(empty, 17, false, false), "", 1, 20, false), "a track can go between two empty groups");
        check(is(VariableDropZones.at(empty, 17, true, false), "A", 0, 20, false), "...or inside the first one when the mouse is indented");
    }

    public static void main(String[] args)
    {
        BBSSettings.register(new SettingsBuilder(null, "bbs", new File(System.getProperty("java.io.tmpdir"), "variables-drop-check.json")));
        KeyframeFactories.setup();

        checkInsert();
        checkLocks();
        checkZones();

        System.out.println(failures == 0 ? "VariablesDropCheck ok" : "VariablesDropCheck FAILED (" + failures + ")");

        if (failures != 0)
        {
            System.exit(1);
        }
    }
}
