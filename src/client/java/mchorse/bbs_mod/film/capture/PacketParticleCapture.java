package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.pov.PovClientParticles;
import mchorse.bbs_mod.film.replays.Replay;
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

import com.mojang.logging.LogUtils;

import org.slf4j.Logger;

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
    private static final Logger LOGGER = LogUtils.getLogger();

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
        PacketParticleSorter.Plan plan = this.sorter.plan();
        List<Replay> made = new ArrayList<>();

        this.logJoins(plan);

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

        /* Separate effects (another type, or far apart) are a Particle group each, and a heavy one a Particle stream */
        for (EmitterClusters.Cluster cluster : plan.groups())
        {
            made.add(this.groupReplay(film, cluster.emitters(), plan.groups().size() > 1 ? suffix(cluster.particle()) : ""));
        }

        for (PacketParticleSorter.StreamPart part : plan.streams())
        {
            made.add(this.streamReplay(film, part, plan.streams().size() > 1 ? suffix(part.particle()) : ""));
        }

        return made;
    }

    /** PS16: writes to the log why emitters of one particle started where another was running, and how the emitters follow one another. */
    private void logJoins(PacketParticleSorter.Plan plan)
    {
        List<PacketEmitterMerger.Emitter> emitters = new ArrayList<>();

        plan.groups().forEach((cluster) -> emitters.addAll(cluster.emitters()));

        List<String> lines = EmitterJoinReport.lines(this.sorter.cuts(), EmitterJoinReport.links(emitters), emitters);

        lines.addAll(this.sorter.joinLines());

        if (!lines.isEmpty())
        {
            LOGGER.info("[particle capture] {} emitters, {} lines of how they follow one another", emitters.size(), lines.size());
            lines.forEach((line) -> LOGGER.info("[particle capture] {}", line));
        }
    }

    private static String suffix(String particle)
    {
        return particle.isEmpty() ? "" : " (" + particle + ")";
    }

    /** @param suffix the type of the particles, when the take made several groups, so they can be told apart */
    private Replay groupReplay(Film film, List<PacketEmitterMerger.Emitter> emitters, String suffix)
    {
        double[] anchor = PacketEmitterWriter.anchor(emitters);

        return PacketGroupReplay.write(film, emitters, anchor, anchor, UIKeys.FILM_MOB_CAPTURE_WORLD_PARTICLES_LABEL.get() + suffix);
    }

    /** A heavy effect is one text in a Particle stream: a replay of its own, placed at the block of its first packet. */
    private Replay streamReplay(Film film, PacketParticleSorter.StreamPart part, String suffix)
    {
        double[] anchor = part.anchor();
        Replay[] made = {null};

        BaseValue.edit(film.replays, (replays) ->
        {
            Replay replay = replays.addReplay();
            ParticleStreamForm form = new ParticleStreamForm();

            form.events.set(part.stream().toText());
            replay.form.set(form);
            replay.label.set(UIKeys.FILM_MOB_CAPTURE_WORLD_PARTICLES_STREAM_LABEL.get() + suffix);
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
