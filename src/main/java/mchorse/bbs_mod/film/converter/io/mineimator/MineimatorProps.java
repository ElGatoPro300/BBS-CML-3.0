package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorMotion;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorNode;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorParticles;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorPictures;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorPivots;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProject;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProjectReader;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorRecording;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorShapes;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorValue;
import mchorse.bbs_mod.forms.forms.BillboardForm;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.forms.ExtrudedForm;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.ShapeForm;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

import net.minecraft.world.level.block.state.BlockState;

import org.joml.Vector3d;

import com.google.gson.JsonObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** Makes the forms of the objects of a project that are not models: shapes, blocks, items, texts and sceneries. */
final class MineimatorProps
{
    /** What an object without a texture is: white, as its colors are all it shows. */
    private static final Link WHITE = Link.assets("textures/pixel.png");
    private static final String NONE = "none";
    private static final String FONTS = "fonts/";
    private static final int MAX_REPEAT = 64;
    private static final double NORMALS = 0.01D;
    private static final double FONT_PIXEL = 8D / 48D;
    /** Wide enough to break the lines of a text only where the project does. */
    private static final int MAX_WIDTH = 100000;

    private final MineimatorProject project;
    private final MineimatorAssets assets;
    private final MineimatorReport report;
    private final MineimatorLights lights;
    private final MineimatorVideos videos;
    private final MineimatorSpawners spawners;
    /** The name of the font of each resource, {@code ""} for the one of the game. */
    private final Map<String, String> fonts = new HashMap<>();

    /** @param origin where the center of the project is in the world, in blocks */
    MineimatorProps(MineimatorProject project, MineimatorAssets assets, MineimatorReport report, Vector3d origin)
    {
        this.project = project;
        this.assets = assets;
        this.report = report;
        this.lights = new MineimatorLights(project, assets);
        this.videos = new MineimatorVideos(project, assets.getFiles(), report);
        this.spawners = new MineimatorSpawners(project, assets, origin);
    }

    /** The pictures of the material and of the normals of a template that is not a model, besides the ones of its keyframes. */
    static MineimatorPictures getMaps(JsonObject template)
    {
        String type = MineimatorProjectReader.string(template, "type", "");
        JsonObject look = MineimatorProjectReader.object(template, MineimatorShapes.isShape(type) ? "shape" : type.equals("item") ? "item" : "block");

        return new MineimatorPictures("", "", "").complete(MineimatorProjectReader.string(look, "tex_material", ""), MineimatorProjectReader.string(look, "tex_normal", ""));
    }

    /** Whether an object shows nothing in the project either. */
    boolean isEmpty(MineimatorNode node)
    {
        JsonObject template = this.getTemplate(node);

        return node.timeline.is("scenery") && (template == null || !this.project.resources().containsKey(MineimatorProjectReader.string(template, "scenery", "")));
    }

    /** Whether a spawner has something that the particles of this mod do not. */
    boolean isPartial(MineimatorNode node)
    {
        if (MineimatorLights.isLight(node))
        {
            return this.lights.isPartial(node);
        }

        JsonObject template = this.getTemplate(node);

        return template != null && MineimatorParticles.isPartial(MineimatorProjectReader.object(template, "particles"));
    }

    private JsonObject getTemplate(MineimatorNode node)
    {
        return node.timeline.template() == null ? null : this.project.templates().get(node.timeline.template());
    }

    /** @return {@code null} when there is nothing like it in this mod */
    MineimatorProp create(MineimatorNode node)
    {
        if (MineimatorLights.isLight(node))
        {
            return this.lights.create(node);
        }

        if (node.timeline.is(MineimatorVideos.TYPE))
        {
            return this.videos.create(node);
        }

        if (node.timeline.is("path"))
        {
            return this.createPath(node);
        }

        JsonObject template = this.getTemplate(node);

        if (template == null)
        {
            return null;
        }

        String type = node.timeline.type();

        return switch (type)
        {
            case MineimatorSpawners.TYPE -> this.spawners.create(node, MineimatorProjectReader.object(template, "particles"));
            case "block" -> this.createBlock(template);
            case "scenery" -> this.createScenery(template);
            case "item" -> this.createItem(node, MineimatorProjectReader.object(template, "item"));
            case "text" -> this.createText(node, MineimatorProjectReader.object(template, "text"));
            default -> MineimatorShapes.isShape(type) ? this.createShape(node, type, MineimatorProjectReader.object(template, "shape")) : null;
        };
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
            prop = new MineimatorProp(form, new Vector3d(), List.of(this.createTexture(node, texture, own), createNormals(node, form.pbrNormalIntensity)));
        }
        else
        {
            ShapeForm form = new ShapeForm();

            form.setSpec(MineimatorShapes.read(type, shape));

            texture = form.texture;
            prop = new MineimatorProp(form, new Vector3d(), List.of(this.createTexture(node, texture, own), createNormals(node, form.pbrNormalIntensity)));
        }

