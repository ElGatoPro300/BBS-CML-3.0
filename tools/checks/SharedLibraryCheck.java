import mchorse.bbs_mod.storage.AtomicFiles;
import mchorse.bbs_mod.storage.LibraryDocuments;
import mchorse.bbs_mod.storage.LibraryPaths;
import mchorse.bbs_mod.storage.PreferenceStore;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/** Regression checks using real files; no Minecraft classes or user files. */
public final class SharedLibraryCheck
{
    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }

    /** A number of the editor group, read from the data: the files are written indented, and what is looked for is the value. */
    private static int number(String source, String key)
    {
        return JsonParser.parseString(source).getAsJsonObject().getAsJsonObject("editor").get(key).getAsInt();
    }

    private static String edit(String source, String key, int value)
    {
        JsonObject object = JsonParser.parseString(source).getAsJsonObject();
        object.getAsJsonObject("editor").addProperty(key, value);
        return object.toString();
    }

    public static void main(String[] args) throws Exception
    {
        if (args.length > 0)
        {
            Path target = Path.of(args[0]);
            for (int i = 0; i < 30; i++)
            {
                AtomicFiles.locked(target, () ->
                {
                    int number = Integer.parseInt(Files.readString(target));
                    AtomicFiles.replace(target, Integer.toString(number + 1).getBytes());
                    return null;
                });
            }
            return;
        }

        Path root = Files.createTempDirectory("bbs-library-check-");
        Path master = Files.createDirectory(root.resolve("master"));
        LibraryPaths a = LibraryPaths.open(root.resolve("instance-a"), master.toString());
        LibraryPaths b = LibraryPaths.open(root.resolve("instance-b"), master.resolve(".").toString());
        LibraryPaths standalone = LibraryPaths.open(root.resolve("standalone"), "");
        require(standalone.root().equals(standalone.local()), "Default instance unexpectedly shared");
        require(a.identity().equals(b.identity()) && a.assets().equals(b.assets()), "Library aliases diverged");
        require(!a.runtime().equals(b.runtime()), "Runtime cache leaked across instances");
        require(!a.overrides("bbs").equals(b.overrides("bbs")), "Overrides leaked across instances");
        try
        {
            LibraryPaths.open(a.local(), root.resolve("absent").toString());
            throw new AssertionError("Missing library silently accepted");
        }
        catch (IOException expected)
        {}

        Path shared = a.settings().resolve("bbs.json");
        Files.createDirectories(shared.getParent());
        String initial = "{\"editor\":{\"speed\":1,\"duration\":20},\"old_port\":{\"unknown\":true}}";
        Files.writeString(shared, initial);
        PreferenceStore first = new PreferenceStore(shared, a.overrides("bbs"));
        PreferenceStore second = new PreferenceStore(shared, b.overrides("bbs"));
        String left = first.load(initial);
        String right = second.load(initial);
        first.save(edit(left, "speed", 2));
        second.save(edit(right, "duration", 30));
        String disk = Files.readString(shared);
        require(number(disk, "speed") == 2 && number(disk, "duration") == 30 && disk.contains("unknown"), "Concurrent merge lost values");
        try
        {
            second.save(edit(edit(right, "duration", 30), "speed", 3));
            throw new AssertionError("Stale preference overwrite accepted");
        }
        catch (IOException expected)
        {}

        right = second.load(initial);
        right = second.setLocal("editor", "speed", true, right);
        right = edit(right, "speed", 7);
        byte[] beforeLocalEdit = Files.readAllBytes(shared);
        second.save(right);
        require(Arrays.equals(beforeLocalEdit, Files.readAllBytes(shared)), "Local edit rewrote shared file");
        require(number(Files.readString(shared), "speed") == 2, "Local override modified shared preference");
        require(second.load(initial).contains("\"speed\":7"), "Local override did not survive reload");
        right = second.setLocal("editor", "speed", false, right);
        require(right.contains("\"speed\":2"), "Removing override did not restore shared value");
        require(!second.isLocal("editor", "speed"), "Override was not removed");
        second.save(right);

        LibraryDocuments writer = new LibraryDocuments(master);
        LibraryDocuments stale = new LibraryDocuments(master);
        Path form = a.settings().resolve("forms/0.json");
        writer.write(form, "original".getBytes());
        stale.read(form);
        writer.write(form, "newer".getBytes());
        try
        {
            stale.write(form, "older".getBytes());
            throw new AssertionError("Stale form overwrite accepted");
        }
        catch (IOException expected)
        {}
        require(Files.readString(form).equals("newer"), "Conflict damaged document");
        stale.read(form);
        stale.write(form, "reopened".getBytes());
        require(stale.conflict() == null, "Recovered document still reports a conflict");

        Path counter = root.resolve("counter");
        Files.writeString(counter, "0");
        String java = Path.of(System.getProperty("java.home"), "bin", "java.exe").toString();
        Process one = new ProcessBuilder(java, "-cp", System.getProperty("java.class.path"), SharedLibraryCheck.class.getName(), counter.toString()).inheritIO().start();
        Process two = new ProcessBuilder(java, "-cp", System.getProperty("java.class.path"), SharedLibraryCheck.class.getName(), counter.toString()).inheritIO().start();
        require(one.waitFor() == 0 && two.waitFor() == 0, "Writer subprocess failed");
        require(Files.readString(counter).equals("60"), "Cross-process writes lost updates");
        Files.writeString(master.resolve("bbs-library.json"), "{\"format\":99,\"id\":\"future\"}");
        try
        {
            LibraryPaths.open(a.local(), master.toString());
            throw new AssertionError("Future format accepted");
        }
        catch (IOException expected)
        {}

        System.out.println("PASS: root identity, missing/future libraries, cache isolation, shared preferences, local overrides, unknown keys, stale edits, form conflict recovery and 60 cross-process transactions");
    }
}
