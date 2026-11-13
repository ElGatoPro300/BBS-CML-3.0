package mchorse.bbs_mod.ui.film.pov;

import mchorse.bbs_mod.film.replays.pov.actions.PovVisualClip;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.utils.keyframes.UIFilmKeyframes;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.function.Consumer;

/** Map the shared keyframe editor's source-local cursor to the replay timeline. */
public class UIPovVisualKeyframes extends UIFilmKeyframes
{
    private final PovVisualClip clip;

    public UIPovVisualKeyframes(PovVisualClip clip, IUIClipsDelegate editor, Consumer<Keyframe> callback)
    {
        super(editor, callback);
        this.clip = clip;
    }

    @Override
    public long getClipOffset()
    {
        return this.clip.tick.get() - (long) this.clip.sourceOffset.get();
    }
}
