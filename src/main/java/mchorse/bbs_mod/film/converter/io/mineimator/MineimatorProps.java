package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorNode;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorPivots;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorPlacement;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProject;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProjectReader;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorShapes;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorValue;
import mchorse.bbs_mod.forms.forms.BillboardForm;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.forms.ExtrudedForm;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.forms.forms.LightForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.lighting.DynamicLightSource;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueLink;

import net.minecraft.block.BlockState;

import org.joml.Vector3d;

import com.google.gson.JsonObject;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/** Makes the forms of the objects of a project that are not models: shapes, blocks, items, texts and sceneries. */
final class MineimatorProps
{
    /** What an object without a texture is: white, as its colors are all it shows. */
    private static final Link WHITE = Link.assets("textures/pixel.png");
    private static final String NONE = "none";
    private static final String FONTS = "fonts/";
    private static final int MAX_REPEAT = 64;
    private static final Set<String> LIGHTS = Set.of("pointlight", "spotlight", "lightsource");
    /** How many different radii a light has in each block. */
    private static final double RADIUS_STEPS = 4D;
    /** Wide enough to break the lines of a text only where the project does. */
    private static final int MAX_WIDTH = 100000;

    private final MineimatorProject project;
    private final MineimatorAssets assets;
    private final MineimatorReport report;
    /** The name of the font of each resource, {@code ""} for the one of the game. */
    private final Map<String, String> fonts = new HashMap<>();

    MineimatorProps(MineimatorProject project, MineimatorAssets assets, MineimatorReport report)
    {
        this.project = project;
        this.assets = assets;
        this.report = report;
    }

    /** Whether an object shows nothing in the project either. */
    boolean isEmpty(MineimatorNode node)
    {
        JsonObject template = this.getTemplate(node);

        return node.timeline.is("scenery") && (template == null || !this.project.resources().containsKey(MineimatorProjectReader.string(template, "scenery", "")));
    }

    private JsonObject getTemplate(MineimatorNode node)
    {
        return node.timeline.template() == null ? null : this.project.templates().get(node.timeline.template());
    }

    /** @return {@code null} when there is nothing like it in this mod */
    MineimatorProp create(MineimatorNode node)
    {
        if (LIGHTS.contains(node.timeline.type()))
        {
            return createLight(node);
        }

        JsonObject template = this.getTemplate(node);

        if (template == null)
        {
            return null;
        }

        String type = node.timeline.type();

        return switch (type)
        {
            case "block" -> this.createBlock(template);
            case "scenery" -> this.createScenery(template);
            case "item" -> this.createItem(node, MineimatorProjectReader.object(template, "item"));
            case "text" -> this.createText(node, MineimatorProjectReader.object(template, "text"));
            default -> MineimatorShapes.isShape(type) ? this.createShape(node, type, MineimatorProjectReader.object(template, "shape")) : null;
        };
    }

    /** A light here is a level and a radius: it has no color and goes everywhere. */
    private static MineimatorProp createLight(MineimatorNode node)
    {
        LightForm form = new LightForm();

        return new MineimatorProp(form, new Vector3d(), List.of(
            new MineimatorChoice<>(node, form.level, () -> String.valueOf(getLevel(node.getLight())), Integer::valueOf),
            new MineimatorChoice<>(node, form.radius, () -> String.valueOf(getRadius(node)), Float::valueOf)
        ));
    }

    /** The level that is as bright as a light: the levels of the game are darker than a line, except the last one. */
    private static int getLevel(double brightness)
    {
        double light = Math.max(0D, Math.min(1D, brightness));

        return (int) Math.round(DynamicLightSource.MAX_LUMINANCE * 4D * light / (1D + 3D * light));
    }

    /** There only the end of the range fades and here all of it does: at half of the light they are the same. */
    private static float getRadius(MineimatorNode node)
    {
        double range = node.get(MineimatorValue.LIGHT_RANGE) / MineimatorPlacement.BLOCK * (2D - Math.min(1D, node.get(MineimatorValue.LIGHT_FADE_SIZE)));

        return (float) (Math.round(Math.max(1D, Math.min(DynamicLightSource.MAX_RADIUS, range)) * RADIUS_STEPS) / RADIUS_STEPS);
    }

    private MineimatorProp createShape(MineimatorNode node, String type, JsonObject shape)
    {
        String own = MineimatorProjectReader.string(shape, "tex", "");
        ValueLink texture;
        MineimatorProp prop;

        if (type.equals("surface") && MineimatorProjectReader.flag(shape, "face_camera", false))
        {
            BillboardForm form = new BillboardForm();

            form.billboard.set(true);
            texture = form.texture;
            prop = new MineimatorProp(form, new Vector3d(), List.of(this.createTexture(node, texture, own)));
        }
        else
        {
            ModelForm form = new ModelForm();

            try
            {
                form.model.set(this.assets.getShape(type, shape));
            }
            catch (IOException exception)
            {
                return null;
            }

            texture = form.texture;
            prop = new MineimatorProp(form, new Vector3d(), List.of(this.createTexture(node, texture, own)));
        }

        return prop;
    }

    private MineimatorChoice<Link> createTexture(MineimatorNode node, ValueLink property, String own)
    {
        return new MineimatorChoice<>(node, property, node::getTexture, (id) ->
        {
            Link texture = this.assets.getTexture(id.isEmpty() ? own : id);

            return texture != null || id.isEmpty() || id.equals(NONE) ? orWhite(texture) : orWhite(this.assets.getTexture(own));
        });
    }

    private static Link orWhite(Link texture)
    {
        return texture == null ? WHITE : texture;
    }

