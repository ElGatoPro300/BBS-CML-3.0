package mchorse.bbs_mod.models.editor;

import mchorse.bbs_mod.cubic.animation.ActionsConfig;
import mchorse.bbs_mod.cubic.bend.BoneBends;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.values.ValueActionsConfig;
import mchorse.bbs_mod.models.ModelConfigInheritance;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.core.ValueList;
import mchorse.bbs_mod.settings.values.core.ValueMap;
import mchorse.bbs_mod.settings.values.core.ValuePose;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.misc.ValueVector3f;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.ui.ValueStringKeys;
import mchorse.bbs_mod.utils.pose.Pose;

import org.joml.Vector3f;

import java.util.Objects;

/** Editable metadata only. Unknown config fields survive round trips unchanged. */
public class ModelSettings extends ValueGroup
{
    public final ValueActionsConfig actions = new ValueActionsConfig("actions", new ActionsConfig());
    public final ValueString controller = new ValueString("controller", "");
    public final ValueBoolean procedural = new ValueBoolean("procedural", false);
    public final ValueBoolean proceduralLegNudge = new ValueBoolean("procedural_leg_nudge", false);
    public final ValueBoolean culling = new ValueBoolean("culling", true);
    public final ValueBoolean onCpu = new ValueBoolean("on_cpu", false);
    public final ValueLink texture = new ValueLink("texture", null);
    public final ValueString poseGroup = new ValueString("pose_group", "");
    public final ValueString anchor = new ValueString("anchor", "");
    public final ValueFloat uiScale = new ValueFloat("ui_scale", 1F);
    public final ValueVector3f scale = new ValueVector3f("scale", new Vector3f(1F));
    public final ValueGroup armor = new ValueGroup("armor_slots");
    public final ValueList<ModelAttachment> main = attachments("items_main");
    public final ValueList<ModelAttachment> off = attachments("items_off");
    public final ModelAttachment fpMain = new ModelAttachment("fp_main");
    public final ModelAttachment fpOff = new ModelAttachment("fp_offhand");
    public final ValuePose sneakingPose = new ValuePose("sneaking_pose", new Pose());
    public final ValueStringKeys disabledBones = new ValueStringKeys("disabledBones");
    /** The joints inside the bones and the bones that do not go with the bent half of their parent (see {@link BoneBends}). */
    public final ValueMap bends = new ValueMap(BoneBends.KEY);
    public final ValueMap bendFollow = new ValueMap(BoneBends.FOLLOW_KEY);
    public final ValueMap bendGeometry = new ValueMap(BoneBends.GEOMETRY_KEY);
    /** The limbs that get the bones an IK chain needs: an end, a controller and a pole. */
    public final ValueStringKeys ikBones = new ValueStringKeys("ik_bones");
    /** The eyes that get a control to look at, and one for the rest of the face. */
    public final ValueStringKeys ikLooks = new ValueStringKeys("ik_looks");
    /** How many points the curve of a chain gets, by the bone that ends the chain. */
    public final ValueMap ikCurves = new ValueMap("ik_curves");
    /** Whether the config keeps the keys it does not write from the config below it (see {@link ModelConfigInheritance}). */
    public final ValueBoolean inheritBase = new ValueBoolean(ModelConfigInheritance.KEY, false);
    public final ValueGroup lookAt = new ValueGroup("look_at");
    public final ValueString head = new ValueString("head", "head");
    public final ValueBoolean pitch = new ValueBoolean("pitch", true);
    public final ValueFloat headLimit = new ValueFloat("head_limit", 45F);
    private MapType source = new MapType();
    /** What the config inherits from the ones below it ({@code inherit_base}), and the config as the form shows it: the base with the keys of the source over it. */
    private MapType base = new MapType();
    private MapType effective = new MapType();
    /** Whether the config that was read is the one of the mod and there is no file of the folder yet: the file is then made from the edits alone when it inherits, and from the whole config when it does not. */
    private boolean ownIsBase;
    private MapType baseline;
    private final MapType defaults;

