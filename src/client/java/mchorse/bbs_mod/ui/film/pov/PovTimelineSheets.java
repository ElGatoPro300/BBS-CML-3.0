package mchorse.bbs_mod.ui.film.pov;

import mchorse.bbs_mod.camera.clips.hud.HotbarProperty;
import mchorse.bbs_mod.camera.clips.hud.HudProperty;
import mchorse.bbs_mod.client.hud.BossBarTracks;
import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.film.replays.PerLimbService;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.pov.PovOverlayTracks;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor.ReplayCategory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.List;

/** Localized native timeline sheets; no standalone keyframe editor or layout engine. */
public final class PovTimelineSheets
{
    private static boolean below(BaseValue value, BaseValue group)
    {
        while (value != null)
        {
            if (value == group)
            {
                return true;
            }
            value = value.getParent();
        }
        return false;
    }

    public static void add(Replay replay, List<UIKeyframeSheet> sheets, ReplayCategory category)
    {
        Form form = replay.pov.hand.baseForm.get();
        form = form == null ? replay.form.get() : form;
        for (String path : FormUtils.collectPropertyPaths(form))
        {
            if (path.matches("\\d+/.*"))
            {
                replay.pov.hand.bodyPartTracks.getOrCreate(form, path);
            }
        }
        List<UIKeyframeSheet> all = new ArrayList<>();
        add(replay, all);
        for (UIKeyframeSheet sheet : all)
        {
            boolean include = switch (category)
            {
                case POV_HAND -> below(sheet.channel, replay.pov.hand) && !below(sheet.channel, replay.pov.hand.bodyPartTracks);
                case POV_HUD -> below(sheet.channel, replay.pov.hud);
                case POV_BODY_PARTS -> below(sheet.channel, replay.pov.hand.bodyPartTracks);
                case POV_ACTIONS -> below(sheet.channel, replay.pov.camera) || below(sheet.channel, replay.pov.overlays);
                default -> true;
            };
            if (include)
            {
                sheets.add(sheet);
            }
        }
    }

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
        properties(replay.pov.hand.poseTracks, source, sheets);
        properties(replay.pov.hand.bodyPartTracks, source, sheets);

        add(sheets, replay.pov.hud.visible, UIKeys.HOTBAR.get("recorded_hud"));
        add(sheets, replay.pov.hud.crosshair, UIKeys.POV_CROSSHAIR);
        add(sheets, replay.pov.hud.heartFlash, UIKeys.POV.get("heart_flash"));
        add(sheets, replay.pov.hud.absorptionFlash, UIKeys.POV.get("absorption_flash"));
        add(sheets, replay.pov.hud.inventoryVisible, UIKeys.ACTIONS_INVENTORY);
        add(sheets, replay.pov.hud.cursorVisible, UIKeys.POV.get("cursor"));
        add(sheets, replay.pov.hud.cursorItem, UIKeys.POV.get("cursor_item"));
        add(sheets, replay.pov.hud.cursorX, UIKeys.POV.get("cursor_x"));
        add(sheets, replay.pov.hud.cursorY, UIKeys.POV.get("cursor_y"));
        add(sheets, replay.pov.hud.cursorTexture, UIKeys.POV.get("cursor_texture"));
        add(sheets, replay.pov.hud.cursorCrop, UIKeys.POV.get("cursor_crop"));
        add(sheets, replay.pov.hud.cursorScale, UIKeys.POV.get("cursor_scale"));
        add(sheets, replay.pov.hud.layout, UIKeys.FILM_GIZMO_TRANSFORM);
        add(sheets, replay.pov.hud.slotsLayout, UIKeys.HOTBAR.get("show_hotbar"));
        add(sheets, replay.pov.hud.heartsLayout, UIKeys.HOTBAR.get("health"));
        add(sheets, replay.pov.hud.foodLayout, UIKeys.HOTBAR.get("hunger"));
        add(sheets, replay.pov.hud.experienceLayout, UIKeys.HOTBAR.get("experience"));
        add(sheets, replay.pov.hud.cursorLayout, UIKeys.POV.get("cursor"));

        for (int i = 0; i < replay.pov.hud.inventory.size(); i++)
        {
            add(sheets, replay.pov.hud.inventory.get(i), UIKeys.POV.get("inventory_slot").format(i + 1));
        }

        for (HotbarProperty<?> property : replay.pov.hud.content.properties())
        {
            add(sheets, property.track, UIKeys.HOTBAR.get(property.getId()));
        }

        for (KeyframeChannel<Double> channel : replay.pov.hud.surface.channels())
        {
            add(sheets, channel, UIKeys.HOTBAR.get(channel.getId()));
        }

        for (KeyframeChannel<Double> channel : replay.pov.hud.inventorySurface.channels())
        {
            add(sheets, channel, UIKeys.HOTBAR.get(channel.getId()));
        }
        overlays(replay.pov.overlays, sheets);
    }

    private static void properties(FormProperties properties, Form form, List<UIKeyframeSheet> sheets)
    {
        if (form == null)
        {
            return;
        }
        for (BaseValue value : properties.getAll())
        {
            if (value instanceof KeyframeChannel<?> channel)
            {
                PerLimbService.PoseBonePath bone = PerLimbService.parsePoseBonePath(channel.getId());
                add(sheets, channel, IKey.constant(channel.getId()),
                    FormUtils.getProperty(form, bone == null ? channel.getId() : bone.propertyKey()));
            }
        }
    }

    private static void overlays(PovOverlayTracks tracks, List<UIKeyframeSheet> sheets)
    {
        for (PovOverlayTracks.Effect effect : tracks.effects.getList())
        {
            for (KeyframeChannel<?> channel : List.of(effect.visible, effect.duration, effect.amplifier, effect.ambient, effect.icon))
            {
                /* Registry IDs and serialized property identifiers are imported data. */
                add(sheets, channel, IKey.constant(effect.source.get() + "/" + channel.getId()));
            }
        }
        for (PovOverlayTracks.Boss boss : tracks.bosses.getList())
        {
            add(sheets, boss.visible, IKey.constant(boss.source.get()));
            for (HudProperty<?> property : boss.content.properties())
            {
                add(sheets, property.track, IKey.comp(List.of(IKey.constant(boss.source.get() + " / "), L10n.lang(BossBarTracks.labelKey(property.getId())))));
            }
        }
        for (KeyframeChannel<Double> channel : tracks.bossSurface.channels())
        {
            add(sheets, channel, UIKeys.HOTBAR.get(channel.getId()));
        }
        for (KeyframeChannel<Double> channel : tracks.effectSurface.channels())
        {
            add(sheets, channel, UIKeys.HOTBAR.get(channel.getId()));
        }
    }

    private PovTimelineSheets()
    {}
}