        return prop;
    }

    /** A path that something follows, or that shows a shape. */
    private MineimatorProp createPath(MineimatorNode node)
    {
        MineimatorCurve curve = MineimatorCurve.create(node);

        if (curve == null)
        {
            return node.isTube() ? this.createTube(node) : null;
        }

        List<MineimatorTrack<?>> tracks = new ArrayList<>(curve.getTracks());

        tracks.add(this.createTubeTexture(node, curve.getForm().texture));

        return new MineimatorProp(curve.getForm(), new Vector3d(), tracks);
    }

    private MineimatorChoice<Link> createTubeTexture(MineimatorNode node, ValueLink property)
    {
        return new MineimatorChoice<>(node, property, node::getTexture, (id) -> orWhite(this.assets.getTexture(id)));
    }

    /** What a path shows along its curve, as a model of how it is now. */
    private MineimatorProp createTube(MineimatorNode node)
    {
        ModelForm form = new ModelForm();
        String tube = node.createTube();

        if (tube == null)
        {
            return null;
        }

        try
        {
            form.model.set(this.assets.getShape(node.timeline.type(), tube));
        }
        catch (IOException exception)
        {
            return null;
        }

        return new MineimatorProp(form, new Vector3d(), List.of(this.createTubeTexture(node, form.texture)));
    }

    private MineimatorChoice<Link> createTexture(MineimatorNode node, ValueLink property, String own)
    {
        MineimatorPictures maps = getMaps(this.getTemplate(node));

        return new MineimatorChoice<>(node, property, () -> node.getPictures().toText(), (text) ->
        {
            MineimatorPictures pictures = MineimatorPictures.parse(text).complete(maps.material(), maps.normal());
            String id = pictures.texture();
            Link texture = this.assets.getTexture(id.isEmpty() ? own : id);

            if (texture == null && !id.isEmpty() && !id.equals(NONE))
            {
                texture = this.assets.getTexture(own);
            }

            return orWhite(this.assets.getMaps().dress(texture, pictures, this.assets::getTexture));
        });
    }

    private static MineimatorRecorded<Float> createNormals(MineimatorNode node, ValueFloat property)
    {
        return MineimatorRecorded.ofNumber(node, property, NORMALS, node::getNormalStrength);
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
        form.randomModels.set(MineimatorProjectReader.flag(MineimatorProjectReader.object(template, "block"), "randomize", false));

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

        Vector3d repeat = MineimatorPivots.getRepeat(template);

        if (scenery == null)
        {
            return null;
        }

        StructureForm form = new StructureForm();

        form.structure.set(scenery.id());
        form.repeatX.set(getRepeat(repeat.x));
        form.repeatY.set(getRepeat(repeat.z));
        form.repeatZ.set(getRepeat(repeat.y));

        return new MineimatorProp(form, new Vector3d(scenery.size().x * repeat.x * 8D, 0D, scenery.size().y * repeat.y * 8D), List.of());
    }

    private MineimatorProp createItem(MineimatorNode node, JsonObject item)
    {
        boolean thick = MineimatorProjectReader.flag(item, "3d", true);
        boolean faces = MineimatorProjectReader.flag(item, "face_camera", false);
        MineimatorPictures maps = getMaps(this.getTemplate(node));
        Supplier<String> source = () -> node.getPictures().complete(maps.material(), maps.normal()).toText() + "\n" + (node.is(MineimatorValue.CUSTOM_ITEM_SLOT)
            ? node.text(MineimatorValue.ITEM_NAME) + "\n" + (int) node.get(MineimatorValue.ITEM_SLOT)
            : MineimatorProjectReader.string(item, "name", "") + "\n" + (int) MineimatorProjectReader.number(item, "slot", 0D));
        String own = MineimatorProjectReader.string(item, "tex", "");
        /* From the left bottom corner of the picture to its middle */
        Vector3d offset = new Vector3d(8D, 8D, thick ? 0.5D : 0D);
        MineimatorMotion motion = new MineimatorMotion(MineimatorProjectReader.flag(item, "bounce", false), MineimatorProjectReader.flag(item, "spin", false), new Vector3d(8D, thick ? 0.5D : 0D, 0D));

        if (thick)
        {
            ExtrudedForm form = new ExtrudedForm();

            form.billboard.set(faces);

            return new MineimatorProp(form, offset, List.of(new MineimatorChoice<>(node, form.texture, source, (text) -> this.getItem(own, text)), createNormals(node, form.pbrNormalIntensity)), 1D, motion);
        }

        BillboardForm form = new BillboardForm();

        form.billboard.set(faces);

        return new MineimatorProp(form, offset, List.of(new MineimatorChoice<>(node, form.texture, source, (text) -> this.getItem(own, text)), createNormals(node, form.pbrNormalIntensity)), 1D, motion);
    }

    /** @param text the pictures its keyframes say, the name of the item and its place in the sheet, each in a line */
    private Link getItem(String own, String text)
    {
        int last = text.lastIndexOf('\n');
        int before = text.lastIndexOf('\n', last - 1);
        int slot = Integer.parseInt(text.substring(last + 1));
        MineimatorPictures pictures = MineimatorPictures.parse(text.substring(0, before));

        return this.assets.getMaps().dress(this.getItem(own, pictures.texture(), text.substring(before + 1, last), slot), pictures, (id) -> this.assets.getSprite(id, slot));
    }

    private Link getItem(String own, String resource, String item, int slot)
    {
        Link texture = this.assets.getSprite(resource, slot);

        if (texture == null)
        {
            texture = this.assets.getSprite(own, slot);
        }

        if (texture != null)
        {
            return texture;
        }

        String name = item.isEmpty() ? this.assets.getInstallation().getItem(slot) : item;

        return name.isEmpty() ? WHITE : new Link("minecraft", "textures/" + (name.contains("/") ? name : "item/" + name) + ".png");
    }

    private MineimatorProp createText(MineimatorNode node, JsonObject text)
    {
        LabelForm form = new LabelForm();
        String font = MineimatorProjectReader.string(text, "font", "");

        form.billboard.set(MineimatorProjectReader.flag(text, "face_camera", false));
        form.max.set(MAX_WIDTH);
        form.anchorLines.set(true);

        List<MineimatorTrack<?>> tracks = List.of(
            new MineimatorChoice<>(node, form.text, () -> node.text(MineimatorValue.TEXT), (value) -> value),
            new MineimatorChoice<>(node, form.font, () -> node.text(MineimatorValue.TEXT_FONT), (value) -> this.getFont(value.isEmpty() ? font : value)),
            new MineimatorChoice<>(node, form.anchorX, () -> node.text(MineimatorValue.TEXT_HALIGN), (value) -> getAnchor(value, "left", "right")),
            new MineimatorChoice<>(node, form.anchorY, () -> node.text(MineimatorValue.TEXT_VALIGN), (value) -> getAnchor(value, "top", "bottom")),
            /* A pixel of the picture of a font, that has them smaller when it is not the one of the game */
            MineimatorRecorded.ofStep(node, form.outlineWidth, () -> node.is(MineimatorValue.TEXT_OUTLINE) ? this.getFont(node.text(MineimatorValue.TEXT_FONT).isEmpty() ? font : node.text(MineimatorValue.TEXT_FONT)).isEmpty() ? 1D : FONT_PIXEL : 0D),
            new MineimatorRecorded<>(form.outlineColor, MineimatorRecording.ofTint(node), () -> node.getColor(MineimatorValue.TEXT_OUTLINE_COLOR), (value) -> MineimatorTracks.createColor(value, 0))
        );

        return new MineimatorProp(form, new Vector3d(0D, 0D, MineimatorProjectReader.flag(text, "3d", false) ? 0.5D : 0D), tracks);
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
