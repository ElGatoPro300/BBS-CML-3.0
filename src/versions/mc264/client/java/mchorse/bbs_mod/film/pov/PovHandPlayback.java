package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.hud.HotbarClientItems;
import mchorse.bbs_mod.client.renderer.item.CastRod;
import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.film.FirstPersonHandBobbing;
import mchorse.bbs_mod.film.pov.compat.PovIrisHandPass;
import mchorse.bbs_mod.film.replays.pov.PovHandTracks;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.mixin.client.PovHandSubmitAccessor;
import mchorse.bbs_mod.mixin.client.PovHeldItemAccessor;
import mchorse.bbs_mod.modifiers.rope.RopeHand;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.player.FirstPersonHandsAndItems;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

/** Runs both vanilla/Iris hand pathways from the same replay-time sample. */
public final class PovHandPlayback
{
    public static void render(PovPlaybackFrame frame, PovHandSubmitAccessor renderer, LocalPlayer player,
        PlayerRenderState playerState, PoseStack matrices, SubmitNodeCollector consumers)
    {
        PovHandTracks tracks = frame.replay().pov.hand;

        AvatarRenderState avatar = playerState.avatarRenderState;

        if (avatar == null || player == null || !frame.hands() || !tracks.visible.interpolate(frame.tick(), true))
        {
            return;
        }

        ItemStack main = sampleItem(frame, InteractionHand.MAIN_HAND);
        ItemStack off = sampleItem(frame, InteractionHand.OFF_HAND);
        int light = sampleLight(frame, avatar.lightCoords);
        HumanoidArm originalArm = avatar.mainArm;
        boolean invisible = avatar.isInvisible;
        matrices.pushPose();

        try (PovItemUseScope scope = new PovItemUseScope(player);
            PovAnchorPlayback.Capture capture = PovAnchorPlayback.beginCapture(frame))
        {
            scope.apply(tracks, frame.tick(), main, off);
            FirstPersonHandsAndItemsRenderState handState = extractHands(player, main, off);
            avatar.mainArm = player.getMainArm();
            avatar.isInvisible = false;

            FirstPersonHandBobbing.apply(FirstPersonHandBobbing.Sample.fromPov(frame), matrices);

            boolean animated = PovAnimatedHands.handles(frame, player, main, off);

            if (!animated)
            {
                float pitch = frame.replay().keyframes.pitch.interpolate(frame.tick()).floatValue();
                float yaw = frame.replay().keyframes.headYaw.interpolate(frame.tick()).floatValue();
                matrices.mulPose(Axis.XP.rotationDegrees((pitch - tracks.renderPitch.interpolate(frame.tick(), pitch)) * 0.1F));
                matrices.mulPose(Axis.YP.rotationDegrees(Mth.wrapDegrees(yaw - tracks.renderYaw.interpolate(frame.tick(), yaw)) * 0.1F));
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
                renderHand(frame, capture, renderer, playerState, handState, matrices, consumers, light, InteractionHand.MAIN_HAND, main);
                renderHand(frame, capture, renderer, playerState, handState, matrices, consumers, light, InteractionHand.OFF_HAND, off);
            }

            PovBodyPartPlayback.render(frame, matrices, light);
            PovAnchorPlayback.render(frame, capture, light);
        }
        finally
        {
            avatar.mainArm = originalArm;
            avatar.isInvisible = invisible;
            matrices.popPose();
        }
    }

    private static FirstPersonHandsAndItemsRenderState extractHands(LocalPlayer player, ItemStack main, ItemStack off)
    {
        FirstPersonHandsAndItems items = player.firstPersonHandsAndItems();
        PovHeldItemAccessor held = (PovHeldItemAccessor) items;
        ItemStack previousMain = held.bbs$getPovMainItem();
        ItemStack previousOff = held.bbs$getPovOffItem();
        FirstPersonHandsAndItemsRenderState state = new FirstPersonHandsAndItemsRenderState();

        try
        {
            held.bbs$setPovMainItem(main);
            held.bbs$setPovOffItem(off);
            items.extractRenderState(player, 0F, state);
        }
        finally
        {
            held.bbs$setPovMainItem(previousMain);
            held.bbs$setPovOffItem(previousOff);
        }

        return state;
    }

    private static void renderHand(PovPlaybackFrame frame, PovAnchorPlayback.Capture capture, PovHandSubmitAccessor renderer,
        PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState handState, PoseStack matrices, SubmitNodeCollector consumers, int light,
        InteractionHand hand, ItemStack item)
    {
        PovHandTracks tracks = frame.replay().pov.hand;
        float tick = frame.tick();
        boolean main = hand == InteractionHand.MAIN_HAND;
        HumanoidArm arm = main ? playerState.avatarRenderState.mainArm : playerState.avatarRenderState.mainArm.getOpposite();
        boolean right = arm == HumanoidArm.RIGHT;

        if (BBSRendering.isIrisShadersEnabled() && !PovIrisHandPass.accepts(item))
        {
            return;
        }

        if (!(main ? handState.handRenderSelection.renderMainHand : handState.handRenderSelection.renderOffHand))
        {
            return;
        }
        float swing = Math.clamp(swing(right ? tracks.rightSwingProgress : tracks.leftSwingProgress, tick), 0F, 1F);
        float equip = Math.clamp((main ? tracks.mainEquipProgress : tracks.offEquipProgress).interpolate(tick, 0F), 0F, 1F);
        Pose pose = tracks.itemPose.interpolate(tick);
        PoseTransform transform = pose == null ? null : pose.transforms.get(main ? "main" : "off");

        matrices.pushPose();

        try
        {
            if (transform != null)
            {
                MatrixStackUtils.applyTransform(matrices, transform);
            }

            Matrix4f preHand = new Matrix4f(matrices.last().pose());

            if (item.isEmpty())
            {
                renderer.bbs$submitPovEmptyArm(matrices, consumers, light, equip, swing, hand, arm, playerState);
            }
            else
            {
                Form form = frame.entity() == null ? null : frame.entity().getForm();
                float pitch = tracks.renderPitch.interpolate(tick, frame.entity() == null ? 0F : frame.entity().getPitch());

                CastRod.during(CastRod.of(form, item, main ? RopeHand.MAIN : RopeHand.OFF), () ->
                    renderer.bbs$submitPovHand(playerState, handState, 0F, pitch, hand, swing, item, equip, matrices, consumers, light));
            }

            capture.captureFallbackIfMissing(preHand, equip, swing, right);
        }
        finally
        {
            matrices.popPose();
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

    public static ItemStack sampleItem(PovPlaybackFrame frame, InteractionHand hand)
    {
        boolean main = hand == InteractionHand.MAIN_HAND;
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
        BlockPos position = BlockPos.containing(
            Mth.lerp(transition, frame.entity().getPrevX(), frame.entity().getX()),
            Mth.lerp(transition, frame.entity().getPrevY(), frame.entity().getY()) + frame.entity().getEyeHeight(),
            Mth.lerp(transition, frame.entity().getPrevZ(), frame.entity().getZ()));

        return LevelRenderer.getLightCoords(frame.entity().getWorld(), position);
    }

    private PovHandPlayback()
    {}
}
