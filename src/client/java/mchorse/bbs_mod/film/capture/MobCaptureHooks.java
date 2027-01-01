package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.Films;
import mchorse.bbs_mod.film.Recorder;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.controller.UIFilmController;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.world.entity.Entity;

/** Where the game tells the capture that the player touched an entity. */
public final class MobCaptureHooks
{
    private MobCaptureHooks()
    {}

    /** Hitting or using an entity during a take adds it to the film, unless the film already plays it and so it cannot be seen. */
    public static void onEntityInteraction(Entity target)
    {
        if (!MobCaptureRecorder.isEnabled() || CapturedEntityHider.hides(target))
        {
            return;
        }

        Take take = take();

        if (take != null)
        {
            take.capture().tryCapture(take.film(), take.tick(), target);
        }
    }

    /** The server reported a hit: it becomes a clip on the captured mobs that took part in it. */
    public static void onCombat(int victimId, int sourceId, int projectileId, float amount, byte kind)
    {
        Take take = take();

        if (take != null)
        {
            MobActionCapture.handleCombat(take.film(), take.tick(), take.capture(), take.projectiles(), take.recordsActions(), victimId, sourceId, projectileId, amount, kind);
        }
    }

    /** The server reported that a mob became another one: the capture follows the successor, also from the countdown on. */
    public static void onConversion(int oldEntityId, int newEntityId)
    {
        Take take = take(true);

        if (take != null)
        {
            take.capture().onConversion(take.film(), oldEntityId, newEntityId);
        }
    }

    /** The server reported a birth: it is noted during the countdown too, for when the take runs. */
    public static void onEntitySpawned(int entityId)
    {
        Films films = BBSModClient.getFilms();
        Recorder recorder = films.getRecorder();
        MobCaptureRecorder capture = recorder == null ? films.getEditorMobCapture() : recorder.getMobCapture();

        capture.announceBirth(entityId);
    }

    public static void onParticlePacket(ClientboundLevelParticlesPacket packet)
    {
        Take take = take();

        if (take != null)
        {
            take.capture().readParticles(packet, take.tick());
        }
    }

    public static void onParticlePacketDone()
    {
        Take take = take();

        if (take != null)
        {
            take.capture().doneParticles();
        }
    }

    /** Whether the particle being spawned is of a fish that a rope of the take shows, so nothing else records it. */
    public static boolean isRopeParticle()
    {
        Take take = take();

        return take != null && take.capture().takesParticle();
    }

    /** Whether the particle being made comes from a packet of the server that the take keeps as an emitter, so nothing else records it. */
    public static boolean isRecordedPacket()
    {
        Take take = take();

        return take != null && take.capture().takesPacket();
    }

    /** Whether the particle being made is one an entity of the take makes with a status, which the take records, so nothing else does. */
    public static boolean takesStatusParticle(ParticleOptions effect, double x, double y, double z, double vx, double vy, double vz)
    {
        Entity entity = ParticleOrigin.statusOf();
        Take take = entity == null ? null : take();

        return take != null && take.capture().takesStatusParticle(entity, ParticleOrigin.statusCode(), effect, x, y, z, vx, vy, vz, take.tick(), take.film());
    }

    /** An emitter of the game was started on an entity: the take records it if the entity is one of its own. */
    public static void noteEmitter(Entity entity, ParticleOptions effect, int age)
    {
        Take take = take();

        if (take != null)
        {
            take.capture().noteEmitter(entity, effect, age, take.tick(), take.film());
        }
    }

    /** Whether the particle being made is one an emitter of the game makes for an entity the take records, so nothing else records it. */
    public static boolean isRecordedEmitter()
    {
        Entity entity = ParticleOrigin.emitterOf();
        Take take = entity == null ? null : take();

        return take != null && take.capture().takesSwirlsOf(entity);
    }

    /** Whether the particle being made is a swirl of potion that a rope of the take records, so nothing else records it. */
    public static boolean isRecordedSwirl()
    {
        Entity entity = ParticleOrigin.swirlsOf();
        Take take = entity == null ? null : take();

        return take != null && take.capture().takesSwirlsOf(entity);
    }

    /** The take that is running right now: its film, its tick, the capture that belongs to it and whether the server records the actions of the player. */
    private static Take take()
    {
        return take(false);
    }

    /** @param countdown whether a take that is still counting down is given too */
    private static Take take(boolean countdown)
    {
        Films films = BBSModClient.getFilms();
        Recorder recorder = films.getRecorder();

        if (recorder != null)
        {
            return recorder.hasNotStarted() && !countdown ? null : new Take(recorder.getMobCapture(), recorder.getProjectileCapture(), recorder.film, recorder.getTick(), true);
        }

        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
        UIFilmPanel panel = dashboard == null ? null : dashboard.getPanel(UIFilmPanel.class);

        if (panel == null || panel.getData() == null)
        {
            return null;
        }

        UIFilmController controller = panel.getController();

        if (controller.isRecording() && (countdown || controller.getRecordingCountdown() <= 0))
        {
            return new Take(films.getEditorMobCapture(), films.getEditorProjectileCapture(), panel.getData(), panel.getCursor(), false);
        }

        return null;
    }

    private record Take(MobCaptureRecorder capture, ProjectileCapture projectiles, Film film, int tick, boolean recordsActions)
    {}
}
