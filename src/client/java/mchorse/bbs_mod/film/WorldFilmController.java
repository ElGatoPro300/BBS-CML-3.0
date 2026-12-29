package mchorse.bbs_mod.film;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.clips.CameraClipContext;
import mchorse.bbs_mod.camera.clips.misc.AudioClientClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.client.render.LevelRenderContexts;
import mchorse.bbs_mod.utils.clips.Clip;

import net.fabricmc.fabric.api.client.rendering.v1.level.AbstractLevelRenderContext;

import net.minecraft.client.Minecraft;

import java.util.List;
import java.util.Map;

public class WorldFilmController extends BaseFilmController
{
    protected CameraClipContext context;
    protected Position position = new Position();

    public int tick;
    public int duration;

    public WorldFilmController(Film film)
    {
        super(film);

        this.createEntities();

        this.duration = film.camera.calculateDuration();
        this.context = new CameraClipContext();
        this.context.clips = film.camera;
    }

    public CameraClipContext getContext()
    {
        return this.context;
    }

    @Override
    public Map<String, Integer> getActors()
    {
        return BBSModClient.getFilms().actors.get(this.film.getId());
    }

    @Override
    public int getTick()
    {
        return this.tick;
    }

    @Override
    public boolean hasFinished()
    {
        return this.tick >= this.duration;
    }

    @Override
    public void update()
    {
        if (!this.paused)
        {
            this.tick += 1;
        }

        super.update();
    }

    @Override
    public void render(AbstractLevelRenderContext context)
    {
        super.render(context);

        int tick = Math.max(this.tick, 0);
        List<Clip> clips = this.context.clips.getClips(tick);

        if (clips.isEmpty())
        {
            this.renderCameraPreview(context, tick);

            return;
        }

        this.context.clipData.clear();
        this.context.setup(tick, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));

        for (Clip clip : clips)
        {
            this.context.apply(clip, this.position);
        }

        this.context.currentLayer = 0;

        this.renderCameraPreview(context, tick);

        AudioClientClip.manageSounds(this.context);
    }

    protected boolean isCameraShown()
    {
        return BBSSettings.recordingCameraPreviewPlaying.get();
    }

    /** The camera of the film and the ones that come next, while the preview is on */
    private void renderCameraPreview(AbstractLevelRenderContext context, int tick)
    {
        if (this.isCameraShown())
        {
            Minecraft mc = Minecraft.getInstance();

            CameraPreviewTimeline.render(this.context.clips, tick, mc.getDeltaTracker().getGameTimeDeltaPartialTick(true), this.duration, this.position, mc.gameRenderer.mainCamera(), LevelRenderContexts.poseStack(context));
        }
    }

    @Override
    public void shutdown()
    {
        try
        {
            this.context.shutdown();
        }
        finally
        {
            super.shutdown();
        }
    }
}
