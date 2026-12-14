package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.renderers.mob.MobSkeleton;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * The vanilla mob playback of a replay: while the mob is recorded, the angles its model really
 * has this tick (walk cycle, bow draw, arms raised, hurt, a creeper that swells) are read from
 * the model of the game and written as keyframes of the pose of the form. A bone that moved is
 * given {@code fix} 1, so the form takes that angle instead of guessing the animation from the
 * replay; the bones that did not move keep following the game.
 *
 * <p>The item the mob uses (the pulled bow, the food) is not recorded: the arms already show it.</p>
 */
final class MobPoseCapture
{
    private static final String POSE = "pose";
    /** The partial tick to read the model at: the end of the tick, the state the entity has now. */
    private static final float DELTA = 1F;
    private static final Map<EntityModel<?>, MobSkeleton> SKELETONS = new WeakHashMap<>();

    private MobPoseCapture()
    {}

    /** Whether the replay asks for the vanilla playback and has a mob form to pose. */
    static boolean isActive(Replay replay)
    {
        return replay != null && replay.vanillaMobPlayback.get() && replay.form.get() instanceof MobForm;
    }

    /** Writes the pose of the entity at the tick, unless it is the same as the last one written. */
    static void record(Replay replay, LivingEntity entity, int tick)
    {
        if (!isActive(replay))
        {
            return;
        }

        Pose pose = sample(entity);

        BaseValue.edit(replay.properties, (properties) ->
        {
            KeyframeChannel<Pose> channel = properties.getOrCreate(replay.form.get(), POSE);

            if (channel == null)
            {
                return;
            }

            Keyframe<Pose> last = channel.isEmpty() ? null : channel.get(channel.getKeyframes().size() - 1);

            /* A pose at rest is only written to end a pose that was held; with none held there is nothing to say */
            if (last == null ? pose.isEmpty() : VanillaBonePose.approximatelyEqual(last.getValue(), pose))
            {
                return;
            }

            /* The last pose is held up to the tick before this one, or the keys would blend from where it was last written */
            if (last != null && last.getTick() < tick - 1)
            {
                channel.insert(tick - 1, last.getValue().copy());
            }

            /* The first pose is held from the start of the film: a mob that is posed later starts at rest */
            if (last == null && tick > 0)
            {
                channel.insert(tick - 1, new Pose());
            }

            channel.insert(tick, pose);
        });
    }

    /** The bones of the model of the entity that are away from their rest, as the pose that puts them there. */
    @SuppressWarnings("unchecked")
    private static Pose sample(LivingEntity entity)
    {
        Pose pose = new Pose();

        if (!(MinecraftClient.getInstance().getEntityRenderDispatcher().getRenderer(entity) instanceof LivingEntityRenderer<?, ?> renderer))
        {
            return pose;
        }

        EntityModel<LivingEntity> model = (EntityModel<LivingEntity>) renderer.getModel();
        float limbAngle = entity.limbAnimator.getPos(DELTA) * (entity.isBaby() ? 3F : 1F);
        float limbDistance = Math.min(entity.limbAnimator.getSpeed(DELTA), 1F);
        float bodyYaw = MathHelper.lerpAngleDegrees(DELTA, entity.prevBodyYaw, entity.bodyYaw);
        float headYaw = MathHelper.lerpAngleDegrees(DELTA, entity.prevHeadYaw, entity.headYaw);
        float pitch = MathHelper.lerp(DELTA, entity.prevPitch, entity.getPitch());

        model.child = entity.isBaby();
        model.animateModel(entity, limbAngle, limbDistance, DELTA);
        model.setAngles(entity, limbAngle, limbDistance, entity.age + DELTA, MathHelper.wrapDegrees(headYaw - bodyYaw), pitch);

        boolean forced = entity.isUsingItem() || entity.hurtTime > 0 || entity.deathTime > 0;
        MobSkeleton skeleton = SKELETONS.computeIfAbsent(model, MobSkeleton::new);

        for (Map.Entry<String, ModelPart> entry : skeleton.getParts().entrySet())
        {
            ModelPart part = entry.getValue();
            ModelTransform rest = part.getDefaultTransform();
            PoseTransform transform = VanillaBonePose.fromAngles(
                rest.pitch, rest.yaw, rest.roll, rest.pivotX, rest.pivotY, rest.pivotZ,
                part.pitch, part.yaw, part.roll, part.pivotX, part.pivotY, part.pivotZ,
                part.xScale, part.yScale, part.zScale
            );

            if (VanillaBonePose.worthKeeping(transform, forced))
            {
                transform.fix = 1F;
                pose.transforms.put(entry.getKey(), transform);
            }
        }

        return pose;
    }
}
