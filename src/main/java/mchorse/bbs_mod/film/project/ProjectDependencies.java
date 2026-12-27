package mchorse.bbs_mod.film.project;

import mchorse.bbs_mod.data.DataParser;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.resources.PbrLinks;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/** Resolves serialized Film references and dependencies within JSON assets without UI state. */
public final class ProjectDependencies
{
    private static final int MAX_FILES = 10000;
    private static final int MAX_JSON = 16 * 1024 * 1024;
    private static final String PNG = ".png";
    private static final String ANIMATION = ".mcmeta";

    private final ProjectAssetSource assets;
    private final Set<String> files = new LinkedHashSet<>();
    private final Set<String> missing = new TreeSet<>();
    private final Deque<String> pending = new ArrayDeque<>();
    private List<String> fonts;

    public ProjectDependencies(Path root)
    {
        this(ProjectAssetSource.directory(root));
    }

    public ProjectDependencies(ProjectAssetSource assets)
    {
        this.assets = assets;
    }

    public Set<String> collect(MapType film) throws IOException
    {
        this.files.clear();
        this.missing.clear();
        this.pending.clear();
        this.fonts = null;

        ProjectReferenceWalker.walk(film, true, (role, value) ->
        {
            this.addReference(role, value, true);

            return value;
        });

        while (!this.pending.isEmpty())
        {
            this.scanAsset(this.pending.removeFirst());
        }

        return Set.copyOf(this.files);
    }

    /** @return the references of the last collected film whose files were not found, sorted */
    public List<String> getMissing()
    {
        return List.copyOf(this.missing);
    }

    private void scanAsset(String file) throws IOException
    {
        if (!file.endsWith(".json") && !file.endsWith(".gltf") && !file.endsWith(".bbmodel"))
        {
            return;
        }

        BaseType data;

        try (InputStream input = this.assets.open(file))
        {
            byte[] bytes = input.readNBytes(MAX_JSON + 1);

            if (bytes.length > MAX_JSON)
            {
                throw new IOException("JSON dependency is too large: " + file);
            }

            data = DataParser.parse(new String(bytes, StandardCharsets.UTF_8));
        }

        Path folder = Path.of(file).resolveSibling("");

        ProjectReferenceWalker.walk(data, false, (role, value) ->
        {
            if (role == ReferenceRole.RELATIVE)
            {
                Path candidate = ProjectPaths.relativeCandidate(folder, value);
                String name = candidate == null ? null : candidate.toString().replace('\\', '/');

                if (name != null && this.assets.isFile(name))
                {
                    this.add(name);
                }
            }
            else
            {
                /* Only a link is surely a reference there: "model" and "effect" can be any other text */
                this.addReference(role, value, role == ReferenceRole.ASSET || role == ReferenceRole.STRUCTURE_FILE);
            }

            return value;
        });
    }

    private void addReference(ReferenceRole role, String value, boolean report) throws IOException
    {
        if (role == ReferenceRole.STRUCTURE && ProjectReferenceFiles.path(role, value, List.of()) == null)
        {
            /* Of the world or the game: whoever knows them has to turn them into assets first */
            return;
        }

        String path = ProjectReferenceFiles.path(role, value, role == ReferenceRole.FONT ? this.getFonts() : List.of());

        if ((path == null || !this.addPath(path)) && report)
        {
            this.missing.add(path == null ? value : path);
        }
    }

    private List<String> getFonts() throws IOException
    {
        if (this.fonts == null)
        {
            this.fonts = this.assets.list(ProjectReferenceFiles.FONTS);
        }

        return this.fonts;
    }

    /** @return whether there is a file, or a folder with files, in the path */
    private boolean addPath(String path) throws IOException
    {
        if (!isPortable(path))
        {
            return false;
        }

        if (this.assets.isFile(path))
        {
            this.add(path);

            return true;
        }

        List<String> children = this.assets.list(path);

        for (String child : children)
        {
            this.add(child);
        }

        return !children.isEmpty();
    }

    /** A name typed by hand can be no path at all: that is a missing file, not an export that fails. */
    private static boolean isPortable(String path)
    {
        try
        {
            ProjectPaths.validate(path);
            Path.of(path);

            return true;
        }
        catch (IOException | InvalidPathException invalid)
        {
            return false;
        }
    }

    private void add(String file) throws IOException
    {
        ProjectPaths.validate(file);

        if (!this.files.add(file))
        {
            return;
        }

        this.pending.addLast(file);

        if (file.toLowerCase(Locale.ROOT).endsWith(PNG))
        {
            this.addCompanions(file);
        }

        if (this.files.size() > MAX_FILES)
        {
            throw new IOException("Too many project assets");
        }
    }

    /** The files a texture is drawn with that no document names: its PBR maps and the animation of each one. */
    private void addCompanions(String texture) throws IOException
    {
        String stem = texture.substring(0, texture.length() - PNG.length());

        for (String image : List.of(texture, stem + PbrLinks.NORMAL, stem + PbrLinks.SPECULAR))
        {
            for (String companion : List.of(image, image + ANIMATION))
            {
                if (!this.files.contains(companion) && this.assets.isFile(companion))
                {
                    this.files.add(companion);
                }
            }
        }
    }
}
