package mchorse.bbs_mod.ui.film.pov;

import mchorse.bbs_mod.camera.clips.hud.HotbarProperty;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.List;

/** Localized native timeline sheets; no standalone keyframe editor or layout engine. */
public final class PovTimelineSheets
{
    private static void add(List<UIKeyframeSheet> sheets, KeyframeChannel<?> channel, IKey label)
    {
        add(sheets, channel, label, null);
    }

    private static void add(List<UIKeyframeSheet> sheets, KeyframeChannel<?> channel, IKey label, BaseValueBasic<?> property)
    {
        sheets.add(new UIKeyframeSheet("pov/" + channel.getPath(), label, 0x4CEDFC, false, channel, property));
    }

    public static void add(Replay replay, List<UIKeyframeSheet> sheets)
    {
        add(sheets, replay.pov.camera.hurtTime, UIKeys.POV.get("hurt_time"));
        add(sheets, replay.pov.camera.maxHurtTime, UIKeys.POV.get("max_hurt_time"));
        add(sheets, replay.pov.camera.damageYaw, UIKeys.POV.get("damage_direction"));
        add(sheets, replay.pov.camera.deathTime, UIKeys.POV.get("death_time"));
        add(sheets, replay.pov.hand.visible, UIKeys.CAMERA_PANELS_ENABLED);
        add(sheets, replay.pov.hand.rightSwingProgress, UIKeys.POV.get("right_swing"));
        add(sheets, replay.pov.hand.leftSwingProgress, UIKeys.POV.get("left_swing"));
        add(sheets, replay.pov.hand.mainEquipProgress, UIKeys.POV.get("main_equip"));
        add(sheets, replay.pov.hand.offEquipProgress, UIKeys.POV.get("off_equip"));
        add(sheets, replay.pov.hand.mainItem, UIKeys.ACTIONS_ITEM_MAIN_HAND);
        add(sheets, replay.pov.hand.offItem, UIKeys.HOTBAR.get("offhand"));
        add(sheets, replay.pov.hand.cameraOffset, UIKeys.CAMERA_PANELS_OFFSET);
        Form source = replay.pov.hand.baseForm.get();
        source = source == null ? replay.form.get() : source;

        if (source instanceof ModelForm model)
        {
            add(sheets, replay.pov.hand.pose, UIKeys.FILM_GIZMO_POSE, model.pose);
            add(sheets, replay.pov.hand.texture, UIKeys.CAMERA_PANELS_IMAGE_TEXTURE, model.texture);
            add(sheets, replay.pov.hand.color, UIKeys.CAMERA_PANELS_IMAGE_COLOR, model.color);
        }

        add(sheets, replay.pov.hud.visible, UIKeys.HOTBAR.get("recorded_hud"));
        add(sheets, replay.pov.hud.crosshair, UIKeys.POV_CROSSHAIR);

        for (HotbarProperty<?> property : replay.pov.hud.content.properties())
        {
            add(sheets, property.track, UIKeys.HOTBAR.get(property.getId()));
        }

        for (KeyframeChannel<Double> channel : replay.pov.hud.surface.channels())
        {
            add(sheets, channel, UIKeys.HOTBAR.get(channel.getId()));
        }
    }

    private PovTimelineSheets()
    {}
}
