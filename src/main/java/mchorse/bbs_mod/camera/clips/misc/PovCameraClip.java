package mchorse.bbs_mod.camera.clips.misc;

import mchorse.bbs_mod.camera.clips.modifiers.EntityClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.clips.Clips;

/** Native timeline source selection, shared by camera and first-person overlays. */
public class PovCameraClip extends EntityClip
{
    public final ValueBoolean hands = new ValueBoolean("hands", true);
    /** Draws the ropes of the source as the game draws its own lead in first person. */
    public final ValueBoolean ropes = new ValueBoolean("ropes", true);
    public final ValueBoolean hud = new ValueBoolean("hud", true);
    public final ValueBoolean actions = new ValueBoolean("actions", true);
    public final ValueBoolean crosshair = new ValueBoolean("crosshair", true);
    public final ValueBoolean headLook = new ValueBoolean("head_look", true);
    public final ValueBoolean hardcoreLook = new ValueBoolean("hardcore_look", false);
    public final ValueBoolean cameraShake = new ValueBoolean("camera_shake", true);
    public final ValueInt perspective = new ValueInt("perspective", 0, 0, 2);
    public final ValueFloat fov = new ValueFloat("fov", 70F, 1F, 179F);

    public static PovCameraClip active(Clips clips, float tick)
    {
        PovCameraClip selected = null;

        for (Clip candidate : clips.getClips((int) Math.floor(tick)))
        {
            if (candidate instanceof PovCameraClip pov && pov.enabled.get()
                && pov.envelope.factorEnabled(pov.duration.get(), tick - pov.tick.get()) > 0F
                && (selected == null || pov.layer.get() >= selected.layer.get()))
            {
                selected = pov;
            }
        }

        return selected;
    }

    public PovCameraClip()
    {
        this.add(this.hands);
        this.add(this.ropes);
        this.add(this.hud);
        this.add(this.actions);
        this.add(this.crosshair);
        this.add(this.headLook);
        this.add(this.hardcoreLook);
        this.add(this.cameraShake);
        this.add(this.perspective);
        this.add(this.fov);
    }

    @Override
    protected void applyClip(ClipContext context, Position position)
    {}

    @Override
    protected Clip create()
    {
        return new PovCameraClip();
    }
}
