package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.hud.HotbarClientItems;
import mchorse.bbs_mod.client.renderer.item.CastRod;
import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.film.FirstPersonHandBobbing;
import mchorse.bbs_mod.film.pov.compat.PovIrisHandPass;
import mchorse.bbs_mod.film.replays.pov.PovHandTracks;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.mixin.client.PovHeldItemAccessor;
import mchorse.bbs_mod.modifiers.rope.RopeHand;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.item.consume.UseAction;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

import org.joml.Matrix4f;

/** Runs both vanilla/Iris hand pathways from the same replay-time sample. */
public final class PovHandPlayback
{
    public static void render(PovPlaybackFrame frame, HeldItemRenderer renderer, ClientPlayerEntity player,
        MatrixStack matrices, VertexConsumerProvider.Immediate consumers, int light)
    {
        PovHandTracks tracks = frame.replay().pov.hand;

        if (!frame.hands() || !tracks.visible.interpolate(frame.tick(), true))
        {
            return;
        }

        PovHeldItemAccessor held = (PovHeldItemAccessor) renderer;
        ItemStack main = sampleItem(frame, Hand.MAIN_HAND);
        ItemStack off = sampleItem(frame, Hand.OFF_HAND);
        light = sampleLight(frame, light);
        matrices.push();

        try (PovItemUseScope scope = new PovItemUseScope(player);
            PovAnchorPlayback.Capture capture = PovAnchorPlayback.beginCapture(frame))
        {
            scope.apply(tracks, frame.tick(), main, off);

            FirstPersonHandBobbing.apply(FirstPersonHandBobbing.Sample.fromPov(frame), matrices);

            boolean animated = PovAnimatedHands.handles(frame, player, main, off);

            if (!animated)
            {
                float pitch = frame.replay().keyframes.pitch.interpolate(frame.tick()).floatValue();
                float yaw = frame.replay().keyframes.headYaw.interpolate(frame.tick()).floatValue();
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees((pitch - tracks.renderPitch.interpolate(frame.tick(), pitch)) * 0.1F));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(MathHelper.wrapDegrees(yaw - tracks.renderYaw.interpolate(frame.tick(), yaw)) * 0.1F));
            }

            Transform offset = tracks.cameraOffset.interpolate(frame.tick());

            if (offset != null)
            {
                MatrixStackUtils.applyTransform(matrices, offset);
            }

            if (animated)
            {
                PovAnimatedHands.render(frame, capture, player, matrices, light, main, off);
            }
            else
            {
                renderHand(frame, capture, held, player, matrices, consumers, light, Hand.MAIN_HAND, main);
                renderHand(frame, capture, held, player, matrices, consumers, light, Hand.OFF_HAND, off);
            }

            PovBodyPartPlayback.render(frame, matrices, light);
            PovAnchorPlayback.render(frame, capture, light);
            if (!BBSRendering.isIrisShadersEnabled())
            {
                consumers.draw();
            }
        }
        finally
        {
            matrices.pop();
        }
    }

    private static void renderHand(PovPlaybackFrame frame, PovAnchorPlayback.Capture capture, PovHeldItemAccessor held,
        ClientPlayerEntity player, MatrixStack matrices, VertexConsumerProvider.Immediate consumers, int light, Hand hand, ItemStack item)
    {
        PovHandTracks tracks = frame.replay().pov.hand;
        float tick = frame.tick();
        boolean main = hand == Hand.MAIN_HAND;
        boolean right = (player.getMainArm() == Arm.RIGHT) == main;
        UseAction action = player.getActiveItem().getUseAction();

        if (BBSRendering.isIrisShadersEnabled() && !PovIrisHandPass.accepts(item))
        {
            return;
        }

        if (player.isUsingItem() && hand != player.getActiveHand()
            && (action == UseAction.BOW || action == UseAction.CROSSBOW))
        {
            return;
        }
        float swing = swing(right ? tracks.rightSwingProgress : tracks.leftSwingProgress, tick);
        float equip = (main ? tracks.mainEquipProgress : tracks.offEquipProgress).interpolate(tick, 0F);
        Pose pose = tracks.itemPose.interpolate(tick);
        PoseTransform transform = pose == null ? null : pose.transforms.get(main ? "main" : "off");

        matrices.push();

        try
        {
            if (transform != null)
            {
                MatrixStackUtils.applyTransform(matrices, transform);
            }

            float clampedEquip = MathHelper.clamp(equip, 0F, 1F);
            float clampedSwing = MathHelper.clamp(swing, 0F, 1F);
            Matrix4f preHand = new Matrix4f(matrices.peek().getPositionMatrix());

            if (item.isEmpty())
            {
                held.bbs$drawPovEmptyArm(matrices, consumers, light, clampedEquip, clampedSwing, right ? Arm.RIGHT : Arm.LEFT);
            }
            else
            {
                Form form = frame.entity() == null ? null : frame.entity().getForm();

                CastRod.during(CastRod.of(form, item, main ? RopeHand.MAIN : RopeHand.OFF), () ->
                    held.bbs$drawPovHand(player, 0F, tracks.renderPitch.interpolate(tick, frame.entity() == null ? 0F : frame.entity().getPitch()),
                        hand, clampedSwing, item, clampedEquip, matrices, consumers, light));
            }

            capture.captureFallbackIfMissing(preHand, clampedEquip, clampedSwing, right);
        }
        finally
        {
            matrices.pop();
        }
    }

    /**
     * A swing ends by going back to 0 from one tick to the next: between those two it goes on forward to its end, as the
     * game draws it, and does not run backwards. Keys further apart are authored ones and are followed as they are.
     */
    private static float swing(KeyframeChannel<Float> channel, float tick)
    {
        KeyframeSegment<Float> segment = channel.find(tick);

        if (segment != null && segment.b.getTick() - segment.a.getTick() <= 1F && segment.b.getValue() < segment.a.getValue())
        {
            return PlayerAnimationState.interpolateSwing(segment.a.getValue(), segment.b.getValue(), segment.x);
        }

        return channel.interpolate(tick, 0F);
    }

    public static ItemStack sampleItem(PovPlaybackFrame frame, Hand hand)
    {
        boolean main = hand == Hand.MAIN_HAND;
        PovHandTracks tracks = frame.replay().pov.hand;
        String encoded = (main ? tracks.mainItem : tracks.offItem).interpolate(frame.tick());

        return encoded == null ? (main ? frame.replay().keyframes.mainHand : frame.replay().keyframes.offHand)
            .interpolate(frame.tick(), ItemStack.EMPTY) : HotbarClientItems.decode(encoded);
    }

    private static int sampleLight(PovPlaybackFrame frame, int fallback)
    {
        if (frame.entity() == null || frame.entity().getWorld() == null)
        {
            return fallback;
        }

        float transition = frame.tick() - (float) Math.floor(frame.tick());
        BlockPos position = BlockPos.ofFloored(
            MathHelper.lerp(transition, frame.entity().getPrevX(), frame.entity().getX()),
            MathHelper.lerp(transition, frame.entity().getPrevY(), frame.entity().getY()) + frame.entity().getEyeHeight(),
            MathHelper.lerp(transition, frame.entity().getPrevZ(), frame.entity().getZ()));

        return WorldRenderer.getLightmapCoordinates(frame.entity().getWorld(), position);
    }

    private PovHandPlayback()
    {}
}
