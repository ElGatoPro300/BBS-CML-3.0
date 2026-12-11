package mchorse.bbs_mod.film;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.audio.AudioRenderer;
import mchorse.bbs_mod.camera.clips.misc.AudioClip;
import mchorse.bbs_mod.camera.controller.ICameraController;
import mchorse.bbs_mod.camera.controller.PlayCameraController;
import mchorse.bbs_mod.camera.controller.RunnerCameraController;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.ItemUseRenderState;
import mchorse.bbs_mod.collab.coop.CoopSessionClient;
import mchorse.bbs_mod.collab.film.CollabRecordingSync;
import mchorse.bbs_mod.film.capture.MobCaptureRecorder;
import mchorse.bbs_mod.film.capture.MobCaptureSetup;
import mchorse.bbs_mod.film.capture.ProjectileCapture;
import mchorse.bbs_mod.film.capture.RopeCaptureWriter;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.morphing.Morph;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.utils.UIFilmUndoHandler;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.TimeUtilsClient;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.LightmapTextureManager;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

public class Films
{
    private List<BaseFilmController> controllers = new ArrayList<BaseFilmController>();
    private Recorder recorder;
    private final ReplayRecordingGuard recordingGuard = new ReplayRecordingGuard();
    private final MobCaptureRecorder editorMobCapture = new MobCaptureRecorder();
    private final ProjectileCapture editorProjectileCapture = new ProjectileCapture();

    /**
     * When set, video recording is stopped automatically when the film with this id finishes playback.
     * Used for the "play film and record" (Ctrl+F4) combo.
     */
    private String stopVideoRecordingWhenFilmFinishedId;

    public Map<String, Map<String, Integer>> actors = new HashMap<>();

    /* Static helpers */

    public static BaseFilmController getActiveEditor()
    {
        if (UIScreen.getCurrentMenu() instanceof UIDashboard dashboard
            && dashboard.getPanels().panel instanceof UIFilmPanel panel)
        {
            return panel.getController().editorController;
        }

        return null;
    }

    public static void playFilm(String filmId, boolean withCamera)
    {
        if (ClientNetwork.isIsBBSModOnServer())
        {
            ClientNetwork.sendToggleFilm(filmId, withCamera);
        }
        else
        {
            if (BBSModClient.getFilms().has(filmId))
            {
                stopFilm(filmId);
            }
            else
            {
                ContentType.FILMS.getRepository().load(filmId, (data) ->
                {
                    MinecraftClient.getInstance().execute(() -> playFilm((Film) data, withCamera));
                });
            }
        }
    }

    public static void playFilm(Film film, boolean withCamera)
    {
        FirstPersonFilmController filmController = new FirstPersonFilmController(film);

        if (withCamera && !film.hasFirstPerson())
        {
            PlayCameraController controller = new PlayCameraController(film.camera);

            controller.getContext().entities.putAll(filmController.getEntities());
            BBSModClient.getCameraController().add(controller);
        }

        BBSModClient.getFilms().add(filmController);
    }

    public static void pauseFilm(String filmId)
    {
        if (ClientNetwork.isIsBBSModOnServer())
        {
            ClientNetwork.sendPauseFilm(filmId);
        }
        else
        {
            if (BBSModClient.getFilms().has(filmId))
            {
                togglePauseFilm(filmId);
            }
        }
    }

    public static void togglePauseFilm(String filmId)
    {
        BaseFilmController controller = BBSModClient.getFilms().getController(filmId);

        if (controller != null)
        {
            controller.togglePause();
        }
    }

    public static void stopFilm(String filmId)
    {
        Film film = BBSModClient.getFilms().remove(filmId);
        ICameraController current = BBSModClient.getCameraController().getCurrent();

        if (film != null && current instanceof PlayCameraController play)
        {
            if (play.getContext().clips == film.camera)
            {
                if (BBSModClient.getCameraController().remove(play) instanceof RunnerCameraController controller)
                {
                    controller.getContext().shutdown();
                }
            }
        }
    }

    /* Instance API */

    public BaseFilmController getController(String filmId)
    {
        for (BaseFilmController controller : this.controllers)
        {
            if (controller.film.getId().equals(filmId))
            {
                return controller;
            }
        }

        return null;
    }

    /**
     * Every film playing right now, in the order they were started.
     */
    public List<BaseFilmController> getControllers()
    {
        return Collections.unmodifiableList(this.controllers);
    }

    /** The capture of the mobs of a take made from the film editor. */
    public MobCaptureRecorder getEditorMobCapture()
    {
        return this.editorMobCapture;
    }

    public ProjectileCapture getEditorProjectileCapture()
    {
        return this.editorProjectileCapture;
    }

    public Recorder getRecorder()
    {
        return this.recorder;
    }

