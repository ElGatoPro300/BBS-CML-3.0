package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.pov.PovOverlayTracks;
import mchorse.bbs_mod.film.replays.pov.PovRecording;
import mchorse.bbs_mod.mixin.client.PovBossBarAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffectInstance;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Take-owned capture; source IDs survive row reorder and unrelated authored rows. */
public final class PovOverlayCapture
{
    private final Replay target;
    private final PovOverlayTracks data;

    public PovOverlayCapture(Replay target, PovOverlayTracks data)
    {
        this.target = target;
        this.data = data;
        if (target != null)
        {
            for (PovOverlayTracks.Row row : target.pov.overlays.effects.getList())
            {
                data.effects.getOrCreate(row.source.get());
            }
            for (PovOverlayTracks.Row row : target.pov.overlays.bosses.getList())
            {
                data.bosses.getOrCreate(row.source.get());
            }
        }
    }

    public void capture(Minecraft client, int tick)
    {
        if (this.target.pov.overlays.recordEffects.get())
        {
            this.effects(client, tick);
        }
        if (this.target.pov.overlays.recordBosses.get())
        {
            this.bosses(client, tick);
        }
    }

    private void effects(Minecraft client, int tick)
    {
        Set<String> active = new HashSet<>();
        for (MobEffectInstance instance : client.player.getActiveEffects())
        {
            String id = BuiltInRegistries.MOB_EFFECT.getKey(instance.getEffect().value()).toString();
            active.add(id);
            PovOverlayTracks.Effect row = this.data.effects.getOrCreate(id);
            PovRecording.write(row.duration, tick, instance.isInfiniteDuration() ? -1 : instance.getDuration());
            PovRecording.write(row.amplifier, tick, instance.getAmplifier());
            PovRecording.write(row.ambient, tick, instance.isAmbient());
            PovRecording.write(row.icon, tick, instance.showIcon());
        }
        for (PovOverlayTracks.Effect row : this.data.effects.getList())
        {
            PovRecording.write(row.visible, tick, active.contains(row.source.get()));
        }
    }

    private void bosses(Minecraft client, int tick)
    {
        Set<String> active = new HashSet<>();
        Map<UUID, LerpingBossEvent> bars = ((PovBossBarAccessor) client.gui.hud.getBossOverlay()).bbs$getPovBossBars();
        int count = 0;
        for (Map.Entry<UUID, LerpingBossEvent> entry : bars.entrySet())
        {
            if (count++ >= 9)
            {
                break;
            }
            String id = entry.getKey().toString();
            active.add(id);
            LerpingBossEvent bar = entry.getValue();
            PovOverlayTracks.Boss row = this.data.bosses.getOrCreate(id);
            PovRecording.write(row.content.text.track, tick, bar.getName().getString());
            PovRecording.write(row.content.progress.track, tick, (double) bar.getProgress());
            PovRecording.write(row.content.palette.track, tick, (double) bar.getColor().ordinal());
            PovRecording.write(row.content.style.track, tick, (double) bar.getOverlay().ordinal());
        }
        for (PovOverlayTracks.Boss row : this.data.bosses.getList())
        {
            PovRecording.write(row.visible, tick, active.contains(row.source.get()));
        }
    }
}
