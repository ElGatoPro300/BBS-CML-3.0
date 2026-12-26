package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorHumans;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorPivots;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProject;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorSkeleton;
import mchorse.bbs_mod.film.project.ProjectPaths;
import mchorse.bbs_mod.models.mineimator.MineimatorRig;
import mchorse.bbs_mod.resources.Link;

import org.joml.Vector3d;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** The files of a project: copies the ones that are used to the stage of the import and says how the film names them. */
public final class MineimatorAssets
{
    private static final String MODELS = "models/";
    private static final String TEXTURES = "textures/";
    private static final String MODEL = ".mimodel";
    private static final List<String> MODEL_IMAGES = List.of("texture", "texture_material", "texture_normal");
    private static final List<String> IMAGES = List.of("skin", "texture", "itemsheet", "blocksheet");

    /**
     * The model of a template.
     *
     * @param id how a form names it
     * @param texture the one of the template, or {@code null} for the one of the model
     * @param stand not {@code null} when it is a model of this mod instead of the one of the project
     */
    public record Rigged(String id, MineimatorRig rig, Link texture, MineimatorSkeleton.Stand stand)
    {}

    private final MineimatorProject project;
    private final Path folder;
    private final Path stage;
    private final MineimatorReport report;
    private final Map<String, Rigged> models = new HashMap<>();
    /** The path of the copy of each resource, or {@code ""} when there is none. */
    private final Map<String, String> copies = new HashMap<>();
    private final Map<String, MineimatorRig> rigs = new HashMap<>();
    private final Set<String> files = new TreeSet<>();
    private final Set<String> names = new HashSet<>();

    /**
     * @param folder where the project is
     * @param stage where the copies go
     */
    public MineimatorAssets(MineimatorProject project, Path folder, Path stage, MineimatorReport report)
    {
        this.project = project;
        this.folder = folder;
        this.stage = stage;
        this.report = report;

        for (Map.Entry<String, JsonObject> entry : project.templates().entrySet())
        {
            Rigged model = this.readModel(entry.getValue());

            if (model != null)
            {
                this.models.put(entry.getKey(), model);
            }
        }
    }

    /** The paths of the copies in the stage. */
    public Set<String> getFiles()
    {
        return this.files;
    }

    /** The model of a template, or {@code null} when it has none. */
    public Rigged getModel(String template)
    {
        return template == null ? null : this.models.get(template);
    }

    public Map<String, MineimatorRig> getRigs()
    {
        Map<String, MineimatorRig> rigs = new HashMap<>();

        this.models.forEach((id, model) -> rigs.put(id, model.rig()));

        return rigs;
    }

    public Map<String, Vector3d> getPivots()
    {
        Map<String, Vector3d> pivots = new HashMap<>();

        this.project.templates().forEach((id, template) -> pivots.put(id, MineimatorPivots.of(template, null)));

        return pivots;
    }

    /** The texture of a resource, or {@code null}. */
    public Link getTexture(String resource)
    {
        JsonObject data = resource == null ? null : this.project.resources().get(resource);

        if (data == null || !IMAGES.contains(getText(data, "type")))
        {
            return null;
        }

        String copy = this.copies.computeIfAbsent(resource, (key) -> this.copyTexture(data));

        return copy.isEmpty() ? null : Link.assets(copy);
    }

    private Rigged readModel(JsonObject template)
    {
        JsonObject state = template.has("model") && template.get("model").isJsonObject() ? template.getAsJsonObject("model") : null;
        Link texture = this.getTexture(getText(template, "model_tex"));

        if (state != null)
        {
            /* The models of Minecraft are not in the project. The ones of people are the ones of this mod */
            return getText(state, "name").equals(MineimatorHumans.NAME) ? createHuman(state, texture) : null;
        }

        String resource = getText(template, "model");
        JsonObject data = this.project.resources().get(resource);

        if (data == null || !getText(data, "type").equals("model"))
        {
            return null;
        }

        String copy = this.copies.computeIfAbsent(resource, (key) -> this.copyModel(resource, data));

        return copy.isEmpty() ? null : new Rigged(copy, this.rigs.get(resource), texture, null);
    }

