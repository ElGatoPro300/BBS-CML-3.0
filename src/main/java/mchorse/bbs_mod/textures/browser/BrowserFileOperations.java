package mchorse.bbs_mod.textures.browser;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.LongConsumer;

/** Staged file bundles. A failed publication restores both source and destination. */
public final class BrowserFileOperations
{
    public static final List<String> SIDECARS = List.of(".mcmeta", ".dat", ".bbs-texture.dat");

    private BrowserFileOperations()
    {}

    public static boolean validName(String name)
    {
        if (name == null || name.isBlank() || name.equals(".") || name.equals("..") || name.endsWith(".") || name.endsWith(" ")
            || name.chars().anyMatch(c -> c < 32 || "<>:\"/\\|?*".indexOf(c) >= 0))
        {
            return false;
        }

        String stem = name.split("\\.", 2)[0].toUpperCase(Locale.ROOT);
        return !stem.matches("CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9]");
    }

    public static void validate(Path root, Path path) throws IOException
    {
        Path boundary = root.toRealPath();
        Path absolute = path.toAbsolutePath().normalize();
        Path existing = absolute;

        while (existing != null && !Files.exists(existing, LinkOption.NOFOLLOW_LINKS))
        {
            existing = existing.getParent();
        }

        if (!absolute.startsWith(root.toAbsolutePath().normalize()) || existing == null || !existing.toRealPath().startsWith(boundary)
            || Files.isSymbolicLink(absolute))
        {
            throw new IOException("Path escapes the assets directory: " + path);
        }
    }

