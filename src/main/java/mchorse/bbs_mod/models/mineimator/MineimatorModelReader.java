package mchorse.bbs_mod.models.mineimator;

import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelRenderOrder;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.pose.Pose;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Compiles Mine-imator rest poses into editable native cubic groups. */
public final class MineimatorModelReader
{
    public record Result(Model model, String texture) {}

    private final MineimatorGeometry geometry;
    private final Map<String, JsonObject> states;
    private final Set<String> names = new HashSet<>();

    public static Result read(byte[] source, MolangParser parser, BufferedImage image)
    {
        return read(source, parser, image, Map.of());
    }

    public static Result read(byte[] source, MolangParser parser, BufferedImage image, Map<String, JsonObject> states)
    {
        JsonObject document = JsonParser.parseString(new String(source, StandardCharsets.UTF_8)).getAsJsonObject();
        Model model = new ImportedModel(parser);
        JsonArray size = MineimatorValues.array(document, "texture_size");
        model.textureWidth = size.size() >= 2 ? size.get(0).getAsInt() : image == null ? 64 : image.getWidth();
        model.textureHeight = size.size() >= 2 ? size.get(1).getAsInt() : image == null ? 64 : image.getHeight();
        if (model.textureWidth <= 0 || model.textureHeight <= 0) throw new IllegalArgumentException("Invalid Mine-imator texture dimensions");
        MineimatorModelReader reader = new MineimatorModelReader(model, image, states);
        Vector3f scale = MineimatorValues.vector(document, "scale", 1F);
        JsonObject rootState = states.getOrDefault("", new JsonObject());
        scale.mul(stateVector(rootState, "SCA", 1F));
        Frame root = new Frame(null, new Vector3f(), MineimatorValues.rotation(stateVector(rootState,"ROT",0F)), null, false);

        for (JsonElement part : MineimatorValues.array(document, "parts")) model.topGroups.add(reader.group(part.getAsJsonObject(), scale, root, Color.white(), true));
        model.initialize();

        return new Result(model, document.has("texture") ? document.get("texture").getAsString() : "");
    }

    private MineimatorModelReader(Model model, BufferedImage image, Map<String, JsonObject> states)
    {
        this.geometry = new MineimatorGeometry(model.textureWidth, model.textureHeight, image);
        this.states = states;
    }

    private ModelGroup group(JsonObject part, Vector3f parentScale, Frame parent, Color parentColor, boolean parentVisible)
    {
        String originalName = part.has("name") ? part.get("name").getAsString() : "part";
        JsonObject state = this.states.getOrDefault(originalName, new JsonObject());
        Vector3f position = MineimatorValues.vector(part, "position", 0F).add(stateVector(state,"POS",0F)).mul(parentScale);
        Vector3f scale = MineimatorValues.vector(part,"scale",1F).mul(parentScale).mul(stateVector(state,"SCA",1F));
        Vector3f rotation = MineimatorValues.vector(part,"rotation",0F).add(stateVector(state,"ROT",0F));
        Frame frame = new Frame(parent, position, MineimatorValues.rotation(rotation), new MineimatorBend(part,state,scale,parent.bend), MineimatorValues.flag(state,"LOCK_BEND",MineimatorValues.flag(part,"lock_bend",true)));
        Color color = color(part, parentColor);
        color.a *= MineimatorValues.number(state,"ALPHA",1F);
        boolean visible = parentVisible && MineimatorValues.flag(part,"visible",true) && MineimatorValues.flag(state,"VISIBLE",true);
        float depth = MineimatorValues.number(state,"DEPTH",MineimatorValues.number(part,"depth",0F));
        float drawOrder = MineimatorValues.number(state,"DRAW_ORDER",this.names.size());
        ModelGroup group = new ImportedGroup(this.unique(originalName), color, visible, depth, drawOrder);
        Vector3f pivot = frame.apply(new Vector3f(), false).mul(-1F,1F,-1F);
        group.initial.translate.set(pivot);
        group.initial.pivot.set(pivot);

        int shapeIndex = 0;
        for (JsonElement item : MineimatorValues.array(part,"shapes"))
        {
            JsonObject shape = item.getAsJsonObject();
            if (!MineimatorValues.flag(shape,"visible",true)) continue;
            ModelGroup target = group;
            if (shape.has("color_alpha") || shape.has("color_blend") || !MineimatorValues.flag(shape,"color_inherit",true))
            {
                target = new ImportedGroup(this.unique(originalName + "/shape_" + shapeIndex), color(shape,color), visible, depth, drawOrder);
                target.initial.translate.set(pivot);
                target.initial.pivot.set(pivot);
                group.children.add(target);
            }
            boolean bent = MineimatorValues.flag(shape,"bend",true);
            ModelCube cube = this.geometry.compile(shape,scale,point -> frame.apply(point,bent), frame.bent());
            target.cubes.add(cube);
            shapeIndex++;
        }

        for (JsonElement child : MineimatorValues.array(part,"parts")) group.children.add(this.group(child.getAsJsonObject(),scale,frame,color,visible));

        return group;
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

    private record Frame(Frame parent, Vector3f position, Matrix4f rotation, MineimatorBend bend, boolean locked)
    {
        Vector3f apply(Vector3f point, boolean deform)
        {
            if (deform && this.bend != null) this.bend.apply(point,false);
            this.rotation.transformPosition(point);
            point.add(this.position);
            if (this.parent != null)
            {
                if (this.locked && this.parent.bend != null) this.parent.bend.apply(point,true);
                return this.parent.apply(point,false);
            }

            return point;
        }

        boolean bent()
        {
            return this.bend != null && this.bend.active();
        }
    }

    /** Preserves imported material defaults when the shared pose system resets a group. */
    private static final class ImportedGroup extends ModelGroup
    {
        private final Color importedColor;
        private final float depth;
        private final float drawOrder;

        ImportedGroup(String name, Color color, boolean visible, float depth, float drawOrder)
        {
            super(name);
            this.importedColor = color;
            this.depth = depth;
            this.drawOrder = drawOrder;
            this.visible = visible;
            this.color.copy(color);
        }

        @Override
        public void reset()
        {
            super.reset();
            this.color.copy(this.importedColor);
        }
    }

    /** User pose tint multiplies the imported material rather than erasing it. */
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
            this.renderOrder = this.getOrderedGroups().stream().sorted(Comparator
                .comparingDouble((ModelGroup group) -> ((ImportedGroup) group).depth)
                .thenComparingDouble(group -> ((ImportedGroup) group).drawOrder)).toList();
        }

        @Override
        public List<ModelGroup> getRenderOrder()
        {
            return this.renderOrder;
        }

        @Override
        public void applyPose(Pose pose)
        {
            super.applyPose(pose);

            for (String name : pose.transforms.keySet())
            {
                if (this.getGroup(name) instanceof ImportedGroup group)
                {
                    Color tint = group.importedColor;
                    group.color.set(group.color.r*tint.r,group.color.g*tint.g,group.color.b*tint.b,group.color.a*tint.a);
                }
            }
        }
    }
}
