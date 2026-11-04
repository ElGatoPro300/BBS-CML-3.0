package mchorse.bbs_mod.models.editor;

import mchorse.bbs_mod.cubic.animation.ActionsConfig;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.values.ValueActionsConfig;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.core.ValueList;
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
    public final ValueGroup lookAt = new ValueGroup("look_at");
    public final ValueString head = new ValueString("head", "head");
    public final ValueBoolean pitch = new ValueBoolean("pitch", true);
    public final ValueFloat headLimit = new ValueFloat("head_limit", 45F);
    private MapType source = new MapType();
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
        MapType slots = this.source.getMap("armor_slots");
        for (String key : slots.keys())
        {
            this.armor.add(new ModelAttachment(key));
        }
        super.fromData(data);
        this.baseline = super.toData().asMap();
    }

    @Override
    public BaseType toData()
    {
        MapType edited = super.toData().asMap();
        MapType result = ModelConfigEdits.apply(this.source, this.baseline, edited);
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
