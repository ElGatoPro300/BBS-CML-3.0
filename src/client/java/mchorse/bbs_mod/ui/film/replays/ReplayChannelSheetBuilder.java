package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.api.adapter.hud.HotbarReplayCapture;
import mchorse.bbs_mod.api.replays.ReplayTrack;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.IPosedForm;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.renderers.MobFormRenderer;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.AddonTrackPresentation;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.utils.TreeGuides;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Builds keyframe sheets for the replays editor (curated channels, form properties, pose tabs).
 */
public final class ReplayChannelSheetBuilder
{
    private ReplayChannelSheetBuilder()
    {}

    public static final class Result
    {
        public final List<UIKeyframeSheet> sheets;
        public final Map<UIKeyframeSheet, List<UIKeyframeSheet>> poseTabs;
        public final Map<UIKeyframeSheet, TreeGuides.Meta> poseTabMetas;

        private Result(
            List<UIKeyframeSheet> sheets,
            Map<UIKeyframeSheet, List<UIKeyframeSheet>> poseTabs,
            Map<UIKeyframeSheet, TreeGuides.Meta> poseTabMetas
        )
        {
            this.sheets = sheets;
            this.poseTabs = poseTabs;
            this.poseTabMetas = poseTabMetas;
        }
    }

    public static Result build(Replay replay, UIReplaysEditor.ReplayCategory category, boolean tabsEnabled)
    {
        List<UIKeyframeSheet> sheets = new ArrayList<>();
        Map<UIKeyframeSheet, List<UIKeyframeSheet>> poseTabs = new HashMap<>();
        Map<UIKeyframeSheet, TreeGuides.Meta> poseTabMetas = new HashMap<>();

        if (!tabsEnabled || category == UIReplaysEditor.ReplayCategory.PLAYER)
        {
            for (String key : ReplayKeyframes.CURATED_CHANNELS)
            {
                if (tabsEnabled && (key.equals("sneaking") || key.equals("sprinting")))
                {
                    continue;
                }

                BaseValue value = replay.keyframes.get(key);
                KeyframeChannel channel = (KeyframeChannel) value;

                sheets.add(
                    new UIKeyframeSheet(ReplayKeyframes.ACTION_CHANNELS.contains(key)
                        ? ReplayActionTrackLayout.getColor(key) : UIReplaysEditor.getColor(key), false, channel, null)
                        .icon(UIReplaysEditor.getIcon(key))
                );
            }
        }

        if (!tabsEnabled || category == UIReplaysEditor.ReplayCategory.ACTIONS)
        {
            for (String key : ReplayKeyframes.ACTION_CHANNELS)
            {
                if (!tabsEnabled && ReplayKeyframes.CURATED_CHANNELS.contains(key))
                {
                    continue;
                }

                KeyframeChannel<?> channel = (KeyframeChannel<?>) replay.keyframes.get(key);

                sheets.add(new UIKeyframeSheet(key, L10n.lang("bbs.ui.film.replays.action." + key),
                    ReplayActionTrackLayout.getColor(key), false, channel, null).icon(UIReplaysEditor.getIcon("actions")));
            }
        }

        for (ReplayTrack<?> track : BBSMod.getReplayTracks().definitions())
        {
            boolean player = track.category() == ReplayTrack.Category.PLAYER;

            if (!tabsEnabled || category == (player ? UIReplaysEditor.ReplayCategory.PLAYER : UIReplaysEditor.ReplayCategory.ACTIONS))
            {
                if (replay.keyframes.get(track.id()) instanceof KeyframeChannel<?> channel)
                {
                    sheets.add(track.id().equals(HotbarReplayCapture.TRACK)
                        ? new UIKeyframeSheet(track.id(), UIKeys.HOTBAR.get("recorded_hud"), 0xE8B347, false, channel, null)
                        : new UIKeyframeSheet(UIReplaysEditor.getColor(track.id()), false, channel, null));
                }
            }
        }

        Form lastForm = null;
        List<UIKeyframeSheet> formSheets = new ArrayList<>();

        for (String key : FormUtils.collectPropertyPaths(replay.form.get()))
        {
            KeyframeChannel property = replay.properties.getOrCreate(replay.form.get(), key);
            String name = StringUtils.fileName(key);
            boolean isPose
                = name.startsWith("transform")
                || name.startsWith("pose")
                || name.startsWith("pose_overlay")
                || name.startsWith("shape_keys");

            if (property != null
                && (!tabsEnabled
                || (category == UIReplaysEditor.ReplayCategory.MODEL && !isPose)
                || (category == UIReplaysEditor.ReplayCategory.POSE && isPose)))
            {
                BaseValueBasic formProperty = FormUtils.getProperty(replay.form.get(), key);
                Form form
                    = formProperty.getParent() instanceof Form ? (Form) formProperty.getParent() : null;

                if (form != lastForm)
                {
                    if (lastForm != null)
                    {
                        flushForm(sheets, formSheets, lastForm, tabsEnabled, category, replay, poseTabs, poseTabMetas);
                    }

                    lastForm = form;
                }

                boolean mobAnimation = form instanceof MobForm && name.startsWith("mob_") && !name.equals("mobId") && !name.equals("mobNbt");

                if (mobAnimation && !((MobFormRenderer) FormUtilsClient.getRenderer(form)).supportsAnimation(name))
                {
                    continue;
                }

                UIKeyframeSheet sheet = mobAnimation
                    ? new UIKeyframeSheet(property.getId(), UIKeys.MOB_ANIMATION.get(name), UIReplaysEditor.getColor(key), false, property, formProperty)
                    : new UIKeyframeSheet(UIReplaysEditor.getColor(key), false, property, formProperty);

                formSheets.add(sheet.icon(UIReplaysEditor.getIcon(key)));
            }
        }

        if (lastForm != null)
        {
            flushForm(sheets, formSheets, lastForm, tabsEnabled, category, replay, poseTabs, poseTabMetas);
        }

        AddonTrackPresentation.decorate(sheets, poseTabs, poseTabMetas);

        return new Result(sheets, poseTabs, poseTabMetas);
    }

