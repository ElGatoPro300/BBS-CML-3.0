package mchorse.bbs_mod.api.events;

import mchorse.bbs_mod.camera.clips.ClipFactoryData;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.factory.MapFactory;

public final class RegisterPovClipsEvent extends BaseRegisterClipsEvent
{
    public RegisterPovClipsEvent(MapFactory<Clip, ClipFactoryData> factory)
    {
        super(factory);
    }
}
