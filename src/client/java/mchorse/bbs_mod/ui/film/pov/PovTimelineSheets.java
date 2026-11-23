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
import mchorse.bbs_mod.ui.utils.KeyframeTrackCatalog;
import mchorse.bbs_mod.ui.utils.TreeGuides;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Localized native timeline sheets; no standalone keyframe editor or layout engine. */
public final class PovTimelineSheets
{
    /** Attach existing channels to the shared dope sheet's disclosure tree. */
    public static void decorate(Replay replay, List<UIKeyframeSheet> sheets,
        Map<UIKeyframeSheet, List<UIKeyframeSheet>> tabs, Map<UIKeyframeSheet, TreeGuides.Meta> metas)
    {
        UIKeyframeSheet pose = sheets.stream().filter(sheet -> sheet.channel == replay.pov.hand.pose).findFirst().orElse(null);
        UIKeyframeSheet layout = sheets.stream().filter(sheet -> sheet.channel == replay.pov.hud.layout).findFirst().orElse(null);
        List<UIKeyframeSheet> bones = new ArrayList<>();
        List<UIKeyframeSheet> surfaces = new ArrayList<>();
        for (UIKeyframeSheet sheet : sheets)
        {
            if (below(sheet.channel, replay.pov.hand.poseTracks)) bones.add(sheet);
            if (sheet.channel == replay.pov.hud.slotsLayout || sheet.channel == replay.pov.hud.heartsLayout
                || sheet.channel == replay.pov.hud.foodLayout || sheet.channel == replay.pov.hud.experienceLayout
                || sheet.channel == replay.pov.hud.cursorLayout) surfaces.add(sheet);
        }
        attach(pose, bones, tabs, metas);
        attach(layout, surfaces, tabs, metas);
    }

