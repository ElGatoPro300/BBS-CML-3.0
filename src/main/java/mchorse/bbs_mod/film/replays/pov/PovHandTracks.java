package mchorse.bbs_mod.film.replays.pov;

import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueForm;
import mchorse.bbs_mod.settings.values.ui.ValueStringKeys;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

/** Authored and captured hand channels, without recorder or player state. */
public final class PovHandTracks extends PovTrackGroup
{
    public final ValueForm baseForm = new ValueForm("base_form");
    public final FormProperties poseTracks = new FormProperties("pose_tracks");
    public final FormProperties bodyPartTracks = new FormProperties("bodypart_tracks");
    public final ValueStringKeys disabledTracks = new ValueStringKeys("disabled_tracks");

    public final KeyframeChannel<Boolean> visible = this.channel("visible", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<String> model = this.channel("model", KeyframeFactories.STRING);
    public final KeyframeChannel<Link> texture = this.channel("texture", KeyframeFactories.LINK);
    public final KeyframeChannel<Color> color = this.channel("color", KeyframeFactories.COLOR);
    public final KeyframeChannel<Color> colorOverlay = this.channel("color_overlay", KeyframeFactories.COLOR);
    public final KeyframeChannel<Transform> cameraOffset = this.channel("camera_offset", KeyframeFactories.TRANSFORM);
    public final KeyframeChannel<Pose> pose = this.channel("pose", KeyframeFactories.POSE);
    public final KeyframeChannel<Pose> itemPose = this.channel("item_pose", KeyframeFactories.POSE);
    public final KeyframeChannel<Boolean> rightHandVisible = this.channel("right_hand_visible", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> leftHandVisible = this.channel("left_hand_visible", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<PoseTransform> rightPose = this.channel("right_pose", KeyframeFactories.POSE_TRANSFORM);
    public final KeyframeChannel<PoseTransform> leftPose = this.channel("left_pose", KeyframeFactories.POSE_TRANSFORM);
    public final KeyframeChannel<Float> rightSwingProgress = this.channel("right_swing_progress", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> leftSwingProgress = this.channel("left_swing_progress", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> mainEquipProgress = this.channel("main_equip", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> offEquipProgress = this.channel("off_equip", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Integer> activeHand = this.channel("active_hand", KeyframeFactories.INTEGER);
    /** Opaque item snapshot; the adapter owns ItemStack encoding and decoding. */
    public final KeyframeChannel<String> activeItem = this.channel("active_item", KeyframeFactories.ITEM_SNAPSHOT);
    public final KeyframeChannel<String> mainItem = this.channel("main_item", KeyframeFactories.ITEM_SNAPSHOT);
    public final KeyframeChannel<String> offItem = this.channel("off_item", KeyframeFactories.ITEM_SNAPSHOT);
    public final KeyframeChannel<Boolean> showUseParticles = this.channel("show_use_particles", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Integer> useTime = this.channel("use_time", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Float> bobPhase = this.channel("bob_phase", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> bobStrength = this.channel("bob_strength", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> renderYaw = this.channel("render_yaw", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> renderPitch = this.channel("render_pitch", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Boolean> leftMainArm = this.channel("left_main_arm", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> worldInteraction = this.channel("world_interaction", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> replayInteraction = this.channel("replay_interaction", KeyframeFactories.BOOLEAN);

    public PovHandTracks(String id)
    {
        super(id);

        this.add(this.baseForm);
        this.add(this.poseTracks);
        this.add(this.bodyPartTracks);
        this.add(this.disabledTracks);
    }

}
