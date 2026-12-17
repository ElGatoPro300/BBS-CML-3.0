package mchorse.bbs_mod.forms.forms;

import mchorse.bbs_mod.film.capture.nbt.MobTrackValues;
import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.core.ValuePose;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.mc.ValueItemStack;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.pose.Pose;

public class MobForm extends Form implements IPosedForm
{
    public final ValueString mobID = new ValueString("mobId", "minecraft:chicken");
    public final ValueString mobNBT = new ValueString("mobNbt", "");

    public final ValueLink texture = new ValueLink("texture", null);
    public final ValueBoolean slim = new ValueBoolean("slim", false);
    /** Whose skin a captured player wears (empty: the stock skin of the arm model). */
    public final ValueString playerName = new ValueString("playerName", "");
    public final ValueString playerUuid = new ValueString("playerUuid", "");

    public final ValuePose pose = new ValuePose("pose", new Pose());
    public final ValuePose poseOverlay = new ValuePose("pose_overlay", new Pose());

    public final ValueColor color = new ValueColor("color", new Color(1F, 1F, 1F, 1F));
    public final ValueFloat pbrNormalIntensity = new ValueFloat("pbr_normal_intensity", 1F, 0F, 4F);
    public final ValueFloat pbrSpecularIntensity = new ValueFloat("pbr_specular_intensity", 1F, 0F, 4F);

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

    /* Always-active animatable visual states & quick equipment overrides */
    public final ValueBoolean mobOnFire = new ValueBoolean("mob_on_fire", false);
    public final ValueFloat mobFrozen = new ValueFloat("mob_frozen", 0F, 0F, 1F);
    public final ValueBoolean mobHurt = new ValueBoolean("mob_hurt", false);
    /** The aggressive stance of a mob that has a target (a zombie holds its arms up); the capture records it. */
    public final ValueBoolean mobAggressive = new ValueBoolean("mob_aggressive", false);
    /** How far the death animation of the mob has gone, in ticks (0 is alive, 20 is lying down); the capture records it. */
    public final ValueFloat mobDeathTime = new ValueFloat("mob_death_time", 0F, 0F, 20F);
    public final ValueBoolean mobSneaking = new ValueBoolean("mob_sneaking", false);
    public final ValueFloat mobSwimming = new ValueFloat("mob_swimming", 0F, 0F, 1F);
    public final ValueBoolean mobCharged = new ValueBoolean("mob_charged", false);
    public final ValueInt mobDyeColor = new ValueInt("mob_dye_color", -1, -1, 15);

    /** Not saved: what the NBT tracks and the data tracks of the replay give the mob at the tick that is shown. */
    public final MobTrackValues trackValues = new MobTrackValues();

    public final ValueItemStack mainHand = new ValueItemStack("main_hand");
    public final ValueItemStack offHand = new ValueItemStack("off_hand");
    public final ValueItemStack armorHead = new ValueItemStack("armor_head");
    public final ValueItemStack armorChest = new ValueItemStack("armor_chest");
    public final ValueItemStack armorLegs = new ValueItemStack("armor_legs");
    public final ValueItemStack armorFeet = new ValueItemStack("armor_feet");

    public MobForm()
    {
        this.slim.invisible();
        this.playerName.invisible();
        this.playerUuid.invisible();

        this.add(this.mobID);
        this.add(this.mobNBT);
        this.add(this.pose);
        this.add(this.poseOverlay);
        this.add(this.color);
        this.add(this.pbrNormalIntensity);
        this.add(this.pbrSpecularIntensity);
        this.add(this.texture);
        this.add(this.slim);
        this.add(this.playerName);
        this.add(this.playerUuid);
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

        this.add(this.mobOnFire);
        this.add(this.mobFrozen);
        this.add(this.mobHurt);
        this.add(this.mobAggressive);
        this.add(this.mobDeathTime);
        this.add(this.mobSneaking);
        this.add(this.mobSwimming);
        this.add(this.mobCharged);
        this.add(this.mobDyeColor);

        this.add(this.mainHand);
        this.add(this.offHand);
        this.add(this.armorHead);
        this.add(this.armorChest);
        this.add(this.armorLegs);
        this.add(this.armorFeet);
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
