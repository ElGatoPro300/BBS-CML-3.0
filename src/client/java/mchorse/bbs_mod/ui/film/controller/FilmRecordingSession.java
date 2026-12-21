package mchorse.bbs_mod.ui.film.controller;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.clips.misc.PovCameraClip;
import mchorse.bbs_mod.camera.controller.RunnerCameraController;
import mchorse.bbs_mod.camera.utils.TimeUtils;
import mchorse.bbs_mod.collab.film.CollabFilmSnapshotClient;
import mchorse.bbs_mod.collab.film.CollabRecordingSync;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.Films;
import mchorse.bbs_mod.film.capture.MobCaptureSetup;
import mchorse.bbs_mod.film.pov.PovCapture;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.replays.UIRecordOverlayPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.TimeUtilsClient;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientLevel;

import org.joml.Vector2i;

import java.util.Arrays;
import java.util.List;

/**
 * In-editor actor recording session: start/stop, countdown, groups, and record HUD badge.
 *
 * <p>Single-frame insert stays on {@link UIFilmController#insertFrame()}.</p>
 */
public class FilmRecordingSession
{
    public interface Host
    {
        UIContext uiContext();

        UIFilmPanel panel();

        FilmActorControl actorControl();

        int getTick();

        Replay getReplay();
    }

    private final Host host;

    private int recordingTick;
    private boolean recording;
    private int recordingCountdown;
    private List<String> recordingGroups;
    private BaseType recordingOld;
    private boolean keyframesPrepared;
    private PovCapture povCapture;
    /** The age offset of the player when the take started. */
    private int playerAgeOffset;

    public FilmRecordingSession(Host host)
    {
        this.host = host;
    }

    public boolean isRecording()
    {
        return this.recording;
    }

    public int getRecordingCountdown()
    {
        return this.recordingCountdown;
    }

    public PovCapture getPovCapture()
    {
        return this.recording && this.recordingCountdown <= 0 ? this.povCapture : null;
    }

    public List<String> getRecordingGroups()
    {
        return this.recordingGroups;
    }

    public void startPovClipTake(PovCameraClip clip)
    {
        UIFilmPanel panel = this.host.panel();
        Film film = panel.getData();
        int index = clip.selector.get();
        Replay replay = film == null ? null : CollectionUtils.getSafe(film.replays.getList(), index);
        Films films = BBSModClient.getFilms();
        Minecraft client = Minecraft.getInstance();
        ClientLevel world = client.level;

        if (this.recording || films.getRecorder() != null || world == null || client.player == null
            || !films.canRecord(film, replay) || !(UIScreen.getCurrentMenu() instanceof UIDashboard dashboard))
        {
            return;
        }

        int start = clip.tick.get();
        int cameraIndex = film.camera.getIndex(clip);
        int cursor = panel.getCursor();
        int tick = cursor >= start && cursor - start < clip.duration.get() ? cursor : start;

        if (panel.isRunning())
        {
            panel.togglePlayback();
        }

        client.gui.setScreen(null);
        Runnable restore = () ->
        {
            if (client.level != world || client.player == null || panel.getData() != film)
            {
                return;
            }

            if (client.gui.screen() instanceof AbstractContainerScreen<?> handled)
            {
                handled.onClose();
            }

            if (UIScreen.getCurrentMenu() != dashboard)
            {
                CollabFilmSnapshotClient.markReenterSkip(film.getId());
                UIScreen.open(dashboard);
            }

            panel.getController().setPov(UIFilmController.CAMERA_MODE_CAMERA);
            panel.setCursor(tick);
            int liveIndex = film.camera.getIndex(clip);
            Clip current = CollectionUtils.getSafe(film.camera.get(), liveIndex >= 0 ? liveIndex : cameraIndex);

            if (current == clip || current instanceof PovCameraClip pov && pov.tick.get() == start && pov.selector.get() == index)
            {
                Replay currentReplay = CollectionUtils.getSafe(film.replays.getList(), ((PovCameraClip) current).selector.get());

                if (currentReplay != null)
                {
                    panel.replayEditor.setReplay(currentReplay);
                }

                panel.cameraEditor.pickClip(current);
            }
        };

        if (!films.startRecording(film, index, tick, restore))
        {
            restore.run();
        }
    }

    public void pickRecording()
    {
        if (this.recording)
        {
            this.stopRecording();

            return;
        }

        if (!BBSModClient.getFilms().canRecord(this.host.panel().getData(), this.host.getReplay()))
        {
            return;
        }

        this.host.actorControl().toggleMousePointer(false);

        this.openRecordOverlay(false);
    }

