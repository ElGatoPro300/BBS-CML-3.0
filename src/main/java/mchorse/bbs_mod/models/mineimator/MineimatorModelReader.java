package mchorse.bbs_mod.models.mineimator;

import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelRenderOrder;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** Compiles Mine-imator rest poses into editable native cubic groups. */
public final class MineimatorModelReader
{
    private static final float EPSILON = 1.0E-5F;

    public record Result(Model model, String texture, Map<String, String> textures, Map<String, String> textureOwners) {}

    private final Map<MineimatorTexture, MineimatorGeometry> geometries = new HashMap<>();
    private final Map<String, String> textures = new HashMap<>();
    private final Map<String, String> textureOwners = new HashMap<>();
    private final Function<String, BufferedImage> images;
    private final Map<String, JsonObject> states;
    private final Set<String> names = new HashSet<>();
    private final boolean wholeUV;
    /** The style of the joints is of a project and not of a model: the import of a project writes it in its copy. */
    private final boolean realistic;

    public static Result read(byte[] source, MolangParser parser, BufferedImage image)
    {
        return read(source, parser, image, Map.of());
    }

    public static Result read(byte[] source, MolangParser parser, BufferedImage image, Map<String, JsonObject> states)
    {
        return read(source, parser, image, states, name -> null);
    }

    public static Result read(byte[] source, MolangParser parser, BufferedImage image, Map<String, JsonObject> states, Function<String, BufferedImage> images)
    {
        JsonObject document = JsonParser.parseString(new String(source, StandardCharsets.UTF_8)).getAsJsonObject();
        Model model = new ImportedModel(parser);
        JsonArray size = MineimatorValues.array(document, "texture_size");
        model.textureWidth = size.size() >= 2 ? size.get(0).getAsInt() : image == null ? 64 : image.getWidth();
        model.textureHeight = size.size() >= 2 ? size.get(1).getAsInt() : image == null ? 64 : image.getHeight();
        if (model.textureWidth <= 0 || model.textureHeight <= 0) throw new IllegalArgumentException("Invalid Mine-imator texture dimensions");
        MineimatorModelReader reader = new MineimatorModelReader(states, images, MineimatorValues.flag(document, "floor_box_uvs", false), document.has("bend_style") && document.get("bend_style").getAsString().equals("realistic"));
        String rootName = document.has("texture") ? document.get("texture").getAsString().replace('\\', '/') : "";
        MineimatorTexture material = new MineimatorTexture(rootName, model.textureWidth, model.textureHeight, image);
        Vector3f scale = MineimatorValues.vector(document, "scale", 1F);
        JsonObject rootState = states.getOrDefault("", new JsonObject());
        scale.mul(stateVector(rootState, "SCA", 1F));
        Frame root = new Frame(null, new Vector3f(), MineimatorValues.rotation(stateVector(rootState,"ROT",0F)), stateVector(rootState,"SCA",1F));

        for (JsonElement part : MineimatorValues.array(document, "parts")) model.topGroups.add(reader.group(part.getAsJsonObject(), scale, root, Color.white(), true, material));
        model.initialize();

        return new Result(model, rootName, Map.copyOf(reader.textures), Map.copyOf(reader.textureOwners));
    }

    private MineimatorModelReader(Map<String, JsonObject> states, Function<String, BufferedImage> images, boolean wholeUV, boolean realistic)
    {
        this.states = states;
        this.images = images;
        this.wholeUV = wholeUV;
        this.realistic = realistic;
    }

