package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.hud.HotbarClientItems;
import mchorse.bbs_mod.film.FirstPersonHandBobbing;
import mchorse.bbs_mod.film.pov.compat.PovIrisHandPass;
import mchorse.bbs_mod.film.replays.pov.PovHandTracks;
import mchorse.bbs_mod.mixin.client.PovHeldItemAccessor;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.ItemInHandRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import com.mojang.math.Axis;

/** Runs both vanilla/Iris hand pathways from the same replay-time sample. */
public final class PovHandPlayback
{
    public static void render(PovPlaybackFrame frame, ItemInHandRenderer renderer, LocalPlayer player,
        PoseStack matrices, SubmitNodeCollector consumers, int light)
    {
        PovHandTracks tracks = frame.replay().pov.hand;

        if (!frame.hands() || !tracks.visible.interpolate(frame.tick(), true))
        {
            return;
        }

        PovHeldItemAccessor held = (PovHeldItemAccessor) renderer;
        ItemStack main = sampleItem(frame, InteractionHand.MAIN_HAND);
        ItemStack off = sampleItem(frame, InteractionHand.OFF_HAND);
        light = sampleLight(frame, light);
        matrices.pushPose();

        try (PovItemUseScope scope = new PovItemUseScope(player))
        {
            scope.apply(tracks, frame.tick(), main, off);

            int tick = (int) Math.floor(frame.tick());
            FirstPersonHandBobbing.apply(new FirstPersonHandBobbing.Sample(frame.replay(), tick, frame.tick() - tick, frame.entity()), matrices);

            float pitch = frame.replay().keyframes.pitch.interpolate(frame.tick()).floatValue();
            float yaw = frame.replay().keyframes.headYaw.interpolate(frame.tick()).floatValue();
            matrices.mulPose(Axis.XP.rotationDegrees((pitch - tracks.renderPitch.interpolate(frame.tick(), pitch)) * 0.1F));
            matrices.mulPose(Axis.YP.rotationDegrees(Mth.wrapDegrees(yaw - tracks.renderYaw.interpolate(frame.tick(), yaw)) * 0.1F));
            Transform offset = tracks.cameraOffset.interpolate(frame.tick());

            if (offset != null)
            {
                MatrixStackUtils.applyTransform(matrices, offset);
            }

            renderHand(frame, held, player, matrices, consumers, light, InteractionHand.MAIN_HAND, main);
            renderHand(frame, held, player, matrices, consumers, light, InteractionHand.OFF_HAND, off);
            PovBodyPartPlayback.render(frame, matrices, light);
        }
        finally
        {
            matrices.popPose();
        }
    }

    private static void renderHand(PovPlaybackFrame frame, PovHeldItemAccessor held, LocalPlayer player,
        PoseStack matrices, SubmitNodeCollector consumers, int light, InteractionHand hand, ItemStack item)
    {
        PovHandTracks tracks = frame.replay().pov.hand;
        float tick = frame.tick();
        boolean main = hand == InteractionHand.MAIN_HAND;
        boolean right = (player.getMainArm() == HumanoidArm.RIGHT) == main;
        ItemUseAnimation action = player.getUseItem().getUseAnimation();

        if (BBSRendering.isIrisShadersEnabled() && !PovIrisHandPass.accepts(item))
        {
            return;
        }

        if (player.isUsingItem() && hand != player.getUsedItemHand()
            && (action == ItemUseAnimation.BOW || action == ItemUseAnimation.CROSSBOW))
        {
            return;
        }
        float swing = (right ? tracks.rightSwingProgress : tracks.leftSwingProgress).interpolate(tick, 0F);
        float equip = (main ? tracks.mainEquipProgress : tracks.offEquipProgress).interpolate(tick, 0F);
        Pose pose = tracks.itemPose.interpolate(tick);
        PoseTransform transform = pose == null ? null : pose.transforms.get(main ? "main" : "off");

        matrices.pushPose();

        try
        {
            if (transform != null)
            {
                MatrixStackUtils.applyTransform(matrices, transform);
            }

            if (!main && item.isEmpty() && !player.isInvisible())
            {
                held.bbs$drawPovEmptyArm(matrices, consumers, light, Mth.clamp(equip, 0F, 1F),
                    Mth.clamp(swing, 0F, 1F), right ? HumanoidArm.RIGHT : HumanoidArm.LEFT);
            }
            else
            {
                held.bbs$drawPovHand(player, 0F, tracks.renderPitch.interpolate(tick, frame.entity() == null ? 0F : frame.entity().getPitch()),
                    hand, Mth.clamp(swing, 0F, 1F), item, Mth.clamp(equip, 0F, 1F), matrices, consumers, light);
            }
        }
        finally
        {
            matrices.popPose();
        }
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

        return net.minecraft.util.LightCoordsUtil.getLightCoords(frame.entity().getWorld(), position);
    }

    private PovHandPlayback()
    {}
}
