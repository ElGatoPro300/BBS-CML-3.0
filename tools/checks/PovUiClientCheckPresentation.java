import mchorse.bbs_mod.ui.dock.FilmDockLayout;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.replays.ReplayChannelSheetBuilder;
import mchorse.bbs_mod.ui.film.replays.UIReplayCategoryBar;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor.ReplayCategory;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeTrackLayout;
import mchorse.bbs_mod.ui.utils.KeyframeTrackCatalog;
import mchorse.bbs_mod.ui.utils.KeyframeTrackCatalog.Family;
import mchorse.bbs_mod.ui.utils.keys.KeyCombo;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import org.lwjgl.glfw.GLFW;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Native key dispatch and grouped POV presentation regressions. */
public final class PovUiClientCheckPresentation
{
    public static void verifyShortcuts(UIFilmPanel panel, Replay replay, UIContext context)
    {
        replay.form.set(new ModelForm());
        replay.pov.enabled.set(true);
        panel.replayEditor.setFilm(panel.getData());
        List<KeyCombo> combos = List.of(Keys.REPLAYS_TAB_1, Keys.REPLAYS_TAB_2, Keys.REPLAYS_TAB_3,
            Keys.REPLAYS_TAB_4, Keys.REPLAYS_TAB_5, Keys.REPLAYS_CYCLE_TAB);
        List<List<Integer>> original = combos.stream().map(combo -> List.copyOf(combo.keys)).toList();
        try
        {
            for (int i = 0; i < 5; i++)
            {
                combos.get(i).keys.clear();
                combos.get(i).keys.add(GLFW.GLFW_KEY_1 + i);
            }
            Keys.REPLAYS_CYCLE_TAB.keys.clear();
            Keys.REPLAYS_CYCLE_TAB.keys.add(GLFW.GLFW_KEY_TAB);
            for (ReplayCategory scope : List.of(ReplayCategory.POV_HAND, ReplayCategory.PLAYER))
            {
                UIReplaysEditor editor = scope.isPov() ? panel.povEditor : panel.replayEditor;
                editor.setCategory(scope);
                List<ReplayCategory> categories = UIReplayCategoryBar.categories(scope);
                for (int i = 0; i < 5; i++)
                {
                    press(editor, context, GLFW.GLFW_KEY_1 + i);
                    require(editor.getCategory() == categories.get(i), "A category shortcut escaped its active Replay/POV scope");
                    require(editor.keys().keybinds.get(i).getLabel().get().equals(categories.get(i).label.get()),
                        "Category shortcut help did not follow its active Replay/POV scope");
                }
                press(editor, context, GLFW.GLFW_KEY_TAB);
                require(editor.getCategory() == categories.getFirst(), "Tab did not wrap inside its active category scope");
            }
            UIReplaysEditor editor = panel.povEditor;
            showTimeline(panel, UIFilmPanel.PANEL_POV_TIMELINE_ID);
            editor.setCategory(ReplayCategory.POV_ACTIONS);
            require(panel.actionEditor.clips.getFactory() == BBSMod.getFactoryPovClips(), "POV Actions did not activate its native clip factory");
            Keys.REPLAYS_TAB_2.keys.set(0, GLFW.GLFW_KEY_F8);
            press(editor, context, GLFW.GLFW_KEY_F8);
            require(editor.getCategory() == ReplayCategory.POV_HAND, "Remapped category shortcut did not select the POV tab");
            require(panel.actionEditor.clips.getFactory() == BBSMod.getFactoryActionClips(), "Leaving POV Actions retained its visual clip factory");
        }
        finally
        {
            for (int i = 0; i < combos.size(); i++)
            {
                combos.get(i).keys.clear();
                combos.get(i).keys.addAll(original.get(i));
            }
            panel.povEditor.setCategory(ReplayCategory.POV);
            panel.replayEditor.setCategory(ReplayCategory.ALL);
            context.setKeyEvent(0, 0, GLFW.GLFW_RELEASE);
        }
        System.out.println("PASS: native Replay/POV category keys, scoped Tab, remapping and action-dock factory restoration");
    }

    /** Brings a timeline tab of the film dock to the front, which the panel only does from the mouse. */
    private static void showTimeline(UIFilmPanel panel, String id)
    {
        try
        {
            Field field = UIFilmPanel.class.getDeclaredField("dock");
            field.setAccessible(true);
            require(((FilmDockLayout) field.get(panel)).activatePanelInDock(id), "The film dock has no timeline tab: " + id);
        }
        catch (ReflectiveOperationException e)
        {
            throw new AssertionError(e);
        }
    }

    private static void press(UIReplaysEditor editor, UIContext context, int key)
    {
        context.setKeyEvent(key, 0, GLFW.GLFW_PRESS);
        require(editor.keys().check(context, true), "The native key manager did not dispatch a category key");
    }

