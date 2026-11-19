package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.client.hud.HotbarClientItems;
import mchorse.bbs_mod.film.replays.pov.PovRecording;
import mchorse.bbs_mod.film.replays.pov.actions.PovScreenEffectClip;
import mchorse.bbs_mod.mixin.client.PovEffectCaptureAccessor;
import mchorse.bbs_mod.mixin.client.PovHudEffectAccessor;
import mchorse.bbs_mod.mixin.client.PovOverlayCaptureInvoker;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.world.border.WorldBorder;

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

    public void capture(MinecraftClient client, int tick)
    {
        this.sampled.clear();
        ClientPlayerEntity player = client.player;
        float phase = ((PovEffectCaptureAccessor) client.gameRenderer).bbs$getPovRendererTicks();
        this.write(client, "fire", !player.isSpectator() && (player.isOnFire() || player.isInLava()) ? 1F : 0F, phase, tick, clip -> {});
        this.write(client, "frost", player.getFreezingScale(), phase, tick, clip -> {});
        this.write(client, "pumpkin", player.getEquippedStack(EquipmentSlot.HEAD).isOf(Items.CARVED_PUMPKIN) ? 1F : 0F, phase, tick, clip -> {});
        this.write(client, "spyglass", player.isUsingSpyglass() ? 1F : 0F, phase, tick,
            clip -> PovRecording.write(clip.scale, tick - clip.tick.get(), ((PovHudEffectAccessor) client.inGameHud).bbs$getPovSpyglassScale()));
        BlockState block = player.noClip ? null : PovOverlayCaptureInvoker.bbs$getPovInWallBlock(player);
        this.write(client, "suffocation", block == null ? 0F : 1F, phase, tick,
            clip -> PovRecording.write(clip.block, tick - clip.tick.get(), PovClientBlocks.capture(block)));
        this.write(client, "underwater", !player.isSpectator() && player.isSubmergedIn(FluidTags.WATER) ? 0.1F : 0F, phase, tick, clip ->
        {
            int local = tick - clip.tick.get();
            PovRecording.write(clip.offsetX, local, -player.getYaw() / 64F);
            PovRecording.write(clip.offsetY, local, player.getPitch() / 64F);
        });
        boolean nausea = player.hasStatusEffect(StatusEffects.NAUSEA);
        float distortion = client.options.getDistortionEffectScale().getValue().floatValue();
        this.write(client, "portal", nausea ? 0F : player.nauseaIntensity, phase, tick,
            clip -> PovRecording.write(clip.scale, tick - clip.tick.get(), distortion * distortion));
        this.write(client, "nausea", nausea ? player.nauseaIntensity : 0F, phase, tick,
            clip -> PovRecording.write(clip.scale, tick - clip.tick.get(), distortion * distortion));
        this.write(client, "night_vision", player.hasStatusEffect(StatusEffects.NIGHT_VISION) ? GameRenderer.getNightVisionStrength(player, 0F) : 0F, phase, tick, clip -> {});
        StatusEffectInstance blind = player.getStatusEffect(StatusEffects.BLINDNESS);
        this.write(client, "blindness", blind == null ? 0F : blind.isInfinite() ? 1F : Math.min(1F, blind.getDuration() / 20F), phase, tick, clip -> {});
        StatusEffectInstance darkness = player.getStatusEffect(StatusEffects.DARKNESS);
        this.write(client, "darkness", darkness == null ? 0F : darkness.getFactorCalculationData().map(data -> data.lerp(player, 0F)).orElse(0F), player.age, tick, clip -> {});
        this.vignette(client, phase, tick);
        this.floating(client, tick);
        this.active.keySet().retainAll(this.sampled);
    }

    private void vignette(MinecraftClient client, float phase, int tick)
    {
        if (!MinecraftClient.isFancyGraphicsOrBetter())
        {
            return;
        }
        WorldBorder border = client.world.getWorldBorder();
        double warning = Math.max(border.getWarningBlocks(), Math.min(border.getShrinkingSpeed() * border.getWarningTime() * 1000D,
            Math.abs(border.getSizeLerpTarget() - border.getSize())));
        double distance = border.getDistanceInsideBorder(client.player);
        boolean red = warning > 0D && distance < warning;
        float value = red ? (float) (1D - distance / warning) : client.inGameHud.vignetteDarkness;
        this.write(client, "vignette", value, phase, tick, clip ->
            PovRecording.write(clip.tint, tick - clip.tick.get(), red ? new Color(0F, 1F, 1F) : Color.white()));
    }

    private void floating(MinecraftClient client, int tick)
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

    private void write(MinecraftClient client, String type, float intensity, float phase, int tick, Consumer<PovScreenEffectClip> details)
    {
        if (intensity <= 0.001F)
        {
            return;
        }
        this.sampled.add(type);
        PovScreenEffectClip clip = this.active.get(type);
        int width = client.getWindow().getScaledWidth();
        int height = client.getWindow().getScaledHeight();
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
