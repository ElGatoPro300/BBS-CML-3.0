package mchorse.bbs_mod.film.replays.pov;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.List;
import java.util.function.Predicate;

/** Persistent POV data. Runtime capture and rendering belong to client adapters. */
public final class ReplayPov extends ValueGroup
{
    public final ValueBoolean enabled = new ValueBoolean("enabled", false);
    public final ValueBoolean headLook = new ValueBoolean("head_look", true);
    public final ValueBoolean hardcoreLook = new ValueBoolean("hardcore_look", false);
    public final ValueBoolean cameraShake = new ValueBoolean("camera_shake", true);
    public final ValueBoolean ropes = new ValueBoolean("ropes", true);
    public final PovCameraTracks camera = new PovCameraTracks("camera");
    public final PovHandTracks hand = new PovHandTracks("hand");
    public final PovHudTracks hud = new PovHudTracks("hud");
    public final PovOverlayTracks overlays = new PovOverlayTracks("overlays");
    public final Clips actions = new Clips("visual_actions", BBSMod.getFactoryPovClips());
    public final ValueBoolean recordChat = new ValueBoolean("record_chat", true);
    public final ValueBoolean recordToasts = new ValueBoolean("record_toasts", true);
    public final ValueBoolean recordMenus = new ValueBoolean("record_menus", true);
    public final ValueBoolean recordGuis = new ValueBoolean("record_guis", true);
    public final ValueBoolean recordScreenEffects = new ValueBoolean("record_screen_effects", true);
    public final ValueBoolean recordParticles = new ValueBoolean("record_particles", true);
    public final ValueBoolean recordCameraShake = new ValueBoolean("record_camera_shake", true);

    private static boolean visitChannels(BaseValue value, Predicate<KeyframeChannel<?>> visitor)
    {
        if (value instanceof Clips)
        {
            return false;
        }
        else if (value instanceof KeyframeChannel<?> channel)
        {
            return visitor.test(channel);
        }
        else if (value instanceof BaseValueGroup group)
        {
            for (BaseValue child : group.getAll())
            {
                if (visitChannels(child, visitor))
                {
                    return true;
                }
            }
        }

        return false;
    }

    public ReplayPov(String id)
    {
        super(id);

        this.add(this.enabled);
        this.add(this.headLook);
        this.add(this.hardcoreLook);
        this.add(this.cameraShake);
        this.add(this.ropes);
        this.add(this.camera);
        this.add(this.hand);
        this.add(this.hud);
        this.add(this.overlays);
        this.add(this.actions);
        this.add(this.recordChat);
        this.add(this.recordToasts);
        this.add(this.recordMenus);
        this.add(this.recordGuis);
        this.add(this.recordScreenEffects);
        this.add(this.recordParticles);
        this.add(this.recordCameraShake);
    }

    private List<ValueBoolean> captureOptions()
    {
        return List.of(this.recordChat, this.recordToasts, this.recordMenus, this.recordGuis,
            this.recordScreenEffects, this.recordParticles, this.recordCameraShake,
            this.overlays.recordEffects, this.overlays.recordBosses);
    }

    public boolean allCaptureEnabled()
    {
        return this.captureOptions().stream().allMatch(ValueBoolean::get);
    }

    public void setAllCapture(boolean enabled)
    {
        for (ValueBoolean option : this.captureOptions()) option.set(enabled);
    }

    /** All POV channels use replay time; static form configuration is not shifted. */
    public void shift(float ticks)
    {
        this.actions.shift(ticks);
        visitChannels(this, channel ->
        {
            for (Keyframe<?> keyframe : channel.getKeyframes())
            {
                keyframe.setTick(keyframe.getTick() + ticks);
            }

            return false;
        });
    }

    public boolean hasData()
    {
        return !this.actions.get().isEmpty() || this.hand.baseForm.get() != null || visitChannels(this, channel -> !channel.isEmpty());
    }

    @Override
    public void copy(BaseValueGroup group)
    {
        /* Dynamic form channels must be reconstructed even when the destination is empty. */
        this.fromData(group.toData());
    }
}
