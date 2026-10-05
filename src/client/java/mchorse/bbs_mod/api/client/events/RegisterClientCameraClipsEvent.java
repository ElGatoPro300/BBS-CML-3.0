package mchorse.bbs_mod.api.client.events;

import mchorse.bbs_mod.api.events.BaseRegisterClipsEvent;
import mchorse.bbs_mod.camera.clips.ClipFactoryData;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.factory.MapFactory;

/** Client clip registration after client implementations have replaced built-in common clips. */
public class RegisterClientCameraClipsEvent extends BaseRegisterClipsEvent
{
    public RegisterClientCameraClipsEvent(MapFactory<Clip, ClipFactoryData> factory)
    {
        super(factory);
    }
}