    public static Set<String> collectFilterKeys(List<UIKeyframeSheet> sheets)
    {
        Set<String> keys = new LinkedHashSet<>();

        for (UIKeyframeSheet sheet : sheets)
        {
            keys.add(sheet.isBoneTrack ? sheet.title.get() : StringUtils.fileName(sheet.id));
        }

        return keys;
    }

    public static void applyDisabledFilter(List<UIKeyframeSheet> sheets, Set<String> disabled)
    {
        sheets.removeIf(v ->
        {
            String filterKey = v.isBoneTrack ? v.title.get() : StringUtils.fileName(v.id);

            for (String s : disabled)
            {
                if (filterKey.equals(s) || v.id.equals(s) || v.id.endsWith("/" + s))
                {
                    return true;
                }
            }

            return false;
        });
    }

    public static void markFormSeparators(List<UIKeyframeSheet> sheets)
    {
        Form lastForm = null;

        for (UIKeyframeSheet sheet : sheets)
        {
            Form form = sheet.property == null ? null : FormUtils.getForm(sheet.property);

            if (!Objects.equals(lastForm, form))
            {
                sheet.separator = true;
            }

            lastForm = form;
        }
    }

    private static void flushForm(
        List<UIKeyframeSheet> sheets,
        List<UIKeyframeSheet> formSheets,
        Form form,
        boolean tabsEnabled,
        UIReplaysEditor.ReplayCategory category,
        Replay replay,
        Map<UIKeyframeSheet, List<UIKeyframeSheet>> poseTabs,
        Map<UIKeyframeSheet, TreeGuides.Meta> poseTabMetas
    )
    {
        String path = FormUtils.getPath(form);
        String poseId = path.isEmpty() ? "pose" : path + FormUtils.PATH_SEPARATOR + "pose";
        UIKeyframeSheet poseSheet = null;

        for (UIKeyframeSheet sheet : formSheets)
        {
            if (poseId.equals(sheet.id) && sheet.channel.getFactory() == KeyframeFactories.POSE)
            {
                poseSheet = sheet;
                break;
            }
        }

        List<UIKeyframeSheet> orderedFormSheets = new ArrayList<>(formSheets);
        formSheets.clear();

        if ((!tabsEnabled || category == UIReplaysEditor.ReplayCategory.POSE)
            && form instanceof IPosedForm)
        {
            List<UIKeyframeSheet> boneSheets = new ArrayList<>();
            Map<String, TreeGuides.Meta> metaBySheetId = new HashMap<>();
            UIReplaysEditorUtils.addBoneTrackSheets(form, replay.properties, boneSheets, metaBySheetId);

            for (UIKeyframeSheet boneSheet : boneSheets)
            {
                TreeGuides.Meta meta = metaBySheetId.get(boneSheet.id);
                poseTabMetas.put(boneSheet, meta == null ? TreeGuides.Meta.ROOT : meta);
            }

            if (poseSheet != null && !boneSheets.isEmpty())
            {
                poseTabs.put(poseSheet, boneSheets);

                int poseIndex = orderedFormSheets.indexOf(poseSheet);

                if (poseIndex >= 0)
                {
                    orderedFormSheets.addAll(poseIndex + 1, boneSheets);
                }
                else
                {
                    orderedFormSheets.addAll(boneSheets);
                }
            }
            else
            {
                orderedFormSheets.addAll(boneSheets);
            }
        }

        sheets.addAll(orderedFormSheets);
    }
}