    private ModelGroup group(JsonObject part, Vector3f parentScale, Frame parent, Color parentColor, boolean parentVisible, MineimatorTexture inherited)
    {
        MineimatorTexture material = MineimatorTexture.resolve(part, inherited, this.images);
        String originalName = part.has("name") ? part.get("name").getAsString() : "part";
        JsonObject state = this.states.getOrDefault(originalName, new JsonObject());
        Vector3f stateScale = stateVector(state,"SCA",1F);
        Vector3f scale = MineimatorValues.vector(part,"scale",1F).mul(parentScale).mul(stateScale);
        Matrix4f rest = MineimatorValues.rotation(MineimatorValues.vector(part,"rotation",0F));
        /* A part is scaled along the axes the file leaves it in, before the state turns it */
        Quaternionf scaleAxes = parent.getRotation().mul(rest).getNormalizedRotation(new Quaternionf());
        /* The state moves and turns the part from where the file left it, turned: its place takes the scale of the states above, not the one of the file */
        Vector3f position = rest.transformPosition(stateVector(state,"POS",0F).mul(parent.stateScale())).add(MineimatorValues.vector(part,"position",0F).mul(parentScale));
        Frame frame = new Frame(parent, position, rest.mul(MineimatorValues.rotation(stateVector(state,"ROT",0F))), stateScale.mul(parent.stateScale()));
        Color color = color(part, parentColor);
        color.a *= MineimatorValues.number(state,"ALPHA",1F);
        boolean visible = parentVisible && MineimatorValues.flag(part,"visible",true) && MineimatorValues.flag(state,"VISIBLE",true);
        float depth = MineimatorValues.number(state,"DEPTH",MineimatorValues.number(part,"depth",0F));
        float drawOrder = MineimatorValues.number(state,"DRAW_ORDER",this.names.size());
        ModelGroup group = new ImportedGroup(this.unique(originalName), color, visible, depth, drawOrder);
        Vector3f pivot = frame.apply(new Vector3f()).mul(-1F,1F,-1F);
        this.textures.put(group.id, material.name());
        group.doubleSided = MineimatorValues.flag(part, "backfaces", false);
        group.initial.translate.set(pivot);
        group.initial.pivot.set(pivot);

        /* The geometry is made straight: the bend turns it, with its rest angle, when it is drawn */
        group.importedJoint = MineimatorBend.read(part, state, scale, frame.getRotation(), this.realistic);
        group.scaleAxes = isStraight(scaleAxes) ? null : scaleAxes;
        group.inheritsScale = MineimatorValues.flag(state,"INHERIT_SCALE",true);
        group.importedFollow = MineimatorValues.flag(state,"LOCK_BEND",MineimatorValues.flag(part,"lock_bend",true));
        group.joint = group.importedJoint;
        group.followsBend = group.importedFollow;

        int shapeIndex = 0;
        for (JsonElement item : MineimatorValues.array(part,"shapes"))
        {
            JsonObject shape = item.getAsJsonObject();
            if (!MineimatorValues.flag(shape,"visible",true)) continue;
            MineimatorTexture shapeMaterial = MineimatorTexture.resolve(shape, material, this.images);
            ModelGroup target = group;
            if (!shapeMaterial.equals(material) || shape.has("color_alpha") || shape.has("color_blend") || !MineimatorValues.flag(shape,"color_inherit",true))
            {
                target = new ImportedGroup(this.unique(originalName + "/shape_" + shapeIndex), color(shape,color), visible, depth, drawOrder);
                target.initial.translate.set(pivot);
                target.initial.pivot.set(pivot);
                target.limbPart = true;
                target.scaleAxes = group.scaleAxes;
                target.doubleSided = group.doubleSided;
                group.children.add(target);
                this.textures.put(target.id, shapeMaterial.name());
                this.textureOwners.put(target.id, group.id);
            }
            MineimatorGeometry geometry = this.geometries.computeIfAbsent(shapeMaterial, value -> new MineimatorGeometry(value.width(), value.height(), value.image(), this.wholeUV));
            ModelCube cube = geometry.compile(shape,scale,frame::apply);
            cube.rigid = !MineimatorValues.flag(shape,"bend",true);
            target.cubes.add(cube);
            shapeIndex++;
        }

        for (JsonElement child : MineimatorValues.array(part,"parts")) group.children.add(this.group(child.getAsJsonObject(),scale,frame,color,visible,material));

        return group;
    }

