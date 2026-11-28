package mchorse.bbs_mod.ui.film.clips.widgets;

import mchorse.bbs_mod.camera.clips.misc.IImageOverlayClip;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.settings.values.base.BaseValueGroup;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.function.Consumer;

/** Binds overlay properties to their existing Value paths, animation mode and selection. */
public final class OverlayPropertyBinding
{
    private OverlayPropertyBinding()
    {}

    public static void writeDouble(IUIClipsDelegate editor, KeyframeChannel<Double> channel, ValueDouble uniform, double value)
    {
        write(editor, channel, uniform, value, target -> target.set(value));
    }

    public static <T, V extends BaseValue> void write(IUIClipsDelegate editor, KeyframeChannel<T> channel,
        V uniform, T value, Consumer<V> setter)
    {
        Clip source = owner(uniform);
        DataPath path = channel.getRelativePath(source);

        editor.editMultiple(uniform, target ->
        {
            Clip clip = owner(target);

            if (clip instanceof IImageOverlayClip placement)
            {
                placement.prepareLayoutEdit();
            }

            if (clip instanceof IImageOverlayClip overlay && overlay.getUseKeyframes().get())
            {
                float tick = editor.getCursor() - clip.tick.get();
                overlay.ensureChannelsSeeded(tick);
                @SuppressWarnings("unchecked")
                KeyframeChannel<T> track = (KeyframeChannel<T>) clip.getRecursively(path.getFrom(1));
                track.insert(tick, track.getFactory().copy(value));
            }
            else
            {
                setter.accept(target);

                if (clip instanceof IImageOverlayClip overlay && !overlay.getUniformSeeded().get())
                {
                    overlay.getUniformSeeded().set(true);
                }
            }
        });
    }

    public static void animate(IUIClipsDelegate editor, ValueBoolean mode, boolean enabled)
    {
        editor.editMultiple(mode, target ->
        {
            Clip clip = owner(target);

            if (clip instanceof IImageOverlayClip overlay)
            {
                overlay.prepareLayoutEdit();
                float tick = editor.getCursor() - clip.tick.get();

                /* Sample the old mode before switching, keeping the displayed transform unchanged. */
                if (!enabled && target.get())
                {
                    overlay.ensureUniformSeeded(tick);
                    snapshot(overlay, tick);
                }
                else if (enabled && !target.get())
                {
                    overlay.ensureChannelsSeeded(tick);
                }
            }
            target.set(enabled);
        });
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void snapshot(IImageOverlayClip overlay, float tick)
    {
        BaseValueGroup channels = (BaseValueGroup) overlay.getChannelX().getParent();

        for (BaseValue uniform : overlay.getUniform().getAll())
        {
            BaseValue value = channels.get(uniform.getId());

            if (uniform instanceof BaseValueBasic basic && value instanceof KeyframeChannel track && !track.isEmpty())
            {
                basic.set(track.getFactory().copy(track.interpolate(tick)));
            }
        }
        overlay.getUniformSeeded().set(true);
    }

    private static Clip owner(BaseValue value)
    {
        while (value != null && !(value instanceof Clip))
        {
            value = value.getParent();
        }

        return (Clip) value;
    }
}
