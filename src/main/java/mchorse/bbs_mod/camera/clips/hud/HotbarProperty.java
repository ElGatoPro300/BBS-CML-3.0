package mchorse.bbs_mod.camera.clips.hud;

import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;

/** A uniform value and its independently retained animation. */
public final class HotbarProperty<T> extends HudProperty<T>
{
    public final String category;
    public final double maximum;
    public final boolean integer;

    public HotbarProperty(String id, String category, BaseValueBasic<T> value, IKeyframeFactory<T> factory, double maximum, boolean integer)
    {
        super(id, value, factory, id.equals("selected_slot") || id.equals("heart_type"));
        this.category = category;
        this.maximum = maximum;
        this.integer = integer;
    }
}
