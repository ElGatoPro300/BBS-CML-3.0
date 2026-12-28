package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorHumans;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorPictures;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorPivots;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProject;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProjectReader;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorShapes;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorSkeleton;
import mchorse.bbs_mod.models.mineimator.MineimatorRig;
import mchorse.bbs_mod.resources.AssetProvider;
import mchorse.bbs_mod.resources.Link;

import org.joml.Vector3d;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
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
    static final String TEXTURES = "textures/";
    private static final String MODEL = ".mimodel";
    private static final List<String> MODEL_IMAGES = List.of("texture", "texture_material", "texture_normal");
    private static final List<String> IMAGES = List.of("skin", "texture", "itemsheet", "blocksheet");

    /**
     * The model of a template.
     *
     * @param id how a form names it
     * @param texture the one of the template, or {@code null} for the one of the model
     * @param stand not {@code null} when it is a model of this mod instead of the one of the project
     * @param layout how the textures that it wears have to be
     * @param image the one that all of the model wears without a texture, or {@code null} when it has none or more than one
     */
    public record Rigged(String id, MineimatorRig rig, Link texture, MineimatorSkeleton.Stand stand, Layout layout, Link image)
    {}

    enum Layout
    {
        /** As the file is. */
        FILE,
        SQUARE,
        /** The skin of a person, with both layers. */
        PLAYER
    }

    private final MineimatorProject project;
    private final MineimatorFiles files;
    private final MineimatorInstallation installation;
    private final MineimatorSceneries sceneries;
    private final MineimatorCharacters characters;
    private final MineimatorMaps maps;
    private final MineimatorReport report;
    private final Map<String, Rigged> models = new HashMap<>();
    /** The path of the copy of each resource, or {@code ""} when there is none. */
    private final Map<String, String> copies = new HashMap<>();
    private final Map<String, MineimatorRig> rigs = new HashMap<>();
    /** The only picture of each model, by its id. */
    private final Map<String, Link> images = new HashMap<>();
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
        this.maps = new MineimatorMaps(project, this.files, this.installation);
        this.characters = new MineimatorCharacters(this.installation, this.files, project.realistic());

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
        return this.getTexture(resource, Layout.FILE);
    }

    Link getTexture(String resource, Layout layout)
    {
        JsonObject data = resource == null ? null : this.project.resources().get(resource);

        if (data == null || !IMAGES.contains(getText(data, "type")))
        {
            return null;
        }

        String copy = this.copies.computeIfAbsent(resource + "@" + layout, (key) -> this.copyTexture(data, layout));

        return copy.isEmpty() ? null : Link.assets(copy);
    }

    /** The texture of a model at a frame, or {@code null} for its own. */
    Link getTexture(String text, String template, Rigged model)
    {
        JsonObject data = this.project.templates().get(template);
        MineimatorPictures pictures = MineimatorPictures.parse(text).complete(getText(data, "model_tex_material"), getText(data, "model_tex_normal"));
        Link own = this.getTexture(pictures.texture(), model.layout());
        Link texture = own == null ? model.texture() : own;

        if (pictures.isPlain() || texture == null && model.image() == null)
        {
            return texture;
        }

        return this.maps.dress(texture == null ? model.image() : texture, pictures, (id) -> this.getTexture(id, model.layout()));
    }

    MineimatorMaps getMaps()
    {
        return this.maps;
    }

    /** The pixels of a picture of the project, or {@code null}. */
    BufferedImage getPicture(String resource)
    {
        Link link = this.getTexture(resource);

        return link == null ? null : this.maps.read(link);
    }

    /** @param fallback the one of a picture that cannot be read */
    int getWidth(Link link, int fallback)
    {
        BufferedImage image = this.maps.read(link);

        return image == null ? fallback : image.getWidth();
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
        return this.getShape(type, MineimatorShapes.createObj(type, shape));
    }

    /** @param text the text of its OBJ model */
    String getShape(String type, String text) throws IOException
    {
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
        String skin = getText(template, "model_tex");

        if (state != null)
        {
            /* The models of Minecraft are not in the project. The ones of people are the ones of this mod */
            return getText(state, "name").equals(MineimatorHumans.NAME) ? this.createHuman(state, this.getTexture(skin, Layout.PLAYER)) : this.createCharacter(template, this.getTexture(skin, Layout.SQUARE));
        }

        String resource = getText(template, "model");
        JsonObject data = this.project.resources().get(resource);

        if (data == null || !getText(data, "type").equals("model"))
        {
            return null;
        }

        String copy = this.copies.computeIfAbsent(resource, (key) -> this.copyModel(resource, data));

        return copy.isEmpty() ? null : new Rigged(copy, this.rigs.get(resource), this.getTexture(skin), null, Layout.FILE, this.images.get(copy));
    }

    /** A character or a special block, or {@code null} when the installation is not there. */
    private Rigged createCharacter(JsonObject template, Link texture)
    {
        try
        {
            String id = this.characters.create(template, texture != null);

            return id == null ? null : new Rigged(id, MineimatorRig.read(this.characters.getText(id)), texture, null, Layout.SQUARE, findImage(id, this.characters.getText(id)));
        }
        catch (IOException exception)
        {
            return null;
        }
    }

    /** The only picture of a model, or {@code null}. */
    private static Link findImage(String id, String text)
    {
        Set<String> images = new HashSet<>();

        collectImages(JsonParser.parseString(text), images);

        return images.size() == 1 ? Link.assets(MODELS + id + "/" + images.iterator().next().replace('\\', '/')) : null;
    }

    private Rigged createHuman(JsonObject model, Link texture)
    {
        JsonObject state = model.has("state") && model.get("state").isJsonObject() ? model.getAsJsonObject("state") : new JsonObject();
        boolean slim = getText(state, "type").equals("slim");
        String variant = getText(state, "variant").toLowerCase(Locale.ROOT);

        if (texture == null && variant.matches("[a-z_]+"))
        {
            texture = new Link("minecraft", "textures/entity/player/" + (slim ? "slim/" : "wide/") + variant + ".png");
        }

        return new Rigged(this.getHuman(slim ? "player/alex" : "player/steve"), MineimatorHumans.createRig(slim), texture, MineimatorHumans.createStand(), Layout.PLAYER, new Link("minecraft", "textures/entity/player/" + (slim ? "slim/alex.png" : "wide/steve.png")));
    }

    /** In the realistic style, the elbows and knees of a person are curves: a copy of the model of this mod says so. */
    private String getHuman(String id)
    {
        AssetProvider provider = BBSMod.getProvider();

        if (!this.project.realistic() || provider == null)
        {
            return id;
        }

        return this.copies.computeIfAbsent("model@" + id, (key) ->
        {
            try
            {
                return this.copyHuman(provider, id);
            }
            catch (IOException | JsonParseException | IllegalStateException exception)
            {
                return id;
            }
        });
    }

    private String copyHuman(AssetProvider provider, String id) throws IOException
    {
        String folder = MODELS + id + "/";
        String name = this.files.createName(MODELS, id.substring(id.indexOf('/') + 1));

        for (Link link : provider.getLinksFromPath(Link.assets(folder), true))
        {
            if (link.path.endsWith("/") || !link.path.startsWith(folder))
            {
                continue;
            }

            String path = MODELS + name + "/" + link.path.substring(folder.length());

            try (InputStream stream = provider.getAsset(link))
            {
                byte[] bytes = stream.readAllBytes();

                if (link.path.equals(folder + "config.json"))
                {
                    JsonObject config = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();

                    MineimatorProjectReader.object(config, "bends").entrySet().forEach((bend) -> bend.getValue().getAsJsonObject().addProperty("smooth", true));
                    this.files.write(path, config.toString());
                }
                else
                {
                    Files.write(this.files.create(path), bytes);
                }
            }
        }

        return name;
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

            this.images.put(id, findImage(id, text));

            if (this.project.realistic())
            {
                JsonObject model = JsonParser.parseString(text).getAsJsonObject();

                model.addProperty("bend_style", "realistic");
                this.files.write(MODELS + id + "/model" + MODEL, model.toString());
            }
            else
            {
                this.files.copy(file, MODELS + id + "/model" + MODEL);
            }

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

    private String copyTexture(JsonObject data, Layout layout)
    {
        String filename = getText(data, "filename");
        Path file = this.files.find(filename);

        if (file != null)
        {
            try
            {
                String path = TEXTURES + this.files.createName(TEXTURES, file.getFileName().toString()) + ".png";

                this.copyTexture(file, path, layout);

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

    private void copyTexture(Path file, String path, Layout layout) throws IOException
    {
        BufferedImage image = layout == Layout.FILE ? null : ImageIO.read(file.toFile());
        BufferedImage result = image == null ? null : layout == Layout.PLAYER ? MineimatorImages.createSkin(image) : MineimatorImages.square(image);

        if (result == image)
        {
            this.files.copy(file, path);
        }
        else
        {
            ImageIO.write(result, "png", this.files.create(path).toFile());
        }
    }

    static String getText(JsonObject object, String key)
    {
        return object.has(key) && object.get(key).isJsonPrimitive() ? object.get(key).getAsString() : "";
    }
}
