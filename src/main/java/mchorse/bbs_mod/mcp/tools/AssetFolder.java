package mchorse.bbs_mod.mcp.tools;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * The files that a client can reach: the ones inside of the assets folder, of the kinds that BBS uses. What is replaced
 * or removed is kept in another folder, where the user can take it back.
 */
public final class AssetFolder
{
    public static final int MAX_READ = 16 * 1024 * 1024;

    private static final long MAX_IMPORT = 1024L * 1024L * 1024L;

    private static final Set<String> TEXTS = Set.of("json", "txt", "mcmeta", "obj", "mtl", "bbmodel", "bobj", "mimodel", "miobject", "mcfunction", "lang", "vsh", "fsh", "glsl", "molang");
    private static final Set<String> BINARIES = Set.of("png", "jpg", "jpeg", "webp", "gif", "bmp", "tga", "wav", "ogg", "mp3", "flac", "aiff", "ttf", "otf",
        "nbt", "schem", "schematic", "litematic", "dat", "mp4", "mov", "mkv", "webm", "avi", "m4v");

    /** Names that every system takes as they are written: no drives, streams, parent folders or ends that Windows drops */
    private static final Pattern PATH = Pattern.compile("[^\\\\/:*?\"<>|\\p{Cntrl}]*[^\\\\/:*?\"<>|\\p{Cntrl}. ](/[^\\\\/:*?\"<>|\\p{Cntrl}]*[^\\\\/:*?\"<>|\\p{Cntrl}. ])*");

    private final Path root;
    private final Supplier<Path> removed;

    public static boolean isText(String path)
    {
        return TEXTS.contains(getExtension(path));
    }

    private static String getRelative(String path)
    {
        return path.startsWith("assets:") ? path.substring("assets:".length()) : path;
    }

    private static String getExtension(String path)
    {
        String name = path.substring(Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\')) + 1);

        return name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    }

    /** @param removed where the next file that is replaced or removed goes: a new folder each time */
    public AssetFolder(Path root, Supplier<Path> removed)
    {
        this.root = root;
        this.removed = removed;
    }

    public byte[] read(String path) throws IOException
    {
        Path file = this.requireFile(path);

        if (Files.size(file) > MAX_READ)
        {
            throw new McpToolException("The file is larger than " + MAX_READ + " bytes");
        }

        return Files.readAllBytes(file);
    }

    public String readText(String path) throws IOException
    {
        try
        {
            return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(this.read(path))).toString();
        }
        catch (CharacterCodingException exception)
        {
            throw new McpToolException("The file is not text", exception);
        }
    }

    public void write(String path, byte[] data) throws IOException
    {
        this.put(path, (target) -> Files.write(target, data));
    }

    /** Copies a file of the computer into the assets. Both have to be of the same kind, so nothing is disguised as an asset. */
    public void copyFrom(String source, String path) throws IOException
    {
        /* Asking for a file of the network would already tell the other computer who the user is */
        if (source.startsWith("\\\\") || source.startsWith("//"))
        {
            throw new McpToolException("Files of the network cannot be imported");
        }

        Path file;

        try
        {
            file = Path.of(source);
        }
        catch (InvalidPathException exception)
        {
            throw new McpToolException("Not a path: " + source, exception);
        }

        if (!file.isAbsolute() || !Files.isRegularFile(file))
        {
            throw new McpToolException("There is no file " + source + ": the source has to be a full path");
        }

        if (!getExtension(file.toRealPath().toString()).equals(getExtension(path)))
        {
            throw new McpToolException("The file and its destination need the same extension");
        }

        if (Files.size(file) > MAX_IMPORT)
        {
            throw new McpToolException("The file is larger than " + MAX_IMPORT + " bytes");
        }

        this.put(path, (target) -> Files.copy(file, target, StandardCopyOption.REPLACE_EXISTING));
    }

    public void remove(String path) throws IOException
    {
        this.keep(path, this.requireFile(path));
    }

    /** Refuses a path that cannot be written, before anybody is asked about it. */
    public void check(String path) throws IOException
    {
        this.resolve(path);
    }

    /* Paths */

    private void put(String path, Writer writer) throws IOException
    {
        Path target = this.resolve(path);

        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS) && !Files.isRegularFile(target))
        {
            throw new McpToolException(path + " is not a file");
        }

        Files.createDirectories(target.getParent());

        /* The whole file first, so nothing reads half of it, and nothing is lost if it cannot be written */
        Path temporary = Files.createTempFile(target.getParent(), ".mcp-", ".tmp");

        try
        {
            writer.write(temporary);

            if (Files.exists(target))
            {
                this.keep(path, target);
            }

            Files.move(temporary, target);
        }
        finally
        {
            Files.deleteIfExists(temporary);
        }
    }

    private void keep(String path, Path file) throws IOException
    {
        Path destination = this.removed.get().resolve(getRelative(path));

        Files.createDirectories(destination.getParent());
        Files.move(file, destination, StandardCopyOption.REPLACE_EXISTING);
    }

    public Path requireFile(String path) throws IOException
    {
        Path file = this.resolve(path);

        if (!Files.isRegularFile(file))
        {
            throw new McpToolException("There is no file " + path + " in the assets folder");
        }

        return file;
    }

    /** Takes "assets:textures/a.png" and "textures/a.png". What is a link to another place is refused. */
    private Path resolve(String path) throws IOException
    {
        String relative = getRelative(path);

        if (!PATH.matcher(relative).matches())
        {
            throw new McpToolException("Not a path inside of the assets folder: " + path);
        }

        String extension = getExtension(relative);

        if (!TEXTS.contains(extension) && !BINARIES.contains(extension))
        {
            throw new McpToolException("Files of the kind \"" + extension + "\" are not assets");
        }

        Path target = this.root.resolve(relative);
        Path existing = target;

        while (!Files.exists(existing, LinkOption.NOFOLLOW_LINKS))
        {
            existing = existing.getParent();
        }

        if (!existing.toRealPath().startsWith(this.root.toRealPath()))
        {
            throw new McpToolException(path + " leads out of the assets folder");
        }

        return target;
    }

    @FunctionalInterface
    private interface Writer
    {
        void write(Path target) throws IOException;
    }
}
