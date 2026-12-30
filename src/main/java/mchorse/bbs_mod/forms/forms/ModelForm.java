package mchorse.bbs_mod.forms.forms;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.cubic.animation.ActionsConfig;
import mchorse.bbs_mod.cubic.constraints.BoneConstraints;
import mchorse.bbs_mod.cubic.ik.IKControls;
import mchorse.bbs_mod.cubic.ik.IKReaches;
import mchorse.bbs_mod.cubic.physics.PhysicsControls;
import mchorse.bbs_mod.cubic.physics.WindControl;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.forms.utils.ValueBones;
import mchorse.bbs_mod.forms.forms.utils.ValueMaterials;
import mchorse.bbs_mod.forms.shape.ShapeSpec;
import mchorse.bbs_mod.forms.values.ValueActionsConfig;
import mchorse.bbs_mod.forms.values.ValueIKReaches;
import mchorse.bbs_mod.forms.values.ValueShapeKeys;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueBoneConstraints;
import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.settings.values.core.ValueIKControls;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.core.ValuePhysicsControls;
import mchorse.bbs_mod.settings.values.core.ValuePose;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.core.ValueWindControl;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.pose.Pose;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ModelForm extends Form implements IPosedForm
{
    public final ValueLink texture = new ValueLink("texture", null);
    public final ValueMaterials materials = new ValueMaterials("materials");
    public final ValueFloat pbrNormalIntensity = new ValueFloat("pbr_normal_intensity", 1F, 0F, 4F);
    public final ValueFloat pbrSpecularIntensity = new ValueFloat("pbr_specular_intensity", 1F, 0F, 4F);
    public final ValueString model;
    public final ValuePose pose = new ValuePose("pose", new Pose());
    public final ValuePose poseOverlay = new ValuePose("pose_overlay", new Pose());
    public final ValueActionsConfig actions = new ValueActionsConfig("actions", new ActionsConfig());
    public final ValueColor color = new ValueColor("color", Color.white());
    public final ValueShapeKeys shapeKeys = new ValueShapeKeys("shape_keys", new ShapeKeys());
    public final ValueBoolean boneTracks = new ValueBoolean("bone_tracks", true);
    /** Whether the opacity of the form also applies to the armor it wears; off keeps the armor opaque (invisibility-like effects). */
    public final ValueBoolean armorOpacity = new ValueBoolean("armor_opacity", false);
    public final ValueBones bones = new ValueBones("bones");
    public final ValueIKControls ik = new ValueIKControls("ik", new IKControls());
    public final ValueIKReaches ikReach = new ValueIKReaches(IKReaches.TRACK);
    public final ValuePhysicsControls physics = new ValuePhysicsControls("physics", new PhysicsControls());
    public final ValueBoneConstraints constraints = new ValueBoneConstraints("constraints", new BoneConstraints());
    public final ValueWindControl wind = new ValueWindControl("wind", new WindControl());
    /** How far from the edges of its cubes they are rounded, in pixels; 0 leaves them sharp. */
    public final ValueFloat roundSize = new ValueFloat("round_size", 0F, 0F, ShapeSpec.MAX_ROUND);
    /** Faces from each side of a rounded edge to its middle. */
    public final ValueInt roundSegments = new ValueInt("round_segments", 2, 1, ShapeSpec.MAX_SEGMENTS);

    public final List<ValuePose> additionalOverlays = new ArrayList<>();

    public final transient Map<String, Vector3f> ikTargetOverrides = new HashMap<>();
    public final transient Map<String, Vector3f> poleTargetOverrides = new HashMap<>();
    public final transient Map<String, Float> ikTargetWeights = new HashMap<>();
    public final transient Map<String, Float> poleTargetWeights = new HashMap<>();
    public final transient Map<String, Vector3f> physicsTargetOverrides = new HashMap<>();
    public final transient Map<String, Float> physicsTargetWeights = new HashMap<>();

    public ModelForm()
    {
        this(new ValueString("model", ""));
    }

    protected ModelForm(ValueString model)
    {
        super();

        this.model = model;

        this.add(this.texture);
        this.add(this.materials);
        this.add(this.pbrNormalIntensity);
        this.add(this.pbrSpecularIntensity);
        this.add(this.model);
        this.add(this.pose);
        this.add(this.poseOverlay);

        for (int i = 0; i < BBSSettings.recordingPoseOverlays.get(); i++)
        {
            ValuePose valuePose = new ValuePose("pose_overlay" + i, new Pose());

            this.additionalOverlays.add(valuePose);
            this.add(valuePose);
        }

        this.add(this.actions);
        this.add(this.color);
        this.add(this.shapeKeys);
        this.boneTracks.invisible();
        this.add(this.boneTracks);
        this.armorOpacity.invisible();
        this.add(this.armorOpacity);
        this.add(this.bones);
        this.add(this.ik);
        this.add(this.ikReach);
        this.add(this.physics);
        this.add(this.wind);
        this.add(this.constraints);
        this.roundSize.invisible();
        this.add(this.roundSize);
        this.roundSegments.invisible();
        this.add(this.roundSegments);
    }

    @Override
    public void fromData(BaseType data)
    {
        super.fromData(data);
        if (data instanceof MapType map && !map.has("materials") && map.has("bbsfbx_material_textures"))
        {
            for (String line : map.getString("bbsfbx_material_textures").split("\n"))
            {
                int separator = line.indexOf('=');
                if (separator > 0)
                {
                    Link link = Link.create(line.substring(separator + 1).trim());
                    if (link != null) this.materials.ensure(line.substring(0, separator).trim()).texture.setDirect(link);
                }
            }
        }
    }

    @Override
    public ValuePose getPose()
    {
        return this.pose;
    }

    @Override
    public ValuePose getPoseOverlay()
    {
        return this.poseOverlay;
    }

    @Override
    public boolean hasBoneTracks()
    {
        return this.boneTracks.get();
    }

    /** Whether its model is in a folder of the assets, that can be opened, locked or shared. */
    public boolean hasModelFiles()
    {
        return true;
    }

    @Override
    public String getDefaultDisplayName()
    {
        return this.model.get();
    }
}