    /** @param mobToMorph whether the option to pick the nearby mobs starts on (when the mobs window was closed without starting) */
    private void openRecordOverlay(boolean mobToMorph)
    {
        UIRecordOverlayPanel panel = new UIRecordOverlayPanel(
            UIKeys.FILM_CONTROLLER_RECORD_TITLE,
            UIKeys.FILM_CONTROLLER_RECORD_DESCRIPTION,
            this::startRecording,
            true
        );

        panel.onMobCaptureCancel(() -> this.openRecordOverlay(true));
        panel.setMobToMorph(mobToMorph);

        UIIcon icon = new UIIcon(Icons.UPLOAD, (b) -> panel.submit(Arrays.asList("outside")));

        icon.tooltip(UIKeys.FILM_GROUPS_OUTSIDE);
        panel.bar.add(icon);
        panel.keys().register(Keys.RECORDING_GROUP_OUTSIDE, icon::clickItself);

        UIOverlay.addOverlay(this.host.uiContext(), panel);
    }

    public void startRecording(List<String> groups)
    {
        Film film = this.host.panel().getData();
        Replay replay = this.host.getReplay();

        if (!BBSModClient.getFilms().canRecord(film, replay))
        {
            return;
        }

        if (groups != null && groups.contains("outside"))
        {
            Minecraft.getInstance().gui.setScreen(null);

            int index = CollectionUtils.getIndex(film.replays.getList(), replay);

            if (index >= 0)
            {
                BBSModClient.getFilms().startRecording(film, index, this.host.panel().getCursor());
            }

            return;
        }

        this.recordingTick = this.host.getTick();

        /* The whole take is one undo step */
        if (this.host.panel().getUndoHandler() != null)
        {
            this.host.panel().getUndoHandler().beginTake(film);
        }

        /* What the mob capture overlay picked is captured at the start of the take */
        MobCaptureSetup setup = MobCaptureSetup.pending;

        if (setup != null)
        {
            BBSModClient.getFilms().getEditorMobCapture().bulkCapture(this.host.panel().getData(), this.recordingTick, setup);
            MobCaptureSetup.pending = null;
        }
        this.recording = true;
        this.recordingCountdown = Math.max(0, TimeUtils.toTick(BBSSettings.recordingCountdown.get()));
        this.recordingGroups = groups;
        CollabRecordingSync.beginSession(film);

        this.recordingOld = this.host.getReplay().keyframes.toData();
        this.povCapture = new PovCapture(replay);
        this.playerAgeOffset = Minecraft.getInstance().player == null ? 0 : Minecraft.getInstance().player.tickCount - this.recordingTick;
        this.keyframesPrepared = false;

        FilmActorControl actorControl = this.host.actorControl();

        if (groups != null)
        {
            if (groups.contains(ReplayKeyframes.GROUP_LEFT_STICK))
            {
                actorControl.setMouseMode(1);
            }
            else if (groups.contains(ReplayKeyframes.GROUP_RIGHT_STICK))
            {
                actorControl.setMouseMode(2);
            }
            else if (groups.contains(ReplayKeyframes.GROUP_TRIGGERS))
            {
                actorControl.setMouseMode(3);
            }
            else if (groups.contains(ReplayKeyframes.GROUP_EXTRA1))
            {
                actorControl.setMouseMode(4);
            }
            else if (groups.contains(ReplayKeyframes.GROUP_EXTRA2))
            {
                actorControl.setMouseMode(5);
            }
            else
            {
                actorControl.setMouseMode(0);
            }
        }

        if (!actorControl.isControlling())
        {
            actorControl.toggleControl();
        }

        actorControl.toggleMousePointer(actorControl.isControlling());
    }

    public void stopRecording()
    {
        if (!this.recording)
        {
            return;
        }

        try
        {
            this.finishTake();
        }
        finally
        {
            UIFilmPanel panel = this.host.panel();

            if (panel.getUndoHandler() != null)
            {
                panel.getUndoHandler().endTake(panel.getData());
            }
        }
    }

