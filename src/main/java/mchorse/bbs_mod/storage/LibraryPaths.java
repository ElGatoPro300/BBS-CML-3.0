package mchorse.bbs_mod.storage;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/** Resolved once per session. Filenames and loader/version identifiers are data. */
public record LibraryPaths(Path local, Path root, String identity)
{
    public static LibraryPaths open(Path localRoot, String selectedRoot) throws IOException
    {
        Path local = localRoot.toFile().getCanonicalFile().toPath();
        Files.createDirectories(local);
        Path root = selectedRoot.isBlank() ? local : Path.of(selectedRoot);

        if (!root.isAbsolute() || !Files.isDirectory(root))
        {
            throw new IOException("bbs.storage.invalid_root: " + root);
        }

        root = root.toRealPath();

        if (!Files.isReadable(root) || !Files.isWritable(root))
        {
            throw new IOException("bbs.storage.unavailable: " + root);
        }

        Path manifest = root.resolve("bbs-library.json");
        String identity = AtomicFiles.locked(manifest, () ->
        {
            if (Files.exists(manifest))
            {
                try
                {
                    JsonObject data = JsonParser.parseString(Files.readString(manifest)).getAsJsonObject();

                    if (data.get("format").getAsInt() != 1)
                    {
                        throw new IOException("bbs.storage.unsupported_format: " + manifest);
                    }

                    return UUID.fromString(data.get("id").getAsString()).toString();
                }
                catch (RuntimeException exception)
                {
                    throw new IOException("bbs.storage.invalid_manifest: " + manifest, exception);
                }
            }

            JsonObject data = new JsonObject();
            String id = UUID.randomUUID().toString();
            data.addProperty("format", 1);
            data.addProperty("id", id);
            AtomicFiles.replace(manifest, data.toString().getBytes(StandardCharsets.UTF_8));

            return id;
        });

        return new LibraryPaths(local, root, identity);
    }

    public Path assets()
    {
        return this.root.resolve("assets");
    }

    public Path settings()
    {
        return this.root.resolve("settings");
    }

    public Path runtime()
    {
        return this.local.resolve("runtime").resolve(Long.toString(ProcessHandle.current().pid()));
    }

    public Path overrides(String module)
    {
        return this.local.resolve("overrides").resolve(this.identity).resolve(module + ".json");
    }

    public boolean shared()
    {
        return !this.local.equals(this.root);
    }
}
