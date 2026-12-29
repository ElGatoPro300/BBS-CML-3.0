package mchorse.bbs_mod.camera.controller;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.utils.clips.Clips;

import java.util.function.BooleanSupplier;

public class PlayCameraController extends CameraWorkCameraController
{
    private int ticks;
    private int duration;
    private final BooleanSupplier paused;

    /** @param paused whether the film stands still, and its camera with it */
    public PlayCameraController(Clips clips, BooleanSupplier paused)
    {
        super();

        this.paused = paused;
        this.setWork(clips);

        this.duration = clips.calculateDuration();
    }

    @Override
    public void setup(Camera camera, float transition)
    {
        boolean paused = this.paused.getAsBoolean();

        this.context.playing = !paused;
        this.apply(camera, this.ticks, paused ? 0F : transition);
    }

    @Override
    public void update()
    {
        super.update();

        if (this.paused.getAsBoolean())
        {
            return;
        }

        this.ticks += 1;

        if (this.ticks >= this.duration)
        {
            BBSModClient.getCameraController().remove(this);
        }
    }
}
