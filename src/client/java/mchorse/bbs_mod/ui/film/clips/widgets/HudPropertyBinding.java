package mchorse.bbs_mod.ui.film.clips.widgets;

import mchorse.bbs_mod.camera.clips.hud.HudOverlayClip;
import mchorse.bbs_mod.camera.clips.hud.HudProperty;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;

/** Content edits keep each selected HUD's animation mode and clip-local cursor. */
public final class HudPropertyBinding
{
    private HudPropertyBinding()
    {}

    public static <T> void write(IUIClipsDelegate editor, HudProperty<T> property, T value)
    {
        editor.editMultiple(property.value, target ->
        {
            HudProperty<T> entry = property(target);
            HudOverlayClip clip = owner(entry);
            if (clip.getAnimateContent().get())
            {
                entry.seed();
                entry.track.insert(editor.getCursor() - clip.tick.get(), entry.track.getFactory().copy(value));
            }
            else
            {
                target.set(entry.track.getFactory().copy(value));
            }
        });
    }

    public static void animate(IUIClipsDelegate editor, ValueBoolean mode, boolean enabled)
    {
        editor.editMultiple(mode, target ->
        {
            HudOverlayClip clip = owner(target);
            for (HudProperty<?> property : clip.getHudContent().properties())
            {
                if (enabled && !target.get())
                {
                    property.seed();
                }
                else if (!enabled && target.get())
                {
                    snapshot(property, editor.getCursor() - clip.tick.get());
                }
            }
            target.set(enabled);
        });
    }

    private static <T> void snapshot(HudProperty<T> property, float tick)
    {
        property.value.set(property.track.getFactory().copy(property.sample(tick, true)));
    }

    @SuppressWarnings("unchecked")
    private static <T> HudProperty<T> property(BaseValue value)
    {
        return (HudProperty<T>) value.getParent();
    }

    private static HudOverlayClip owner(BaseValue value)
    {
        while (value != null && !(value instanceof HudOverlayClip))
        {
            value = value.getParent();
        }
        return (HudOverlayClip) value;
    }
}
