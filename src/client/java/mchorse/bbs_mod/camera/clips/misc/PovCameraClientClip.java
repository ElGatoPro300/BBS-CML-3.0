package mchorse.bbs_mod.camera.clips.misc;

import mchorse.bbs_mod.camera.clips.CameraClipContext;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.pov.PovCameraRig;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;

public final class PovCameraClientClip extends PovCameraClip
{
    @Override
    protected void applyClip(ClipContext context, Position position)
    {
        if (!(context instanceof CameraClipContext camera) || !this.headLook.get()
            || context.clips == null || !(context.clips.getParent() instanceof Film film))
        {
            return;
        }

        PovPlaybackFrame frame = PovPlaybackFrame.fromContext(camera, film);

        if (frame != null && frame.clip() == this)
        {
            PovCameraRig.apply(position, frame, camera.entities, context.transition, this.perspective.get(),
                this.offset.get().x, this.offset.get().y, this.offset.get().z, this.fov.get());
        }
    }

    @Override
    protected Clip create()
    {
        return new PovCameraClientClip();
    }
}
