package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorHumans;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorPivots;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProject;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProjectReader;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorShapes;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorSkeleton;
import mchorse.bbs_mod.models.mineimator.MineimatorRig;
import mchorse.bbs_mod.resources.Link;

import org.joml.Vector3d;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import javax.imageio.ImageIO;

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
    private final MineimatorFiles files;
    private final MineimatorInstallation installation;
    private final MineimatorSceneries sceneries;
    private final MineimatorReport report;
    private final Map<String, Rigged> models = new HashMap<>();
    /** The path of the copy of each resource, or {@code ""} when there is none. */
    private final Map<String, String> copies = new HashMap<>();
    private final Map<String, MineimatorRig> rigs = new HashMap<>();
    /** The model of each shape, by its text. */
    private final Map<String, String> shapes = new HashMap<>();

    /**
     * @param folder where the project is
     * @param stage where the copies go
     */
    public MineimatorAssets(MineimatorProject project, Path folder, Path stage, MineimatorReport report)
    {
        this.project = project;
        this.files = new MineimatorFiles(folder, stage);
        this.installation = MineimatorInstallation.find(folder);
        this.report = report;
        this.sceneries = new MineimatorSceneries(project, this.files, report);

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
    public Set<String> getPaths()
    {
        return this.files.getPaths();
    }

    MineimatorFiles getFiles()
    {
        return this.files;
    }

    MineimatorInstallation getInstallation()
    {
        return this.installation;
    }

    MineimatorSceneries getSceneries()
    {
        return this.sceneries;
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

        this.project.templates().forEach((id, template) -> pivots.put(id, MineimatorPivots.of(template, this.sceneries.getSize(template))));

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

    /** One picture of a sheet of them, or {@code null}. */
    Link getSprite(String resource, int slot)
    {
        JsonObject data = this.project.resources().get(resource);

        if (data == null || !getText(data, "type").equals("itemsheet"))
        {
            return this.getTexture(resource);
        }

        String copy = this.copies.computeIfAbsent(resource + "#" + slot, (key) -> this.cutSprite(data, slot));

        return copy.isEmpty() ? null : Link.assets(copy);
    }

    private String cutSprite(JsonObject data, int slot)
    {
        String filename = getText(data, "filename");
        Path file = this.files.find(filename);
        JsonArray size = MineimatorProjectReader.array(data, "item_sheet_size");

        try
        {
            BufferedImage image = file == null ? null : ImageIO.read(file.toFile());

            if (image != null)
            {
                int columns = Math.max(1, size.size() < 2 ? 32 : size.get(0).getAsInt());
                int rows = Math.max(1, size.size() < 2 ? 32 : size.get(1).getAsInt());
                int width = Math.max(1, image.getWidth() / columns);
                int height = Math.max(1, image.getHeight() / rows);
                int x = slot % columns * width;
                int y = slot / columns * height;

                if (x >= 0 && y >= 0 && x + width <= image.getWidth() && y + height <= image.getHeight())
                {
                    String path = TEXTURES + this.files.createName(TEXTURES, filename) + ".png";

                    ImageIO.write(image.getSubimage(x, y, width, height), "png", this.files.create(path).toFile());

                    return path;
                }
            }
        }
        catch (IOException exception)
        {
            /* The same as if it was not there */
        }

        this.report.add(MineimatorReport.Reason.MISSING_FILE, filename);

        return "";
    }

    /** The id of the model of a shape, which the ones that look the same share. */
    String getShape(String type, JsonObject shape) throws IOException
    {
        String text = MineimatorShapes.createObj(type, shape);
        String id = this.shapes.get(text);

        if (id == null)
        {
            id = this.files.createName(MODELS, type);

            this.files.write(MODELS + id + "/model.obj", text);
            this.shapes.put(text, id);
        }

        return id;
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

        Path file = this.files.find(filename);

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

            String id = this.files.createName(MODELS, file.getFileName().toString());

            this.files.copy(file, MODELS + id + "/model" + MODEL);

            for (String image : images)
            {
                /* The model names its images from where it is, so they stay beside it */
                Path source = this.files.find(file.getParent(), image);

                if (source == null)
                {
                    this.report.add(MineimatorReport.Reason.MISSING_FILE, image);
                }
                else
                {
                    this.files.copy(source, MODELS + id + "/" + image.replace('\\', '/'));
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
        Path file = this.files.find(filename);

        if (file != null)
        {
            try
            {
                String path = TEXTURES + this.files.createName(TEXTURES, file.getFileName().toString()) + ".png";

                this.files.copy(file, path);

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

    static String getText(JsonObject object, String key)
    {
        return object.has(key) && object.get(key).isJsonPrimitive() ? object.get(key).getAsString() : "";
    }
}