    public static boolean collides(Path target)
    {
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS))
        {
            return true;
        }

        return SIDECARS.stream().anyMatch(suffix -> Files.exists(Path.of(target + suffix), LinkOption.NOFOLLOW_LINKS));
    }

    public static Path unique(Path target)
    {
        String name = target.getFileName().toString();
        int dot = Files.isDirectory(target) ? -1 : name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String extension = dot > 0 ? name.substring(dot) : "";
        Path candidate = target;
        int count = 1;

        while (collides(candidate))
        {
            candidate = target.resolveSibling(base + "_copy" + (count == 1 ? "" : "_" + count) + extension);
            count++;
        }

        return candidate;
    }

    public static Path transfer(Path root, Path source, Path destination, boolean move, boolean replace,
        BooleanSupplier cancelled, LongConsumer progress) throws IOException
    {
        validate(root, source);
        validate(root, destination);
        Path from = source.toAbsolutePath().normalize();
        Path to = destination.toAbsolutePath().normalize();

        if (from.equals(root.toAbsolutePath().normalize()) || to.equals(from) || to.startsWith(from))
        {
            throw new IOException("Invalid transfer destination");
        }

        if (!replace && collides(to))
        {
            throw new FileAlreadyExistsException(to.toString());
        }

        Transaction transaction = new Transaction(root, from, to, move, replace, cancelled, progress);

        try
        {
            transaction.stage();
            transaction.backup();
            transaction.publish();
        }
        catch (IOException failure)
        {
            transaction.rollback(failure);
            throw failure;
        }
        finally
        {
            transaction.cleanup();
        }

        return to;
    }

    private static void copyTree(Path source, Path target, BooleanSupplier cancelled, LongConsumer progress) throws IOException
    {
        Files.walkFileTree(source, new SimpleFileVisitor<>()
        {
            @Override
            public FileVisitResult preVisitDirectory(Path folder, BasicFileAttributes attributes) throws IOException
            {
                if (cancelled.getAsBoolean())
                {
                    throw new IOException("Transfer cancelled");
                }

                Files.createDirectory(target.resolve(source.relativize(folder)));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException
            {
                if (attributes.isSymbolicLink() || cancelled.getAsBoolean())
                {
                    throw new IOException("Symbolic links and cancelled transfers cannot be copied");
                }

                Files.copy(file, target.resolve(source.relativize(file)), StandardCopyOption.COPY_ATTRIBUTES);
                progress.accept(1L);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private static void deleteTree(Path path) throws IOException
    {
        Files.walkFileTree(path, new SimpleFileVisitor<>()
        {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException
            {
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path folder, IOException failure) throws IOException
            {
                if (failure != null)
                {
                    throw failure;
                }

                Files.delete(folder);
                return FileVisitResult.CONTINUE;
            }
        });
    }
    private static final class Transaction
    {
        private final Path root;
        private final Path staging;
        private final List<Path> sources = new ArrayList<>();
        private final List<Path> targets = new ArrayList<>();
        private final List<Path> staged = new ArrayList<>();
        private final List<Path> backups = new ArrayList<>();
        private final List<Path> backedTargets = new ArrayList<>();
        private final boolean move;
        private final boolean replace;
        private final boolean directory;
        private final BooleanSupplier cancelled;
        private final LongConsumer progress;
        private int published;
        private boolean restored = true;

        private Transaction(Path root, Path from, Path to, boolean move, boolean replace,
            BooleanSupplier cancelled, LongConsumer progress) throws IOException
        {
            this.root = root;
            this.move = move;
            this.replace = replace;
            this.cancelled = cancelled;
            this.progress = progress;
            this.directory = Files.isDirectory(from);
            this.staging = Files.createTempDirectory(to.getParent(), ".bbs-write-transfer-");
            this.sources.add(from);
            this.targets.add(to);
        }

        private void stage() throws IOException
        {
            if (!this.directory)
            {
                for (String suffix : SIDECARS)
                {
                    Path sidecar = Path.of(this.sources.getFirst() + suffix);

                    if (Files.exists(sidecar, LinkOption.NOFOLLOW_LINKS))
                    {
                        validate(this.root, sidecar);
                        this.sources.add(sidecar);
                        this.targets.add(Path.of(this.targets.getFirst() + suffix));
                    }
                }
            }

            for (int i = 0; i < this.sources.size(); i++)
            {
                Path stage = this.staging.resolve("new-" + i);

                if (this.cancelled.getAsBoolean())
                {
                    throw new IOException("Transfer cancelled");
                }

                if (this.move)
                {
                    Files.move(this.sources.get(i), stage);
                    this.staged.add(stage);
                    this.progress.accept(1L);
                }
                else
                {
                    copyTree(this.sources.get(i), stage, this.cancelled, this.progress);
                    this.staged.add(stage);
                }
            }
        }

        private void backup() throws IOException
        {
            List<Path> occupied = new ArrayList<>(this.targets);

            if (!this.directory)
            {
                for (String suffix : SIDECARS)
                {
                    Path sidecar = Path.of(this.targets.getFirst() + suffix);

                    if (!occupied.contains(sidecar))
                    {
                        occupied.add(sidecar);
                    }
                }
            }

            for (Path target : occupied)
            {
                if (Files.exists(target, LinkOption.NOFOLLOW_LINKS))
                {
                    validate(this.root, target);

                    if (!this.replace)
                    {
                        throw new FileAlreadyExistsException(target.toString());
                    }

                    Path backup = this.staging.resolve("old-" + this.backups.size());
                    Files.move(target, backup);
                    this.backups.add(backup);
                    this.backedTargets.add(target);
                }
            }
        }

        private void publish() throws IOException
        {
            if (this.cancelled.getAsBoolean())
            {
                throw new IOException("Transfer cancelled");
            }

            for (; this.published < this.staged.size(); this.published++)
            {
                Files.move(this.staged.get(this.published), this.targets.get(this.published));
            }
        }

        private void rollback(IOException failure)
        {
            try
            {
                for (int i = this.published - 1; i >= 0; i--)
                {
                    Files.move(this.targets.get(i), this.staged.get(i));
                }

                for (int i = 0; i < this.backups.size(); i++)
                {
                    Files.move(this.backups.get(i), this.backedTargets.get(i));
                }

                if (this.move)
                {
                    for (int i = 0; i < this.staged.size(); i++)
                    {
                        Files.move(this.staged.get(i), this.sources.get(i));
                    }
                }
            }
            catch (IOException recovery)
            {
                this.restored = false;
                failure.addSuppressed(recovery);
            }
        }

        private void cleanup()
        {
            if (this.restored)
            {
                try
                {
                    deleteTree(this.staging);
                }
                catch (IOException cleanup)
                {
                    System.err.println("Retained transfer staging directory: " + this.staging + ": " + cleanup.getMessage());
                }
            }
        }
    }

}
