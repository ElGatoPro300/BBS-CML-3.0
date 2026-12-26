package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorLook;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProjectReader;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.imageio.ImageIO;

/**
 * The characters and special blocks of Minecraft. Their models are the ones of the installation of Mine-imator of the person,
 * which are copied to their own library with the look that the project gives them.
 */
final class MineimatorCharacters
{
    private static final String TEXTURES = "assets/minecraft/textures/";
    private static final String PATTERNS = "patterns.png";
    private static final int WHITE = 0xFFFFFF;

    private final MineimatorInstallation installation;
    private final MineimatorFiles files;
    private final boolean realistic;
    /** The id of each model, by its text: the ones that look the same share it. */
    private final Map<String, String> ids = new HashMap<>();
    /** The text of each model, by its id. */
    private final Map<String, String> texts = new HashMap<>();

    MineimatorCharacters(MineimatorInstallation installation, MineimatorFiles files, boolean realistic)
    {
        this.installation = installation;
        this.files = files;
        this.realistic = realistic;
    }

    String getText(String id)
    {
        return this.texts.get(id);
    }

    /**
     * @param dressed whether the project gives it a texture, which is then the only one
     * @return the id of the model, or {@code null} when the installation does not have it
     */
    String create(JsonObject template, boolean dressed) throws IOException
    {
        JsonObject model = MineimatorProjectReader.object(template, "model");
        String name = MineimatorProjectReader.string(model, "name", "");
        Map<String, String> state = new HashMap<>();

        for (Map.Entry<String, JsonElement> entry : MineimatorProjectReader.object(model, "state").entrySet())
        {
            state.put(entry.getKey(), entry.getValue().getAsString());
        }

        MineimatorInstallation.Entry entry = this.installation.getModel(name, state);

        if (entry == null)
        {
            return null;
        }

        MineimatorLook look = MineimatorLook.of(entry.data(), state);
        byte[] source = this.installation.read(entry.folder() + look.file());

        if (source == null)
        {
            return null;
        }

        this.dye(look, template, state);

        Map<String, String> images = new LinkedHashMap<>();
        BufferedImage patterns = look.pattern().isEmpty() || dressed ? null : this.createPatterns(look.pattern(), template);
        String tint = MineimatorProjectReader.flag(template, "model_use_blend_color", false) ? MineimatorProjectReader.string(template, "model_blend_color", "") : "";
        JsonObject result = look.apply(parse(source), (texture) ->
        {
            String file = texture.replace('/', '_') + ".png";

            images.put(file, texture);

            return file;
        }, this.installation::getColor, tint.startsWith("#") ? tint : "", patterns != null ? PATTERNS : dressed ? "" : null);

        if (dressed)
        {
            /* The one of its own is only for when a keyframe takes the other away */
            String texture = look.textures().getOrDefault("", MineimatorProjectReader.string(parse(source), "texture", ""));

            result.addProperty("texture", "model.png");
            images.put("model.png", texture);
        }

        if (this.realistic)
        {
            result.addProperty("bend_style", "realistic");
        }

        return this.write(name, result.toString(), images, patterns);
    }

    private static JsonObject parse(byte[] source) throws IOException
    {
        try
        {
            return JsonParser.parseString(new String(source, StandardCharsets.UTF_8)).getAsJsonObject();
        }
        catch (JsonParseException | IllegalStateException exception)
        {
            throw new IOException(exception);
        }
    }

    /** The color of the leather of each piece of an armor. */
    private void dye(MineimatorLook look, JsonObject template, Map<String, String> state)
    {
        JsonObject armor = MineimatorProjectReader.object(template, "armor");

        state.forEach((piece, material) ->
        {
            if (material.equals("leather"))
            {
                String color = MineimatorProjectReader.string(armor, piece + "_dye", "other:leather");

                look.colors().put(piece, color);
                look.colors().put(piece + "_baby", color);
            }
        });
    }

    private String write(String name, String text, Map<String, String> images, BufferedImage patterns) throws IOException
    {
        /* Two with patterns are never compared: their pictures are different */
        String key = patterns == null ? text : text + "\n" + this.ids.size();
        String id = this.ids.get(key);

        if (id != null)
        {
            return id;
        }

        id = this.files.createName("models/", name);

        String folder = "models/" + id + "/";

        this.files.write(folder + "model.mimodel", text);
        this.ids.put(key, id);
        this.texts.put(id, text);

        for (Map.Entry<String, String> entry : images.entrySet())
        {
            BufferedImage image = this.readTexture(entry.getValue());

            if (image != null)
            {
                ImageIO.write(MineimatorImages.square(image), "png", this.files.create(folder + entry.getKey()).toFile());
            }
        }

        if (patterns != null)
        {
            ImageIO.write(patterns, "png", this.files.create(folder + PATTERNS).toFile());
        }

        return id;
    }

    private BufferedImage readTexture(String name) throws IOException
    {
        byte[] bytes = this.installation.read(TEXTURES + name + ".png");

        return bytes == null ? null : ImageIO.read(new ByteArrayInputStream(bytes));
    }

    /** The texture of a banner or a shield: its base, and each pattern in its color over it. */
    private BufferedImage createPatterns(String kind, JsonObject template) throws IOException
    {
        String folder = kind.equals("banner") ? "banner" : "shield";
        BufferedImage base = this.readTexture("entity/" + folder + "_base");

        if (base == null)
        {
            return null;
        }

        BufferedImage image = MineimatorImages.copy(base, base.getWidth(), base.getHeight());
        JsonArray patterns = MineimatorProjectReader.array(template, "pattern_pattern_list");
        JsonArray colors = MineimatorProjectReader.array(template, "pattern_color_list");

        this.drawPattern(image, folder, "base", MineimatorProjectReader.string(template, "pattern_base_color", "white"));

        for (int i = 0; i < patterns.size(); i++)
        {
            this.drawPattern(image, folder, patterns.get(i).getAsString(), i < colors.size() ? colors.get(i).getAsString() : "white");
        }

        return MineimatorImages.square(image);
    }

    private void drawPattern(BufferedImage image, String folder, String pattern, String color) throws IOException
    {
        BufferedImage mask = this.readTexture("entity/" + folder + "/" + pattern);

        if (mask != null)
        {
            String dye = this.installation.getColor("dye:" + color);

            MineimatorImages.draw(image, mask, dye.isEmpty() ? WHITE : Integer.parseUnsignedInt(dye.substring(1), 16));
        }
    }
}