    private MineimatorProp createBlock(JsonObject template)
    {
        BlockState state = MineimatorBlocks.getState(this.assets.getInstallation(), MineimatorProjectReader.object(template, "block"));
        Vector3d repeat = MineimatorPivots.getRepeat(template);

        if (state == null)
        {
            return null;
        }

        BlockForm form = new BlockForm();

        form.blockState.set(state);
        form.repeatX.set(getRepeat(repeat.x));
        form.repeatY.set(getRepeat(repeat.z));
        form.repeatZ.set(getRepeat(repeat.y));
        form.repeatSymmetricX.set(true);
        form.repeatSymmetricZ.set(true);

        /* The origin of a block is a corner there, and the middle of its bottom here */
        return new MineimatorProp(form, new Vector3d(repeat.x * 8D, 0D, repeat.y * 8D), List.of());
    }

    private static int getRepeat(double repeat)
    {
        return (int) Math.max(1D, Math.min(MAX_REPEAT, repeat));
    }

    private MineimatorProp createScenery(JsonObject template)
    {
        MineimatorSceneries.Scenery scenery = this.assets.getSceneries().get(template);

        if (scenery == null || !MineimatorPivots.getRepeat(template).equals(new Vector3d(1D)))
        {
            return null;
        }

        StructureForm form = new StructureForm();

        form.structure.set(scenery.id());

        return new MineimatorProp(form, new Vector3d(scenery.size().x * 8D, 0D, scenery.size().y * 8D), List.of());
    }

    private MineimatorProp createItem(MineimatorNode node, JsonObject item)
    {
        boolean thick = MineimatorProjectReader.flag(item, "3d", true);
        boolean faces = MineimatorProjectReader.flag(item, "face_camera", false);
        Supplier<String> source = () -> node.getTexture() + "\n" + (node.is(MineimatorValue.CUSTOM_ITEM_SLOT)
            ? node.text(MineimatorValue.ITEM_NAME) + "\n" + (int) node.get(MineimatorValue.ITEM_SLOT)
            : MineimatorProjectReader.string(item, "name", "") + "\n" + (int) MineimatorProjectReader.number(item, "slot", 0D));
        String own = MineimatorProjectReader.string(item, "tex", "");
        /* From the left bottom corner of the picture to its middle */
        Vector3d offset = new Vector3d(8D, 8D, thick ? 0.5D : 0D);

        if (thick)
        {
            ExtrudedForm form = new ExtrudedForm();

            form.billboard.set(faces);

            return new MineimatorProp(form, offset, List.of(new MineimatorChoice<>(node, form.texture, source, (text) -> this.getItem(own, text))));
        }

        BillboardForm form = new BillboardForm();

        form.billboard.set(faces);

        return new MineimatorProp(form, offset, List.of(new MineimatorChoice<>(node, form.texture, source, (text) -> this.getItem(own, text))));
    }

    /** @param text the texture its keyframes say, the name of the item and its place in the sheet */
    private Link getItem(String own, String text)
    {
        String[] parts = text.split("\n", -1);
        int slot = Integer.parseInt(parts[2]);
        Link texture = this.assets.getSprite(parts[0], slot);

        if (texture == null)
        {
            texture = this.assets.getSprite(own, slot);
        }

        if (texture != null)
        {
            return texture;
        }

        String name = parts[1].isEmpty() ? this.assets.getInstallation().getItem(slot) : parts[1];

        return name.isEmpty() ? WHITE : new Link("minecraft", "textures/" + (name.contains("/") ? name : "item/" + name) + ".png");
    }

    private MineimatorProp createText(MineimatorNode node, JsonObject text)
    {
        LabelForm form = new LabelForm();
        String font = MineimatorProjectReader.string(text, "font", "");

        form.billboard.set(MineimatorProjectReader.flag(text, "face_camera", false));
        form.max.set(MAX_WIDTH);
        form.anchorLines.set(true);

        List<MineimatorChoice<?>> choices = List.of(
            new MineimatorChoice<>(node, form.text, () -> node.text(MineimatorValue.TEXT), (value) -> value),
            new MineimatorChoice<>(node, form.font, () -> node.text(MineimatorValue.TEXT_FONT), (value) -> this.getFont(value.isEmpty() ? font : value)),
            new MineimatorChoice<>(node, form.anchorX, () -> node.text(MineimatorValue.TEXT_HALIGN), (value) -> getAnchor(value, "left", "right")),
            new MineimatorChoice<>(node, form.anchorY, () -> node.text(MineimatorValue.TEXT_VALIGN), (value) -> getAnchor(value, "top", "bottom"))
        );

        return new MineimatorProp(form, new Vector3d(0D, 0D, MineimatorProjectReader.flag(text, "3d", false) ? 0.5D : 0D), choices);
    }

    private static float getAnchor(String align, String start, String end)
    {
        return align.equals(start) ? 0F : align.equals(end) ? 1F : 0.5F;
    }

    private String getFont(String resource)
    {
        JsonObject data = this.project.resources().get(resource);

        if (data == null || !MineimatorProjectReader.string(data, "type", "").equals("font"))
        {
            return "";
        }

        return this.fonts.computeIfAbsent(resource, (key) ->
        {
            MineimatorFiles files = this.assets.getFiles();
            String filename = MineimatorProjectReader.string(data, "filename", "");

            try
            {
                if (files.find(filename) != null)
                {
                    String name = files.createName(FONTS, filename);

                    files.copy(files.find(filename), FONTS + name + (filename.toLowerCase().endsWith(".otf") ? ".otf" : ".ttf"));

                    return name;
                }
            }
            catch (IOException exception)
            {
                /* The same as if it was not there */
            }

            this.report.add(MineimatorReport.Reason.MISSING_FILE, filename);

            return "";
        });
    }
}