    public void startRecording(Film film, int replayId, int tick)
    {
        this.startRecording(film, replayId, tick, null);
    }

    public boolean startRecording(Film film, int replayId, int tick, Runnable returnToEditor)
    {
        Replay replay = film == null ? null : CollectionUtils.getSafe(film.replays.getList(), replayId);

        if (this.recorder != null || !this.canRecord(film, replay) || MinecraftClient.getInstance().player == null)
        {
            return false;
        }

        Morph morph = Morph.getMorph(MinecraftClient.getInstance().player);

        this.recorder = new Recorder(film, morph == null ? null : morph.getForm(), replayId, tick, returnToEditor);

        /* The whole take is one undo step */
        UIFilmUndoHandler undo = undoHandlerOf(film);

        if (undo != null)
        {
            undo.beginTake(film);
        }

        /* What the mob capture overlay picked is captured at the start of the take */
        MobCaptureSetup setup = MobCaptureSetup.pending;

        if (setup != null)
        {
            this.recorder.getMobCapture().bulkCapture(film, tick, setup);
            MobCaptureSetup.pending = null;
        }
        CollabRecordingSync.beginSession(film);

        if (ClientNetwork.isIsBBSModOnServer())
        {
            /* A take of a room only sends the tracks of the player: its casts and orbs stay as they are */
            boolean alone = !CoopSessionClient.isCoopTakeActive();
            boolean ropes = alone && this.recorder.getMobCapture().recordsRopes();
            boolean orbs = alone && this.recorder.getMobCapture().recordsOrbs();

            ClientNetwork.sendActionRecording(film.getId(), replayId, this.recorder.getTick(), this.recorder.countdown, true, ropes, orbs);
        }

        if (replay != null)
        {
            ClientNetwork.sendPlayerForm(RopeCaptureWriter.withoutKeyedRopes(replay.form.get(), replay.modifierKeyframes));
        }

        return true;
    }

    public Recorder stopRecording()
    {
        Recorder recorder = this.recorder;

        this.recorder = null;

        if (recorder != null)
        {
            if (recorder.hasNotStarted() || !ClientNetwork.isIsBBSModOnServer())
            {
                CollabRecordingSync.cancelSession();
            }

            for (KeyframeChannel<?> channel : recorder.keyframes.getChannels())
            {
                channel.simplify();
            }

            if (ClientNetwork.isIsBBSModOnServer())
            {
                ClientNetwork.sendActionRecording(recorder.film.getId(), recorder.exception, recorder.initialTick, 0, false, false, false);
            }

            recorder.getMobCapture().finish(recorder.film);
            recorder.getProjectileCapture().clear();
            recorder.shutdown();

            /* The take is merged into its replay right after this returns: the step of the history closes on the next turn of the game, with the merge in it */
            UIFilmUndoHandler undo = undoHandlerOf(recorder.film);

            if (undo != null)
            {
                MinecraftClient.getInstance().send(() -> undo.endTake(recorder.film));
            }
        }

        return recorder;
    }

    /** The undo history of the film when it is the one that the editor has open, else null. */
    private static UIFilmUndoHandler undoHandlerOf(Film film)
    {
        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
        UIFilmPanel panel = dashboard == null ? null : dashboard.getPanel(UIFilmPanel.class);

        return panel != null && panel.getData() == film ? panel.getUndoHandler() : null;
    }

    public boolean canRecord(Film film, Replay replay)
    {
        return this.recordingGuard.canRecord(film, replay);
    }

    public void updateRecordingNotices()
    {
        this.recordingGuard.update();
    }

    public void add(BaseFilmController controller)
    {
        this.controllers.add(controller);
    }

    public boolean has(String filmId)
    {
        for (BaseFilmController controller : this.controllers)
        {
            if (controller.film.getId().equals(filmId))
            {
                return true;
            }
        }

        return false;
    }

    public Film remove(String id)
    {
        Iterator<BaseFilmController> it = this.controllers.iterator();

        while (it.hasNext())
        {
            BaseFilmController next = it.next();

            if (next.film.getId().equals(id))
            {
                next.shutdown();
                it.remove();
                ItemUseRenderState.releaseLocalPlayerUse();

                return next.film;
            }
        }

        return null;
    }

    public void updateActors(String filmId, Map<String, Integer> actors)
    {
        this.actors.put(filmId, actors);
    }

    public void startRenderFrame(float transition)
    {
        if (this.recorder != null)
        {
            this.recorder.startRenderFrame(transition);
        }

        for (BaseFilmController controller : this.controllers)
        {
            controller.startRenderFrame(transition);
        }
    }

