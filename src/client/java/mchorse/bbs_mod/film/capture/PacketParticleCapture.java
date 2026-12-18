package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.pov.PovClientParticles;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.ParticleGroupForm;
import mchorse.bbs_mod.forms.forms.ParticleStreamForm;
import mchorse.bbs_mod.forms.forms.utils.ParticleSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;

import net.minecraft.client.MinecraftClient;
import net.minecraft.network.packet.s2c.play.ParticleS2CPacket;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Records the particles the server sends in packets (a command, a command block, a plugin), which carry no sender. Each packet is an
 * event; the events are merged only where they repeat exactly ({@link PacketEmitterMerger}) and, when the take ends, they become the
 * emitters of a Particle group on a replay of their own. A packet that the take does not keep (a type or a place it was not asked for,
 * or a take that is full) is left to the particles of the point of view, so no particle is lost.
 */
final class PacketParticleCapture
{
    private final PacketParticleSorter sorter = new PacketParticleSorter(PacketEmitterMerger.DEFAULT_LIMIT);
    /** The types the overlay chose, {@code null} until it says, which leaves the saved choice. */
    private Set<String> types;
    /** The area of the take; {@code null} until the overlay says, which takes the packets of the whole reach of the server. */
    private CaptureConditions area;

    /** The choices of the overlay for this take. */
    void begin(String typesText, CaptureConditions area)
    {
        this.types = ParticleTypeFilter.parse(typesText);
        this.area = area;
    }

    void clear()
    {
        this.sorter.clear();
        this.types = null;
        this.area = null;
    }

    /**
     * Notes a packet at a tick.
     *
     * @return whether the take keeps it, so the particles it makes are not recorded again from the point of view
     */
    boolean note(ParticleS2CPacket packet, int tick)
    {
        ParticleSettings settings;

        try
        {
            settings = PovClientParticles.settingsOf(packet.getParameters());
        }
        catch (RuntimeException exception)
        {
            return false;
        }

        String particle = settings.particle.toString();
        Set<String> accepted = this.types != null ? this.types : ParticleTypeFilter.parse(BBSSettings.recordingMobCaptureConditions.worldParticleTypes.get());

        if (!ParticleTypeFilter.accepts(accepted, particle) || this.area != null && !this.area.contains(packet.getX(), packet.getY(), packet.getZ()))
        {
            return false;
        }

        PacketParticleEvent event = new PacketParticleEvent(particle, settings.arguments == null ? "" : settings.arguments,
            packet.getX(), packet.getY(), packet.getZ(), (float) packet.getOffsetX(), (float) packet.getOffsetY(), (float) packet.getOffsetZ(),
            packet.getSpeed(), packet.getCount());
        boolean kept = this.sorter.add(tick, event);

        if (!kept && this.sorter.takeWarning() && MinecraftClient.getInstance().player != null)
        {
            MinecraftClient.getInstance().player.sendMessage(Text.literal(this.full().get()), true);
        }

        return kept;
    }

    /**
     * The take is over: what it read is written as a replay with a Particle group, and the particles that made too many emitters (a heavy
     * effect of a plugin) as another with a Particle stream.
     *
     * @return the replays, none when the take read nothing
     */
    List<Replay> finish(Film film)
    {
        List<PacketEmitterMerger.Emitter> emitters = this.sorter.finish();
        List<Replay> made = new ArrayList<>();

        if (this.sorter.getRefused() > 0)
        {
            IKey message = this.full();

            MinecraftClient.getInstance().execute(() ->
            {
                UIBaseMenu menu = UIScreen.getCurrentMenu();

                if (menu != null)
                {
                    menu.context.notifyError(message);
                }
            });
        }

        if (!emitters.isEmpty())
        {
            made.add(this.groupReplay(film, emitters));
        }

        if (this.sorter.hasStream())
        {
            made.add(this.streamReplay(film));
        }

        return made;
    }

    private Replay groupReplay(Film film, List<PacketEmitterMerger.Emitter> emitters)
    {
        double[] anchor = PacketEmitterWriter.anchor(emitters);
        Replay[] made = {null};

        BaseValue.edit(film.replays, (replays) ->
        {
            Replay replay = replays.addReplay();
            ParticleGroupForm form = new ParticleGroupForm();
            List<PacketEmitterWriter.Written> written = PacketEmitterWriter.write(form.emitters, emitters, anchor);

            replay.form.set(form);
            replay.label.set(UIKeys.FILM_MOB_CAPTURE_WORLD_PARTICLES_LABEL.get());
            replay.keyframes.x.insert(0F, anchor[0]);
            replay.keyframes.y.insert(0F, anchor[1]);
            replay.keyframes.z.insert(0F, anchor[2]);

            /* A continuous emitter goes on while its packets come: it is switched off the tick after the last one */
            for (PacketEmitterWriter.Written emitter : written)
            {
                if (emitter.continuous())
                {
                    ReplayPropertyWriter.insert(replay, "emitters/" + emitter.id() + "/enabled", emitter.start(), true);
                    ReplayPropertyWriter.insert(replay, "emitters/" + emitter.id() + "/enabled", emitter.last() + 1, false);
                }

                /* One that moved keeps its place in the three tracks of its offset: one emitter, and not one for each place */
                for (PacketPathThinner.Key key : emitter.path())
                {
                    ReplayPropertyWriter.insert(replay, "emitters/" + emitter.id() + "/offset_x", key.tick(), (float) key.x());
                    ReplayPropertyWriter.insert(replay, "emitters/" + emitter.id() + "/offset_y", key.tick(), (float) key.y());
                    ReplayPropertyWriter.insert(replay, "emitters/" + emitter.id() + "/offset_z", key.tick(), (float) key.z());
                }
            }

            made[0] = replay;
        });

        return made[0];
    }

    /** The heavy particles are one text in a Particle stream: a replay of its own, placed at the block of its first packet. */
    private Replay streamReplay(Film film)
    {
        double[] anchor = this.sorter.streamAnchor();
        ParticleStream stream = this.sorter.stream(anchor);
        Replay[] made = {null};

        BaseValue.edit(film.replays, (replays) ->
        {
            Replay replay = replays.addReplay();
            ParticleStreamForm form = new ParticleStreamForm();

            form.events.set(stream.toText());
            replay.form.set(form);
            replay.label.set(UIKeys.FILM_MOB_CAPTURE_WORLD_PARTICLES_STREAM_LABEL.get());
            replay.keyframes.x.insert(0F, anchor[0]);
            replay.keyframes.y.insert(0F, anchor[1]);
            replay.keyframes.z.insert(0F, anchor[2]);

            made[0] = replay;
        });

        return made[0];
    }

    private IKey full()
    {
        return UIKeys.FILM_MOB_CAPTURE_WORLD_PARTICLES_FULL.format(this.sorter.getLimit());
    }
}
