package mchorse.bbs_mod.forms.forms;

import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.core.ValuePose;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.pose.Pose;

public class MobForm extends Form implements IPosedForm
{
    public final ValueString mobID = new ValueString("mobId", "minecraft:chicken");
    public final ValueString mobNBT = new ValueString("mobNbt", "");

    public final ValueLink texture = new ValueLink("texture", null);
    public final ValueBoolean slim = new ValueBoolean("slim", false);

    public final ValuePose pose = new ValuePose("pose", new Pose());
    public final ValuePose poseOverlay = new ValuePose("pose_overlay", new Pose());

    public final ValueColor color = new ValueColor("color", new Color(1F, 1F, 1F, 1F));

    public final ValueBoolean mobAnimationEnabled = new ValueBoolean("mob_animation_enabled", false);
    public final ValueFloat mobWalkPosition = new ValueFloat("mob_walk_position", 0F);
    public final ValueFloat mobWalkStrength = new ValueFloat("mob_walk_strength", 0F, 0F, 1F);
    public final ValueFloat mobAttackProgress = new ValueFloat("mob_attack_progress", 0F, 0F, 1F);
    public final ValueBoolean mobBaby = new ValueBoolean("mob_baby", false);
    public final ValueBoolean mobSitting = new ValueBoolean("mob_sitting", false);
    public final ValueBoolean mobSheared = new ValueBoolean("mob_sheared", false);
    public final ValueFloat mobEatingProgress = new ValueFloat("mob_eating_progress", 0F, 0F, 1F);
    public final ValueFloat mobSwelling = new ValueFloat("mob_swelling", 0F, 0F, 1F);
    /** Whether a mob that lives in water is drawn in it (a fish out of the water lies on its side); off by default, as a mob is drawn on land. Read whatever the manual animation. */
    public final ValueBoolean mobInWater = new ValueBoolean("mob_in_water", false);

    public MobForm()
    {
        this.slim.invisible();

        this.add(this.mobID);
        this.add(this.mobNBT);
        this.add(this.pose);
        this.add(this.poseOverlay);
        this.add(this.color);
        this.add(this.texture);
        this.add(this.slim);
        this.add(this.mobAnimationEnabled);
        this.add(this.mobWalkPosition);
        this.add(this.mobWalkStrength);
        this.add(this.mobAttackProgress);
        this.add(this.mobBaby);
        this.add(this.mobSitting);
        this.add(this.mobSheared);
        this.add(this.mobEatingProgress);
        this.add(this.mobSwelling);
        this.add(this.mobInWater);
    }

    @Override
    protected String getDefaultDisplayName()
    {
        return this.mobID.get().isEmpty() ? super.getDefaultDisplayName() : this.mobID.get();
    }

    public boolean isPlayer()
    {
        return this.mobID.get().equals("minecraft:player");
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
        return true;
    }
}