    public static void verifyTracks()
    {
        Replay replay = new Replay("pov-presentation");
        ModelForm form = new ModelForm();
        BodyPart part = new BodyPart("0");
        part.setForm(new BlockForm());
        form.parts.add(part);
        replay.form.set(form);
        replay.pov.hand.poseTracks.registerChannel("pose.bones.right_arm", KeyframeFactories.POSE_TRANSFORM);
        replay.pov.overlays.bosses.getOrCreate("fixture-boss");
        replay.pov.overlays.effects.getOrCreate("minecraft:speed");
        List<UIKeyframeSheet> sheets = ReplayChannelSheetBuilder.build(replay, ReplayCategory.POV).sheets;
        List<UIKeyframeSheet> classic = ReplayChannelSheetBuilder.build(replay, ReplayCategory.ALL).sheets;
        require(!classic.isEmpty() && classic.stream().noneMatch(sheet -> sheet.id.startsWith("pov/")),
            "The Channels aggregate included a POV sheet");
        require(sheets.stream().allMatch(sheet -> sheet.id.startsWith("pov/")) && !sheets.isEmpty(),
            "The POV aggregate included a classic sheet");
        require(ReplayCategory.POV.icon == ReplayCategory.ALL.icon && ReplayCategory.POV.label == ReplayCategory.ALL.label
            && ReplayCategory.POV.tooltip == ReplayCategory.ALL.tooltip, "Aggregate labels differ between the two scopes");
        List<UIKeyframeSheet> filteredPov = new ArrayList<>(sheets);
        ReplayChannelSheetBuilder.applyDisabledFilter(filteredPov, Set.of("x"));
        require(filteredPov.size() == sheets.size(), "A classic x filter removed a POV sheet");
        UIKeyframeSheet povCursor = sheets.stream().filter(sheet -> sheet.channel == replay.pov.hud.cursorX).findFirst().orElseThrow();
        ReplayChannelSheetBuilder.applyDisabledFilter(filteredPov, Set.of(ReplayChannelSheetBuilder.filterKey(povCursor)));
        require(!filteredPov.contains(povCursor) && filteredPov.size() == sheets.size() - 1, "The POV filter did not isolate its track");
        require(sheets.stream().anyMatch(sheet -> sheet.channel == replay.pov.hud.crosshairSurface.x)
            && sheets.stream().anyMatch(sheet -> sheet.channel == replay.pov.hud.cursorSurface.opacity)
            && sheets.stream().anyMatch(sheet -> sheet.channel == replay.pov.hud.statusBarsVisible), "The POV aggregate omitted HUD tracks");
        requireFamily(sheets, replay.pov.hand.rightPose, Family.POSE);
        requireFamily(sheets, replay.pov.hand.mainItem, Family.EQUIPMENT);
        requireFamily(sheets, replay.pov.hand.rightSwingProgress, Family.ANIMATION);
        requireFamily(sheets, replay.pov.hand.worldInteraction, Family.PHYSICS);
        requireFamily(sheets, replay.pov.camera.damageYaw, Family.ROTATION);
        requireFamily(sheets, replay.pov.camera.hurtTime, Family.PLAYBACK);
        requireFamily(sheets, replay.pov.hud.layout, Family.LAYOUT);
        requireFamily(sheets, replay.pov.hud.cursorX, Family.POSITION);
        requireFamily(sheets, replay.pov.hud.content.properties().stream()
            .filter(property -> property.getId().equals("health")).findFirst().orElseThrow().track, Family.PHYSICS);
        Set<Integer> colors = new HashSet<>();
        UIKeyframeTrackLayout.arrange(sheets, Map.of());
        for (UIKeyframeSheet sheet : sheets)
        {
            require(KeyframeTrackCatalog.family(sheet.id, sheet.isBoneTrack) != Family.CUSTOM,
                "A native POV track remained in Custom: " + sheet.id);
            require(sheet.color != 0x4CEDFC, "A POV track retained the old shared cyan color");
            colors.add(sheet.color);
        }
        require(colors.size() > 10, "Native POV groups did not retain distinct track colors");
        require(KeyframeTrackCatalog.family("external/custom_parameter", false) == Family.CUSTOM,
            "POV classification changed ordinary custom tracks");
        System.out.println("PASS: all native POV track groups/colors, hand/HUD/overlay semantics and ordinary custom-track isolation");
    }

    private static void requireFamily(List<UIKeyframeSheet> sheets, KeyframeChannel<?> channel, Family family)
    {
        UIKeyframeSheet sheet = sheets.stream().filter(candidate -> candidate.channel == channel).findFirst().orElseThrow();
        require(KeyframeTrackCatalog.family(sheet.id, sheet.isBoneTrack) == family, "POV track has the wrong semantic family: " + sheet.id);
    }

    private static void require(boolean value, String message)
    {
        if (!value) throw new AssertionError(message);
    }
}