    private void finishTake()
    {

        List<String> recordedGroups = this.recordingGroups;

        this.recording = false;
        this.recordingGroups = null;
        this.keyframesPrepared = false;

        FilmActorControl actorControl = this.host.actorControl();
        UIFilmPanel panel = this.host.panel();

        if (actorControl.isControlling())
        {
            actorControl.toggleControl();
        }

        BBSModClient.getFilms().getEditorMobCapture().finish(panel.getData());
        BBSModClient.getFilms().getEditorProjectileCapture().clear();

        panel.setCursor(this.recordingTick);

        if (panel.getRunner().isRunning())
        {
            panel.togglePlayback();
        }

        if (this.recordingCountdown > 0)
        {
            this.povCapture = null;
            CollabRecordingSync.cancelSession();

            return;
        }

        Replay replay = this.host.getReplay();

        if (replay != null && this.recordingOld != null)
        {
            for (KeyframeChannel<?> channel : replay.keyframes.getChannels())
            {
                channel.simplify();
            }

            /* After simplify: plant position holds one tick before the first new
             * keyframe when it differs from the timeline before the take */
            replay.keyframes.sealPositionRecordingCut(this.recordingTick, this.recordingOld, recordedGroups);

            BaseType newData = replay.keyframes.toData();

            replay.keyframes.fromData(this.recordingOld);
            BaseValue.edit(replay, target ->
            {
                replay.keyframes.fromData(newData);

                if (replay.keyframes.ageOffset.isEmpty())
                {
                    replay.keyframes.ageOffset.insert(this.recordingTick, this.playerAgeOffset);
                }

                if (this.povCapture != null)
                {
                    this.povCapture.merge(replay);
                }
            });

            CollabRecordingSync.finishSession(panel.getData(), replay, BBSModClient.getFilms().getEditorMobCapture().takeFinishedReplays());

            this.recordingOld = null;
            this.povCapture = null;
        }
        else
        {
            CollabRecordingSync.cancelSession();
        }

        actorControl.setMouseMode(ClientNetwork.isIsBBSModOnServer() ? 0 : 1);
    }

    public void update(RunnerCameraController runner)
    {
        if (!this.recording)
        {
            return;
        }

        UIFilmPanel panel = this.host.panel();

        if (this.recordingCountdown > 0)
        {
            this.recordingCountdown -= 1;

            if (this.recordingCountdown <= 0)
            {
                this.prepareKeyframes();
                panel.togglePlayback();
            }
        }

        if (this.recordingCountdown <= 0)
        {
            this.prepareKeyframes();
            BBSModClient.getFilms().getEditorMobCapture().recordTick(panel.getData(), panel.getCursor());
            BBSModClient.getFilms().getEditorMobCapture().recordPlayerMount(panel.getData(), panel.getCursor(), panel.getData().replays.getList().indexOf(this.host.getReplay()));
            BBSModClient.getFilms().getEditorMobCapture().recordRopes(panel.getData(), panel.getCursor(), panel.getData().replays.getList().indexOf(this.host.getReplay()));
            BBSModClient.getFilms().getEditorMobCapture().recordParticleEffects(panel.getData(), panel.getCursor(), panel.getData().replays.getList().indexOf(this.host.getReplay()));
            BBSModClient.getFilms().getEditorProjectileCapture().recordTick(panel.getData(), panel.getCursor(), BBSModClient.getFilms().getEditorMobCapture(), BBSModClient.getFilms().actors.get(panel.getData().getId()));

            if (this.povCapture != null)
            {
                this.povCapture.capture(panel.getCursor());
            }

            boolean stopped = !runner.isRunning();

            if (BBSSettings.editorLoop.get())
            {
                Vector2i loop = panel.getLoopingRange();
                int min = loop.x;
                int max = loop.y;
                int ticks = panel.getCursor();

                if (min >= 0 && max >= 0 && min < max && (ticks >= max - 1 || ticks < min) || stopped)
                {
                    this.stopRecording();
                }
            }
            else if (stopped)
            {
                this.stopRecording();
            }
        }
    }

    /**
     * Freeze the existing pose at the capture start and clear the keyframes from that
     * tick, once per take, so the new take does not lerp into the previous one.
     */
    private void prepareKeyframes()
    {
        Replay replay = this.host.getReplay();

        if (this.keyframesPrepared || replay == null)
        {
            return;
        }

        this.keyframesPrepared = true;

        replay.keyframes.bridgeRecordingFrom(this.recordingTick, this.recordingGroups);
    }

    /**
     * Recording badge while controlling (stick guides stay on {@link FilmActorControl}).
     */
    public void renderRecordingBadge(UIContext context, Area area)
    {
        if (!this.host.actorControl().isControlling() || !this.recording)
        {
            return;
        }

        int x = area.x + 5 + 16;
        int y = area.y + 5;

        context.batcher.icon(Icons.SPHERE, Colors.RED | Colors.A100, x, y, 1F, 0F);

        if (this.recordingCountdown <= 0)
        {
            context.batcher.textCard(TimeUtilsClient.formatTime(this.host.getTick()), x + 3, y + 4, Colors.WHITE, Colors.A50);
        }
        else
        {
            context.batcher.textCard(TimeUtilsClient.formatTime(this.recordingCountdown), x + 3, y + 4, Colors.WHITE, Colors.A50);
        }
    }
}
