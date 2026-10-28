import mchorse.bbs_mod.data.DataParser;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.settings.values.ui.ValueBoneMarks;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;

/** Preference notification, isolation and real disk reload without game dependencies. */
public final class PoseBoneMarksCheck
{
    private static void require(boolean condition, String message)
    {
        if (!condition) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception
    {
        ValueBoneMarks marks = new ValueBoneMarks("marks");
        int[] changes = new int[1];
        marks.postCallback((value, flag) -> changes[0]++);
        marks.toggle("player", "head");
        Set<String> before = marks.marked("player");
        marks.toggle("player", "arm");
        marks.toggle("mob", "tail");
        require(before.equals(Set.of("head")), "Saved snapshots were mutated");
        require(marks.marked("player").equals(Set.of("head", "arm")), "Player marks lost");
        require(marks.marked("mob").equals(Set.of("tail")), "Groups were mixed");
        require(changes[0] == 3, "Edits did not notify settings persistence");
        Path file = Files.createTempFile("bbs-bone-marks-", ".json");
        try
        {
            Files.writeString(file, DataToString.toString(marks.toData(), true));
            ValueBoneMarks reloaded = new ValueBoneMarks("marks");
            reloaded.fromData(DataParser.parse(Files.readString(file)));
            require(reloaded.get().equals(marks.get()), "Marks did not survive disk reload");
            reloaded.toggle("mob", "tail");
            require(!reloaded.get().containsKey("mob"), "Empty group was retained");
            require(marks.marked("mob").contains("tail"), "Reloaded state shared mutable data");
            reloaded.reset();
            require(reloaded.isDefault() && reloaded.get().isEmpty(), "Defaults were mutated");
            reloaded.fromData(DataParser.parse("{\"valid\":[\"head\",4,\"\"],\"invalid\":false}"));
            require(reloaded.get().equals(Map.of("valid", Set.of("head"))), "Malformed preferences were not handled");
        }
        finally
        {
            Files.delete(file);
        }
        System.out.println("PASS: bone marks notify persistence, isolate groups, reload from disk and preserve immutable snapshots/defaults");
    }
}