    private static ValueList<ModelAttachment> attachments(String id)
    {
        return new ValueList<>(id)
        {
            @Override
            protected ModelAttachment create(String key)
            {
                return new ModelAttachment(key);
            }
        };
    }

    public ModelSettings(String id)
    {
        super(id);
        this.poseGroup.set(id);
        this.add(this.actions);
        this.add(this.controller);
        this.add(this.procedural);
        this.add(this.proceduralLegNudge);
        this.add(this.culling);
        this.add(this.onCpu);
        this.add(this.texture);
        this.add(this.poseGroup);
        this.add(this.anchor);
        this.add(this.uiScale);
        this.add(this.scale);
        this.add(this.armor);
        this.add(this.main);
        this.add(this.off);
        this.add(this.fpMain);
        this.add(this.fpOff);
        this.add(this.sneakingPose);
        this.add(this.disabledBones);
        this.add(this.bends);
        this.add(this.bendFollow);
        this.add(this.bendGeometry);
        this.add(this.ikBones);
        this.add(this.ikLooks);
        this.add(this.ikCurves);
        this.add(this.inheritBase);
        this.lookAt.add(this.head);
        this.lookAt.add(this.pitch);
        this.lookAt.add(this.headLimit);
        this.add(this.lookAt);
        this.defaults = super.toData().asMap();
        this.baseline = this.defaults.copy().asMap();
    }

    @Override
    public void fromData(BaseType data)
    {
        if (data == null || !data.isMap())
        {
            throw new IllegalArgumentException("Model settings must be an object");
        }
        this.armor.removeAll();
        super.fromData(this.defaults.copy());
        this.source = data.asMap().copy().asMap();
        this.effective = ModelConfigInheritance.inherits(this.source) ? ModelConfigInheritance.merge(this.base, this.source) : this.source;
        MapType slots = this.effective.getMap("armor_slots");
        for (String key : slots.keys())
        {
            this.armor.add(new ModelAttachment(key));
        }
        super.fromData(this.effective);
        this.baseline = super.toData().asMap();
    }

    public void setOwnIsBase(boolean ownIsBase)
    {
        this.ownIsBase = ownIsBase;
    }

    /** Sets what the config that is read next inherits (the config below it, merged); it takes effect with the next {@link #fromData}. */
    public void setBase(MapType base)
    {
        this.base = base == null ? new MapType() : base;
    }

    /**
     * The config the edits are written over: the source, with the maps the source does not write but inherits put in where they are edited (a map the config writes replaces the one of its base whole,
     * so an edit of one of its keys has to carry the rest of them). What is not edited stays out of the file.
     */
    private MapType originOf(MapType edited)
    {
        boolean makesInherit = this.ownIsBase && ModelConfigInheritance.inherits(edited);
        MapType origin = makesInherit ? new MapType() : this.source.copy().asMap();

        if (!makesInherit && !ModelConfigInheritance.inherits(this.source))
        {
            return origin;
        }

        for (String key : edited.keys())
        {
            BaseType inherited = this.effective.get(key);

            if (!origin.has(key) && inherited != null && inherited.isMap() && !Objects.equals(this.baseline.get(key), edited.get(key)))
            {
                origin.put(key, inherited.copy());
            }
        }

        return origin;
    }

    @Override
    public BaseType toData()
    {
        MapType edited = super.toData().asMap();
        MapType result = ModelConfigEdits.apply(this.originOf(edited), this.baseline, edited);
        for (ModelAttachment hand : new ModelAttachment[]{this.fpMain, this.fpOff})
        {
            String key = hand.getId();
            if (hand.group.get().isEmpty() && !Objects.equals(this.baseline.get(key), edited.get(key)))
            {
                result.remove(key);
            }
        }
        return result;
    }
}
