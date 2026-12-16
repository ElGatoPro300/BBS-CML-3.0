package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.api.adapter.hud.HotbarReplayCapture;
import mchorse.bbs_mod.client.hud.HotbarClientItems;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.film.pov.gui.PovGuiCapture;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.pov.PovHandTracks;
import mchorse.bbs_mod.film.replays.pov.PovRecording;
import mchorse.bbs_mod.film.replays.pov.ReplayPov;
import mchorse.bbs_mod.mixin.client.MouseAccessor;
import mchorse.bbs_mod.mixin.client.PovHeldItemAccessor;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.InBedChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** One take buffer. Constructing it never changes the destination replay. */
public final class PovCapture
{
    public final ReplayPov data = new ReplayPov("pov");
    public final KeyframeChannel<String> hud = new KeyframeChannel<>(HotbarReplayCapture.TRACK, KeyframeFactories.STRING);
    private final Replay target;
    private final boolean clipTake;
    private final PovOverlayCapture overlays;
    private final PovVisualCapture visuals;
    private int start = -1;
    private int end = -1;

    public PovCapture(Replay target)
    {
        this(target, false);
    }

    public PovCapture(Replay target, boolean clipTake)
    {
        this.target = target;
        this.clipTake = clipTake;
        this.overlays = new PovOverlayCapture(target, this.data.overlays);
        this.visuals = new PovVisualCapture(target, this.data.actions);
    }

    public void capture(int tick)
    {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;

        if (player == null || !this.isEnabled() || tick < 0)
        {
            return;
        }

        this.start = this.start < 0 ? tick : Math.min(this.start, tick);
        this.end = Math.max(this.end, tick);
        this.overlays.capture(client, tick);
        this.visuals.capture(client, tick);
        PovHandTracks hand = this.data.hand;
        PovHeldItemAccessor held = (PovHeldItemAccessor) player.firstPersonHandsAndItems();
        boolean left = player.getMainArm() == HumanoidArm.LEFT;
        LivingEntity.SwingDescription swingDesc = player.getCurrentSwing();
        boolean swingLeft = (swingDesc != null && swingDesc.hand() == InteractionHand.OFF_HAND) != left;
        float swing = player.getSwingAnimation(0F);

        this.write(hand.rightSwingProgress, tick, swingLeft ? 0F : swing);
        this.write(hand.leftSwingProgress, tick, swingLeft ? swing : 0F);
        this.write(hand.mainEquipProgress, tick, 1F - held.bbs$getPovMainEquip());
        this.write(hand.offEquipProgress, tick, 1F - held.bbs$getPovOffEquip());
        this.write(hand.mainItem, tick, HotbarClientItems.encode(held.bbs$getPovMainItem()));
        this.write(hand.offItem, tick, HotbarClientItems.encode(held.bbs$getPovOffItem()));
        this.write(hand.activeHand, tick, player.isUsingItem() ? player.getUsedItemHand() == InteractionHand.OFF_HAND ? 2 : 1 : 0);
        this.write(hand.activeItem, tick, HotbarClientItems.encode(player.getUseItem()));
        this.write(hand.showUseParticles, tick, player.isUsingItem());
        this.write(hand.useTime, tick, player.getTicksUsingItem());
        this.write(hand.leftMainArm, tick, left);
        this.write(hand.renderYaw, tick, player.yBob);
        this.write(hand.renderPitch, tick, player.xBob);
        this.write(hand.bobPhase, tick, player.avatarState().getInterpolatedWalkDistance(1F));
        this.write(hand.bobStrength, tick, player.avatarState().getInterpolatedBob(1F));

        this.writeCamera(this.data.camera.hurtTime, tick, player.hurtTime);
        this.writeCamera(this.data.camera.maxHurtTime, tick, player.hurtDuration);
        this.writeCamera(this.data.camera.damageYaw, tick, player.getHurtDir());
        this.writeCamera(this.data.camera.deathTime, tick, player.isDeadOrDying() ? player.deathTime : 0);

        PovRecording.write(this.hud, tick, DataToString.toString(HotbarReplayCapture.capture(player), false));

        boolean cursor = client.gui.screen() != null && !(client.gui.screen() instanceof UIScreen);
        this.writeHud(this.data.hud.inventoryVisible, tick, client.gui.screen() instanceof InventoryScreen
            || client.gui.screen() instanceof CreativeModeInventoryScreen);
        this.writeHud(this.data.hud.cursorVisible, tick, cursor);
        this.writeHud(this.data.hud.cursorX, tick, ((MouseAccessor) client.mouseHandler).bbs$getX() / Math.max(1, client.getWindow().getWidth()));
        this.writeHud(this.data.hud.cursorY, tick, ((MouseAccessor) client.mouseHandler).bbs$getY() / Math.max(1, client.getWindow().getHeight()));
        this.writeHud(this.data.hud.cursorItem, tick, HotbarClientItems.encode(client.gui.screen() instanceof AbstractContainerScreen<?>
            ? player.containerMenu.getCarried() : ItemStack.EMPTY));

        for (int i = 0; i < this.data.hud.inventory.size(); i++)
        {
            KeyframeChannel<String> channel = this.data.hud.inventory.get(i);

            this.writeHud(channel, tick, HotbarClientItems.encode(player.getInventory().getItem(i + 9)));
        }
    }

    public boolean capturesPausedScreen(Screen screen)
    {
        return this.isEnabled()
            && (PovGuiCapture.type(screen) != null || screen instanceof PauseScreen
                || screen instanceof DeathScreen || screen instanceof InBedChatScreen);
    }

    public void queueParticle(ParticleOptions effect, Particle particle, double x, double y, double z, double vx, double vy, double vz)
    {
        if (this.isEnabled() && this.target.pov.recordParticles.get())
        {
            this.visuals.queueParticle(effect, particle, x, y, z, vx, vy, vz);
        }
    }

    private boolean isEnabled()
    {
        return this.target != null && (this.clipTake || this.target.pov.enabled.get());
    }

    private <T> void write(KeyframeChannel<T> channel, int tick, T value)
    {
        if (!this.target.pov.hand.disabledTracks.get().contains(channel.getId()))
        {
            PovRecording.write(channel, tick, value);
        }
    }

    private <T> void writeCamera(KeyframeChannel<T> channel, int tick, T value)
    {
        if (this.target.pov.recordCameraShake.get() && !this.target.pov.camera.disabledTracks.get().contains(channel.getId()))
        {
            PovRecording.write(channel, tick, value);
        }
    }

    private <T> void writeHud(KeyframeChannel<T> channel, int tick, T value)
    {
        if (!this.target.pov.hud.disabledTracks.get().contains(channel.getId()))
        {
            PovRecording.write(channel, tick, value);
        }
    }

    public void merge(Replay replay)
    {
        if (this.start < 0 || replay == null || (!this.clipTake && replay != this.target))
        {
            return;
        }

        PovRecording.merge(replay.pov, this.data, this.start, this.end);
        this.mergeVisuals(replay);

        if (replay.keyframes.get(HotbarReplayCapture.TRACK) instanceof KeyframeChannel<?> snapshot)
        {
            PovRecording.mergeChannel(snapshot, this.hud, this.start, this.end);
        }
    }

    public void mergeVisuals(Replay replay)
    {
        if (this.start >= 0 && (replay == this.target || this.clipTake && replay != null))
        {
            this.visuals.merge(replay, this.start, this.end);
        }
    }
}