    /** Whether a scale is the same along the turned axes: the half turn of the model only changes their side. */
    private static boolean isStraight(Quaternionf axes)
    {
        Matrix3f matrix = new Matrix3f().rotation(axes);

        return Math.abs(matrix.m00) > 1F - EPSILON && Math.abs(matrix.m11) > 1F - EPSILON;
    }

    private String unique(String name)
    {
        while (!this.names.add(name)) name += "_";

        return name;
    }

    private static Vector3f stateVector(JsonObject state, String prefix, float fallback)
    {
        return new Vector3f(MineimatorValues.number(state,prefix+"_X",fallback),MineimatorValues.number(state,prefix+"_Y",fallback),MineimatorValues.number(state,prefix+"_Z",fallback));
    }

    private static Color color(JsonObject object, Color inherited)
    {
        Color color = Color.white();
        if (object.has("color_blend"))
        {
            JsonElement value = object.get("color_blend");
            String hex = value.getAsString();
            int rgb = hex.startsWith("#") ? Integer.parseUnsignedInt(hex.substring(1),16) : value.getAsInt();
            color.set(rgb,false);
        }
        color.a = MineimatorValues.number(object,"color_alpha",1F);
        if (MineimatorValues.flag(object,"color_inherit",true)) color.set(color.r*inherited.r,color.g*inherited.g,color.b*inherited.b,color.a*inherited.a);

        return color;
    }

    /** Where a part is in the file, whose axes are the native ones turned half a turn around Y. */
    private record Frame(Frame parent, Vector3f position, Matrix4f rotation, Vector3f stateScale)
    {
        Vector3f apply(Vector3f point)
        {
            this.rotation.transformPosition(point).add(this.position);

            return this.parent == null ? point : this.parent.apply(point);
        }

        /** From the axes of the part to the native ones. */
        Matrix4f getRotation()
        {
            return (this.parent == null ? new Matrix4f().rotationY((float) Math.PI) : this.parent.getRotation()).mul(this.rotation);
        }
    }

    /** Preserves imported material defaults when the shared pose system resets a group. */
    private static final class ImportedGroup extends ModelGroup
    {
        private final Color importedColor;
        private final boolean importedVisible;
        private final float depth;
        private final float drawOrder;

        ImportedGroup(String name, Color color, boolean visible, float depth, float drawOrder)
        {
            super(name);
            this.importedColor = color;
            this.importedVisible = visible;
            this.depth = depth;
            this.drawOrder = drawOrder;
            this.visible = visible;
            this.color.copy(color);
        }

        @Override
        public void reset()
        {
            super.reset();
            this.visible = this.importedVisible;
            this.color.copy(this.importedColor);
        }

        /** The tint of a pose multiplies the one of the file instead of taking its place. */
        @Override
        public void applyLook(PoseTransform transform, Pose pose)
        {
            super.applyLook(transform, pose);
            this.color.set(this.color.r * this.importedColor.r, this.color.g * this.importedColor.g, this.color.b * this.importedColor.b, this.color.a * this.importedColor.a);
        }
    }

    private static final class ImportedModel extends Model implements ModelRenderOrder
    {
        private List<ModelGroup> renderOrder = List.of();

        ImportedModel(MolangParser parser)
        {
            super(parser);
        }

        @Override
        public void initialize()
        {
            super.initialize();
            /* The bones added after reading (the ones for the IK) draw nothing */
            this.renderOrder = this.getOrderedGroups().stream().filter((group) -> group instanceof ImportedGroup).sorted(Comparator
                .comparingDouble((ModelGroup group) -> ((ImportedGroup) group).depth)
                .thenComparingDouble(group -> ((ImportedGroup) group).drawOrder)).toList();
        }

        @Override
        public List<ModelGroup> getRenderOrder()
        {
            return this.renderOrder;
        }
    }
}
