package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.Films;
import mchorse.bbs_mod.film.Recorder;
import mchorse.bbs_mod.film.capture.MobCaptureHooks;
import mchorse.bbs_mod.ui.film.controller.FilmEditorController;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.particle.Particle;
import net.minecraft.particle.ParticleEffect;

/** Resolve the existing recorder on demand; lifecycle/state remains owned by the take. */
public final class PovParticleCaptureHooks
{
    public static void record(ParticleEffect effect, Particle particle, double x, double y, double z, double vx, double vy, double vz)
    {
        if (!MinecraftClient.getInstance().isOnThread() || BBSModClient.getFilms() == null)
        {
            return;
        }
        Recorder recorder = BBSModClient.getFilms().getRecorder();
        PovCapture capture = recorder != null && !recorder.hasNotStarted() ? recorder.pov : null;
        if (capture == null && Films.getActiveEditor() instanceof FilmEditorController editor)
        {
            capture = editor.controller.recordingSession.getPovCapture();
        }
        /* What an entity of the take makes with a status is recorded on it */
        if (MobCaptureHooks.takesStatusParticle(effect, x, y, z, vx, vy, vz) || MobCaptureHooks.isRecordedEmitter())
        {
            return;
        }

        /* The fish of a recorded line is shown by the line, the swirls of a potion by their modifier, a packet of the server by its emitter */
        if (capture != null && !MobCaptureHooks.isRopeParticle() && !MobCaptureHooks.isRecordedSwirl() && !MobCaptureHooks.isRecordedPacket())
        {
            capture.queueParticle(effect, particle, x, y, z, vx, vy, vz);
        }
    }

    private PovParticleCaptureHooks()
    {}
}
