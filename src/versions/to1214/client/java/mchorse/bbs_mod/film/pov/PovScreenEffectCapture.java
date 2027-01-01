package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.client.hud.HotbarClientItems;
import mchorse.bbs_mod.film.replays.pov.PovRecording;
import mchorse.bbs_mod.film.replays.pov.actions.PovScreenEffectClip;
import mchorse.bbs_mod.mixin.client.PovEffectCaptureAccessor;
import mchorse.bbs_mod.mixin.client.PovHudEffectAccessor;
import mchorse.bbs_mod.mixin.client.PovOverlayCaptureInvoker;
import mchorse.bbs_mod.platform.Effects;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** Take-owned intervals. Capturing presentation never installs effects on a replay/player. */
public final class PovScreenEffectCapture
{
    private final Clips data;
    private final Map<String, PovScreenEffectClip> active = new HashMap<>();
    private final Set<String> sampled = new HashSet<>();
    private int floatingTime;

    public PovScreenEffectCapture(Clips data)
    {
        this.data = data;
    }

    public void reset()
    {
        this.active.clear();
        this.floatingTime = 0;
    }

    public void capture(Minecraft client, int tick)
    {
        this.sampled.clear();
        LocalPlayer player = client.player;
        float phase = ((PovEffectCaptureAccessor) client.gameRenderer).bbs$getPovRendererTicks();
        this.write(client, "fire", !player.isSpectator() && (player.isOnFire() || player.isInLava()) ? 1F : 0F, phase, tick, clip -> {});
        this.write(client, "frost", player.getPercentFrozen(), phase, tick, clip -> {});
        this.write(client, "pumpkin", player.getItemBySlot(EquipmentSlot.HEAD).is(Items.CARVED_PUMPKIN) ? 1F : 0F, phase, tick, clip -> {});
        this.write(client, "spyglass", player.isScoping() ? 1F : 0F, phase, tick,
            clip -> PovRecording.write(clip.scale, tick - clip.tick.get(), ((PovHudEffectAccessor) client.gui).bbs$getPovSpyglassScale()));
        BlockState block = player.noPhysics ? null : PovOverlayCaptureInvoker.bbs$getPovInWallBlock(player);
        this.write(client, "suffocation", block == null ? 0F : 1F, phase, tick,
            clip -> PovRecording.write(clip.block, tick - clip.tick.get(), PovClientBlocks.capture(block)));
        this.write(client, "underwater", !player.isSpectator() && player.isEyeInFluid(FluidTags.WATER) ? 0.1F : 0F, phase, tick, clip ->
        {
            int local = tick - clip.tick.get();
            PovRecording.write(clip.offsetX, local, -player.getYRot() / 64F);
            PovRecording.write(clip.offsetY, local, player.getXRot() / 64F);
        });
        boolean nausea = player.hasEffect(MobEffects.CONFUSION);
        float distortion = client.options.screenEffectScale().get().floatValue();
        this.write(client, "portal", nausea ? 0F : player.spinningEffectIntensity, phase, tick,
            clip -> PovRecording.write(clip.scale, tick - clip.tick.get(), distortion * distortion));
        this.write(client, "nausea", nausea ? player.spinningEffectIntensity : 0F, phase, tick,
            clip -> PovRecording.write(clip.scale, tick - clip.tick.get(), distortion * distortion));
        this.write(client, "night_vision", player.hasEffect(MobEffects.NIGHT_VISION) ? GameRenderer.getNightVisionScale(player, 0F) : 0F, phase, tick, clip -> {});
        MobEffectInstance blind = player.getEffect(MobEffects.BLINDNESS);
        this.write(client, "blindness", blind == null ? 0F : blind.isInfiniteDuration() ? 1F : Math.min(1F, blind.getDuration() / 20F), phase, tick, clip -> {});
        MobEffectInstance darkness = player.getEffect(MobEffects.DARKNESS);
        this.write(client, "darkness", darkness == null ? 0F : Effects.strength(darkness, player), player.tickCount, tick, clip -> {});
        this.vignette(client, phase, tick);
        this.floating(client, tick);
        this.active.keySet().retainAll(this.sampled);
    }

    private void vignette(Minecraft client, float phase, int tick)
    {
        if (!Minecraft.useFancyGraphics())
        {
            return;
        }
        WorldBorder border = client.level.getWorldBorder();
        double warning = Math.max(border.getWarningBlocks(), Math.min(border.getLerpSpeed() * border.getWarningTime() * 1000D,
            Math.abs(border.getLerpTarget() - border.getSize())));
        double distance = border.getDistanceToBorder(client.player);
        boolean red = warning > 0D && distance < warning;
        float value = red ? (float) (1D - distance / warning) : client.gui.vignetteBrightness;
        this.write(client, "vignette", value, phase, tick, clip ->
            PovRecording.write(clip.tint, tick - clip.tick.get(), red ? new Color(0F, 1F, 1F) : Color.white()));
    }

    private void floating(Minecraft client, int tick)
    {
        PovEffectCaptureAccessor renderer = (PovEffectCaptureAccessor) client.gameRenderer;
        int time = renderer.bbs$getPovFloatingTime();
        ItemStack item = renderer.bbs$getPovFloatingItem();
        if (time > this.floatingTime)
        {
            this.active.remove("totem");
        }
        this.floatingTime = time;
        this.write(client, "totem", item == null || item.isEmpty() || time <= 0 ? 0F : 1F, 40F - time, tick, clip ->
        {
            int local = tick - clip.tick.get();
            PovRecording.write(clip.item, local, HotbarClientItems.encode(item));
            PovRecording.write(clip.offsetX, local, renderer.bbs$getPovFloatingX());
            PovRecording.write(clip.offsetY, local, renderer.bbs$getPovFloatingY());
        });
    }

    private void write(Minecraft client, String type, float intensity, float phase, int tick, Consumer<PovScreenEffectClip> details)
    {
        if (intensity <= 0.001F)
        {
            return;
        }
        this.sampled.add(type);
        PovScreenEffectClip clip = this.active.get(type);
        int width = client.getWindow().getGuiScaledWidth();
        int height = client.getWindow().getGuiScaledHeight();
        if (clip == null || clip.canvasWidth.get() != width || clip.canvasHeight.get() != height)
        {
            clip = new PovScreenEffectClip();
            clip.type.set(type);
            clip.tick.set(tick);
            clip.recorded.set(true);
            clip.canvasWidth.set(width);
            clip.canvasHeight.set(height);
            this.active.put(type, clip);
            this.data.addClip(clip);
        }
        int local = tick - clip.tick.get();
        clip.duration.set(local + 1);
        clip.layer.set(this.data.findFreeLayer(clip));
        PovRecording.write(clip.intensity, local, Math.max(0F, Math.min(1F, intensity)));
        PovRecording.write(clip.phase, local, phase);
        details.accept(clip);
    }
}