    public void update()
    {
        this.controllers.removeIf((film) ->
        {
            film.update();

            if (film.hasFinished())
            {
                if (this.stopVideoRecordingWhenFilmFinishedId != null
                    && film.film.getId().equals(this.stopVideoRecordingWhenFilmFinishedId))
                {
                    if (BBSModClient.getVideoRecorder().isRecording())
                    {
                        BBSModClient.getVideoRecorder().stopRecording();
                        BBSRendering.setCustomSize(false, 0, 0);
                    }

                    this.stopVideoRecordingWhenFilmFinishedId = null;
                }

                film.shutdown();
                ItemUseRenderState.releaseLocalPlayerUse();
            }

            return film.hasFinished();
        });

        if (this.recorder != null)
        {
            this.recorder.update();
        }
    }

    public void updatePausedRecording()
    {
        if (this.recorder != null)
        {
            this.recorder.updatePausedPov();
        }
    }

    public void updateEndWorld()
    {
        boolean wasDriving = ItemUseRenderState.isDrivingLocalPlayerUse();

        ItemUseRenderState.beginEndWorldUpdate();

        for (BaseFilmController controller : this.controllers)
        {
            controller.updateEndWorld();
        }

        if (wasDriving && !ItemUseRenderState.isDrivingLocalPlayerUse())
        {
            ItemUseRenderState.releaseLocalPlayerUse();
        }
    }

    public void render(WorldRenderContext context)
    {
        RenderSystem.enableDepthTest();

        for (BaseFilmController controller : this.controllers)
        {
            controller.render(context);
        }

        if (this.recorder != null)
        {
            this.recorder.render(context);
        }

        RenderSystem.disableDepthTest();
    }

    public void renderPovParticles(LightmapTextureManager lightmap, Camera camera, float transition)
    {
        for (BaseFilmController controller : this.controllers)
        {
            controller.renderPovParticles(lightmap, camera, transition);
        }
        BaseFilmController editor = getActiveEditor();
        if (editor != null && !this.controllers.contains(editor))
        {
            editor.renderPovParticles(lightmap, camera, transition);
        }
        if (this.recorder != null && !this.controllers.contains(this.recorder))
        {
            this.recorder.renderPovParticles(lightmap, camera, transition);
        }
    }

    public void renderHud(Batcher2D batcher2D, float tickDelta)
    {
        this.recordingGuard.render(batcher2D, MinecraftClient.getInstance().getWindow().getScaledWidth(), tickDelta);
        Recorder recorder = BBSModClient.getFilms().getRecorder();

        if (recorder != null && BBSSettings.recordingOverlays.get())
        {
            String label = recorder.hasNotStarted() ?
                TimeUtilsClient.formatTime(recorder.countdown) :
                UIKeys.FILM_RECORDING.format(TimeUtilsClient.formatTime(recorder.getTick())).get();
            int x = 5;
            int y = 5;
            int w = batcher2D.getFont().getWidth(label);

            batcher2D.box(x, y, x + 18 + w + 3, y + 16, Colors.A50);
            batcher2D.icon(Icons.SPHERE, Colors.RED | Colors.A100, x, y);
            batcher2D.textShadow(label, x + 18, y + 4);

            /* Render audio waveform (uses preview visibility setting) */
            if (BBSSettings.audioWaveformVisibleInPreview.get())
            {
                List<AudioClip> audioClips = new ArrayList<>();

                for (Clip clip : recorder.film.camera.get())
                {
                    if (clip instanceof AudioClip)
                    {
                        audioClips.add((AudioClip) clip);
                    }
                }

                int sw = MinecraftClient.getInstance().getWindow().getScaledWidth();
                int sh = MinecraftClient.getInstance().getWindow().getScaledHeight();
                w = (int) (sw * BBSSettings.audioWaveformWidth.get());
                x = sw / 2 - w / 2;
                y = sh / 2 + 100;

                int barH = BBSSettings.audioWaveformHeight.get();
                float playTick = recorder.getTick() + tickDelta;

                if (BBSSettings.audioWaveformPreviewCombined.get())
                {
                    AudioRenderer.renderPreviewCombined(batcher2D, audioClips, playTick, x, y, w, barH, sw, sh);
                }
                else
                {
                    AudioRenderer.renderAll(batcher2D, audioClips, playTick, x, y, w, barH, sw, sh);
                }
            }
        }
    }

    public void reset()
    {
        this.recordingGuard.reset();
        controllers.clear();

        recorder = null;
        stopVideoRecordingWhenFilmFinishedId = null;
    }

    /**
     * Schedule video recording to stop when the given film finishes playback.
     * Used when starting both film and video recording via Ctrl+F4.
     */
    public void setStopVideoRecordingWhenFilmFinished(String filmId)
    {
        this.stopVideoRecordingWhenFilmFinishedId = filmId;
    }

    public void clearStopVideoRecordingWhenFilmFinished()
    {
        this.stopVideoRecordingWhenFilmFinishedId = null;
    }
}