    private static Rigged createHuman(JsonObject model, Link texture)
    {
        JsonObject state = model.has("state") && model.get("state").isJsonObject() ? model.getAsJsonObject("state") : new JsonObject();
        boolean slim = getText(state, "type").equals("slim");
        String variant = getText(state, "variant").toLowerCase(Locale.ROOT);

        if (texture == null && variant.matches("[a-z_]+"))
        {
            texture = new Link("minecraft", "textures/entity/player/" + (slim ? "slim/" : "wide/") + variant + ".png");
        }

        return new Rigged(slim ? "player/alex" : "player/steve", MineimatorHumans.createRig(slim), texture, MineimatorHumans.createStand());
    }

    private String copyModel(String resource, JsonObject data)
    {
        String filename = getText(data, "filename");

        if (!filename.toLowerCase(Locale.ROOT).endsWith(MODEL))
        {
            this.report.add(MineimatorReport.Reason.MODEL, filename);

            return "";
        }

        Path file = this.find(this.folder, filename);

        if (file == null)
        {
            this.report.add(MineimatorReport.Reason.MISSING_FILE, filename);

            return "";
        }

        try
        {
            String text = Files.readString(file);
            Set<String> images = new HashSet<>();

            this.rigs.put(resource, MineimatorRig.read(text));
            collectImages(JsonParser.parseString(text), images);

            String id = this.createName(MODELS, file, "");

            this.copy(file, MODELS + id + "/model" + MODEL);

            for (String image : images)
            {
                /* The model names its images from where it is, so they stay beside it */
                Path source = this.find(file.getParent(), image);

                if (source == null)
                {
                    this.report.add(MineimatorReport.Reason.MISSING_FILE, image);
                }
                else
                {
                    this.copy(source, MODELS + id + "/" + image.replace('\\', '/'));
                }
            }

            return id;
        }
        catch (IOException | JsonParseException | IllegalStateException | IllegalArgumentException exception)
        {
            this.report.add(MineimatorReport.Reason.MISSING_FILE, filename);

            return "";
        }
    }

    private static void collectImages(JsonElement element, Set<String> images)
    {
        if (element.isJsonArray())
        {
            element.getAsJsonArray().forEach((child) -> collectImages(child, images));
        }
        else if (element.isJsonObject())
        {
            for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet())
            {
                if (MODEL_IMAGES.contains(entry.getKey()) && entry.getValue().isJsonPrimitive() && !entry.getValue().getAsString().isEmpty())
                {
                    images.add(entry.getValue().getAsString());
                }
                else
                {
                    collectImages(entry.getValue(), images);
                }
            }
        }
    }

    private String copyTexture(JsonObject data)
    {
        String filename = getText(data, "filename");
        Path file = this.find(this.folder, filename);

        if (file != null)
        {
            try
            {
                String path = TEXTURES + this.createName(TEXTURES, file, ".png");

                this.copy(file, path);

                return path;
            }
            catch (IOException exception)
            {
                /* The same as if it was not there */
            }
        }

        this.report.add(MineimatorReport.Reason.MISSING_FILE, filename);

        return "";
    }

    private void copy(Path source, String path) throws IOException
    {
        Path target = ProjectPaths.resolve(this.stage, path);

        Files.createDirectories(target.getParent());

        if (this.files.add(path))
        {
            Files.copy(source, target);
        }
    }

    /** A file that is inside of a folder, or {@code null}: a project cannot name files of other places. */
    private Path find(Path parent, String name)
    {
        try
        {
            Path file = name.isEmpty() ? null : ProjectPaths.resolve(parent, name.replace('\\', '/'));

            return file != null && Files.isRegularFile(file) ? file : null;
        }
        catch (IOException | IllegalArgumentException exception)
        {
            return null;
        }
    }

    /** A name for the copy of a file that every system takes and no other copy has. */
    private String createName(String kind, Path file, String extension)
    {
        String full = file.getFileName().toString();
        int dot = full.lastIndexOf('.');
        String base = (dot <= 0 ? full : full.substring(0, dot)).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "_");
        String name = base;

        for (int i = 2; !this.names.add(kind + name); i++)
        {
            name = base + "_" + i;
        }

        return name + extension;
    }

    static String getText(JsonObject object, String key)
    {
        return object.has(key) && object.get(key).isJsonPrimitive() ? object.get(key).getAsString() : "";
    }
}