    private static void attach(UIKeyframeSheet parent, List<UIKeyframeSheet> children,
        Map<UIKeyframeSheet, List<UIKeyframeSheet>> tabs, Map<UIKeyframeSheet, TreeGuides.Meta> metas)
    {
        if (parent == null || children.isEmpty()) return;
        tabs.put(parent, children);
        for (int i = 0; i < children.size(); i++)
        {
            metas.put(children.get(i), new TreeGuides.Meta(1, 0, i == children.size() - 1));
        }
    }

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
        String id = "pov/" + channel.getPath();
        sheets.add(new UIKeyframeSheet(id, label, KeyframeTrackCatalog.color(id), false, channel, property));
    }

    public static void add(Replay replay, List<UIKeyframeSheet> sheets)
    {
        add(sheets, replay.pov.camera.hurtTime, UIKeys.POV.get("hurt_time"));
        add(sheets, replay.pov.camera.maxHurtTime, UIKeys.POV.get("max_hurt_time"));
        add(sheets, replay.pov.camera.damageYaw, UIKeys.POV.get("damage_direction"));
        add(sheets, replay.pov.camera.deathTime, UIKeys.POV.get("death_time"));
        Form source = replay.pov.hand.baseForm.get();
        source = source == null ? replay.form.get() : source;
        ModelForm model = source instanceof ModelForm value ? value : null;

        add(sheets, replay.pov.hand.visible, UIKeys.FORMS_EDITORS_GENERAL_VISIBLE);
        add(sheets, replay.pov.hand.model, UIKeys.FORMS_EDITORS_MODEL_TITLE, model == null ? null : model.model);
        add(sheets, replay.pov.hand.texture, UIKeys.CAMERA_PANELS_IMAGE_TEXTURE, model == null ? null : model.texture);
        add(sheets, replay.pov.hand.color, UIKeys.CAMERA_PANELS_IMAGE_COLOR, model == null ? null : model.color);
        add(sheets, replay.pov.hand.colorOverlay, UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SECTION_PAINT);
        add(sheets, replay.pov.hand.cameraOffset, UIKeys.CAMERA_PANELS_OFFSET);
        add(sheets, replay.pov.hand.pose, UIKeys.FILM_GIZMO_POSE, model == null ? null : model.pose);
        properties(replay.pov.hand.poseTracks, source, sheets);
        add(sheets, replay.pov.hand.rightPose, UIKeys.MODELS_RIGHT_ARM);
        add(sheets, replay.pov.hand.leftPose, UIKeys.MODELS_LEFT_ARM);
        add(sheets, replay.pov.hand.itemPose, UIKeys.POV.get("item_pose"));
        add(sheets, replay.pov.hand.worldInteraction, UIKeys.POV.get("world_interaction"));
        add(sheets, replay.pov.hand.replayInteraction, UIKeys.POV.get("replay_interaction"));
        add(sheets, replay.pov.hand.rightHandVisible, UIKeys.POV.get("right_hand_visible"));
        add(sheets, replay.pov.hand.leftHandVisible, UIKeys.POV.get("left_hand_visible"));
        add(sheets, replay.pov.hand.rightSwingProgress, UIKeys.POV.get("right_swing"));
        add(sheets, replay.pov.hand.leftSwingProgress, UIKeys.POV.get("left_swing"));
        add(sheets, replay.pov.hand.mainEquipProgress, UIKeys.POV.get("main_equip"));
        add(sheets, replay.pov.hand.offEquipProgress, UIKeys.POV.get("off_equip"));
        add(sheets, replay.pov.hand.mainItem, UIKeys.ACTIONS_ITEM_MAIN_HAND);
        add(sheets, replay.pov.hand.offItem, UIKeys.HOTBAR.get("offhand"));
        add(sheets, replay.pov.hand.activeHand, UIKeys.POV.get("active_hand"));
        add(sheets, replay.pov.hand.activeItem, UIKeys.POV.get("active_item"));
        add(sheets, replay.pov.hand.showUseParticles, UIKeys.POV.get("show_use_particles"));
        add(sheets, replay.pov.hand.useTime, UIKeys.POV.get("use_time"));
        add(sheets, replay.pov.hand.bobPhase, UIKeys.POV.get("bob_phase"));
        add(sheets, replay.pov.hand.bobStrength, UIKeys.POV.get("bob_strength"));
        add(sheets, replay.pov.hand.renderYaw, UIKeys.CAMERA_PANELS_YAW);
        add(sheets, replay.pov.hand.renderPitch, UIKeys.CAMERA_PANELS_PITCH);
        add(sheets, replay.pov.hand.leftMainArm, UIKeys.POV.get("left_main_arm"));
        properties(replay.pov.hand.bodyPartTracks, source, sheets);

        add(sheets, replay.pov.hud.visible, UIKeys.HOTBAR.get("recorded_hud"));
        add(sheets, replay.pov.hud.statusBarsVisible, UIKeys.HOTBAR.get("survival"));
        add(sheets, replay.pov.hud.layout, UIKeys.FILM_GIZMO_TRANSFORM);
        add(sheets, replay.pov.hud.slotsLayout, UIKeys.HOTBAR.get("show_hotbar"));
        add(sheets, replay.pov.hud.heartsLayout, UIKeys.HOTBAR.get("health"));
        add(sheets, replay.pov.hud.foodLayout, UIKeys.HOTBAR.get("hunger"));
        add(sheets, replay.pov.hud.experienceLayout, UIKeys.HOTBAR.get("experience"));
        add(sheets, replay.pov.hud.cursorLayout, UIKeys.POV.get("cursor"));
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
        addSurface(sheets, replay.pov.hud.crosshairSurface.channels(), UIKeys.POV_CROSSHAIR);
        addSurface(sheets, replay.pov.hud.cursorSurface.channels(), UIKeys.POV.get("cursor"));
        overlays(replay.pov.overlays, sheets);
    }

    private static void addSurface(List<UIKeyframeSheet> sheets, List<KeyframeChannel<Double>> channels, IKey label)
    {
        for (KeyframeChannel<Double> channel : channels)
        {
            add(sheets, channel, IKey.comp(List.of(label, IKey.constant(" / "), UIKeys.HOTBAR.get(channel.getId()))));
        }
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
                String id = "pov/" + channel.getPath();
                sheets.add(new UIKeyframeSheet(id,
                    IKey.constant(bone == null ? channel.getId() : bone.bone()), KeyframeTrackCatalog.color(id), false, channel,
                    FormUtils.getProperty(form, bone == null ? channel.getId() : bone.propertyKey()), bone != null));
            }
        }
    }

    private static void overlays(PovOverlayTracks tracks, List<UIKeyframeSheet> sheets)
    {
        for (PovOverlayTracks.Effect effect : tracks.effects.getList())
        {
            for (KeyframeChannel<?> channel : List.of(effect.visible, effect.duration, effect.amplifier, effect.ambient, effect.icon))
            {
                IKey label = switch (channel.getId())
                {
                    case "visible" -> UIKeys.FORMS_EDITORS_GENERAL_VISIBLE;
                    case "duration" -> UIKeys.CAMERA_PANELS_DURATION;
                    default -> UIKeys.POV.get("effect_" + channel.getId());
                };
                add(sheets, channel, IKey.comp(List.of(label, IKey.constant(" / " + effect.source.get()))));
            }
        }
        for (PovOverlayTracks.Boss boss : tracks.bosses.getList())
        {
            String text = boss.content.text.sample(0F, true);
            IKey name = text.isBlank()
                ? IKey.comp(List.of(UIKeys.BOSS_BAR.get("name"), IKey.constant(" " + (tracks.bosses.getList().indexOf(boss) + 1))))
                : IKey.constant(text);
            add(sheets, boss.visible, IKey.comp(List.of(UIKeys.FORMS_EDITORS_GENERAL_VISIBLE, IKey.constant(" / "), name)));
            for (HudProperty<?> property : boss.content.properties())
            {
                add(sheets, property.track, IKey.comp(List.of(L10n.lang(BossBarTracks.labelKey(property.getId())), IKey.constant(" / "), name)));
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
