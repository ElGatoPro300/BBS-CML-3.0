package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.adapter.hud.HotbarReplayCapture;
import mchorse.bbs_mod.api.replays.ReplayTrack;
import mchorse.bbs_mod.cubic.ik.IKReaches;
import mchorse.bbs_mod.entity.ActorInvulnerabilityTrack;
import mchorse.bbs_mod.film.capture.nbt.NbtTrackId;
import mchorse.bbs_mod.film.replays.MobNbtConversion;
import mchorse.bbs_mod.film.replays.MountTracks;
import mchorse.bbs_mod.film.replays.PerLimbService;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.film.replays.pov.ReplayPov;
import mchorse.bbs_mod.film.replays.runtime.ActorLinks;
import mchorse.bbs_mod.film.replays.runtime.PathFollowers;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.IPosedForm;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.FormBone;
import mchorse.bbs_mod.forms.renderers.MobFormRenderer;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.pov.PovTimelineSheets;
import mchorse.bbs_mod.ui.forms.ModelMaterialTracks;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.AddonTrackPresentation;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.utils.TreeGuides;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Colors;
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

    public static Result build(Replay replay, UIReplaysEditor.ReplayCategory category)
    {
        boolean all = category == UIReplaysEditor.ReplayCategory.ALL;
        List<UIKeyframeSheet> sheets = new ArrayList<>();
        Map<UIKeyframeSheet, List<UIKeyframeSheet>> poseTabs = new HashMap<>();
        Map<UIKeyframeSheet, TreeGuides.Meta> poseTabMetas = new HashMap<>();

        /* A group has the tracks its forms have in common, split across the same tabs as a replay */
        if (replay.isGroup.get())
        {
            sheets.addAll(GroupSheets.build(replay, category));
            AddonTrackPresentation.decorate(sheets, poseTabs, poseTabMetas);

            return new Result(sheets, poseTabs, poseTabMetas);
        }

        if (category.isPov())
        {
            PovTimelineSheets.add(replay, sheets, category);
            PovTimelineSheets.decorate(replay, sheets, poseTabs, poseTabMetas);
            AddonTrackPresentation.decorate(sheets, poseTabs, poseTabMetas);

            return new Result(sheets, poseTabs, poseTabMetas);
        }

        if (all || category == UIReplaysEditor.ReplayCategory.PLAYER)
        {
            for (String key : ReplayKeyframes.CURATED_CHANNELS)
            {
                if (!all && (key.equals("sneaking") || key.equals("sprinting")))
                {
                    continue;
                }

                BaseValue value = replay.keyframes.get(key);
                KeyframeChannel channel = (KeyframeChannel) value;

                if (key.equals(ReplayKeyframes.ANIMATION_SPEED))
                {
                    /* The value a first keyframe starts with: an empty track plays at normal speed */
                    sheets.add(new UIKeyframeSheet(key, UIKeys.FILM_REPLAY_ANIMATION_SPEED, UIReplaysEditor.getColor(key), false, channel, new ValueFloat(key, 1F))
                        .icon(Icons.STOPWATCH));

                    continue;
                }

                if (key.equals(ReplayKeyframes.AGE_OFFSET))
                {
                    sheets.add(new UIKeyframeSheet(key, UIKeys.FILM_REPLAY_AGE_OFFSET, UIReplaysEditor.getColor(key), false, channel, null)
                        .icon(Icons.TIME));

                    continue;
                }

                sheets.add(
                    new UIKeyframeSheet(ReplayKeyframes.ACTION_CHANNELS.contains(key)
                        ? ReplayActionTrackLayout.getColor(key) : UIReplaysEditor.getColor(key), false, channel, null)
                        .icon(UIReplaysEditor.getIcon(key))
                );
            }
        }

        if (all || category == UIReplaysEditor.ReplayCategory.ACTIONS)
        {
            for (String key : ReplayKeyframes.ACTION_CHANNELS)
            {
                if (all && ReplayKeyframes.CURATED_CHANNELS.contains(key))
                {
                    continue;
                }

                KeyframeChannel<?> channel = (KeyframeChannel<?>) replay.keyframes.get(key);

                if (!ReplayActionTrackLayout.isOffered(key, channel))
                {
                    continue;
                }

                sheets.add(new UIKeyframeSheet(key, L10n.lang("bbs.ui.film.replays.action." + key),
                    ReplayActionTrackLayout.getColor(key), false, channel, null).icon(UIReplaysEditor.getIcon("actions")));
            }
        }

        for (ReplayTrack<?> track : BBSMod.getReplayTracks().definitions())
        {
            boolean player = track.category() == ReplayTrack.Category.PLAYER;

            if (all || category == (player ? UIReplaysEditor.ReplayCategory.PLAYER : UIReplaysEditor.ReplayCategory.ACTIONS))
            {
                if (track.id().equals(ActorInvulnerabilityTrack.TRACK) && !replay.actor.get())
                {
                    continue;
                }

                if (replay.keyframes.get(track.id()) instanceof KeyframeChannel<?> channel)
                {
                    if (track.id().equals(HotbarReplayCapture.TRACK))
                    {
                        sheets.add(new UIKeyframeSheet(track.id(), UIKeys.HOTBAR.get("recorded_hud"), 0xE8B347, false, channel, null));
                    }
                    else if (track.id().equals(MountTracks.RIDDEN))
                    {
                        sheets.add(new UIKeyframeSheet(track.id(), UIKeys.FILM_REPLAY_TRACK_RIDDEN, Colors.YELLOW, false, channel, null));
                    }
                    else if (track.id().equals(MountTracks.MOUNT))
                    {
                        sheets.add(new UIKeyframeSheet(track.id(), UIKeys.FILM_REPLAY_TRACK_MOUNT, Colors.YELLOW, false, channel, null));
                    }
                    else if (track.id().equals(ActorInvulnerabilityTrack.TRACK))
                    {
                        sheets.add(new UIKeyframeSheet(track.id(), UIKeys.FILM_REPLAY_TRACK_INVULNERABLE, Colors.YELLOW, false, channel, null).icon(Icons.LOCKED));
                    }
                    else
                    {
                        sheets.add(new UIKeyframeSheet(UIReplaysEditor.getColor(track.id()), false, channel, null));
                    }
                }
            }
        }

        Form lastForm = null;
        List<UIKeyframeSheet> formSheets = new ArrayList<>();

        ModelMaterialTracks.prepare(replay.form.get());
        List<String> paths = FormUtils.collectPropertyPaths(replay.form.get(), (path) -> hasKeys(replay, path));
        int anchor = paths.indexOf(PathFollowers.ANCHOR);

        if (anchor >= 0 && (hasKeys(replay, PathFollowers.PROGRESS) || PathFollowers.isFollower(replay)))
        {
            paths.add(anchor + 1, PathFollowers.PROGRESS);
        }

        for (ActorLinks.Kind kind : ActorLinks.Kind.values())
        {
            if (anchor >= 0 && hasKeys(replay, kind.track))
            {
                paths.add(anchor + 1, kind.track);
            }
        }

        int ik = paths.indexOf("ik");

        if (ik >= 0 && (hasKeys(replay, IKReaches.TRACK) || hasChains(replay.form.get())))
        {
            paths.add(ik + 1, IKReaches.TRACK);
        }

        for (String key : paths)
        {
            KeyframeChannel property = replay.properties.getOrCreate(replay.form.get(), key);
            String name = StringUtils.fileName(key);
            boolean isPose = isPoseTrack(name);

            /* The single NBT track is the one of older films: a mob replay shows it only when it is used */
            if (property != null && property.isEmpty() && key.equals(MobNbtConversion.SINGLE)
                && replay.form.get() instanceof MobForm)
            {
                continue;
            }

            if (property != null
                && (all
                || (category == UIReplaysEditor.ReplayCategory.MODEL && !isPose)
                || (category == UIReplaysEditor.ReplayCategory.POSE && isPose)))
            {
                BaseValueBasic formProperty = FormUtils.getProperty(replay.form.get(), key);
                Form form
                    = FormUtils.getForm(formProperty);

                if (form != lastForm)
                {
                    if (lastForm != null)
                    {
                        flushForm(sheets, formSheets, lastForm, category, replay, poseTabs, poseTabMetas);
                    }

                    lastForm = form;
                }

                boolean mobAnimation = form instanceof MobForm && name.startsWith("mob_") && !name.equals("mobId") && !name.equals("mobNbt");

                if (mobAnimation && !((MobFormRenderer) FormUtilsClient.getRenderer(form)).supportsAnimation(name))
                {
                    continue;
                }

                ActorLinks.Kind link = ActorLinks.Kind.of(key);
                IKey title = link != null ? ReplayLinkActions.getName(link) : key.equals(IKReaches.TRACK) ? UIKeys.FILM_REPLAY_LINK_REACH : null;
                UIKeyframeSheet sheet = mobAnimation
                    ? new UIKeyframeSheet(property.getId(), UIKeys.MOB_ANIMATION.get(name), UIReplaysEditor.getColor(key), false, property, formProperty)
                    : title != null
                        ? new UIKeyframeSheet(property.getId(), title, UIReplaysEditor.getColor(key), false, property, formProperty)
                        : new UIKeyframeSheet(UIReplaysEditor.getColor(key), false, property, formProperty);

                formSheets.add(sheet.icon(link == null ? UIReplaysEditor.getIcon(key) : ReplayLinkActions.getIcon(link)));
            }
        }

        if (lastForm != null)
        {
            flushForm(sheets, formSheets, lastForm, category, replay, poseTabs, poseTabMetas);
        }

        if (all || category == UIReplaysEditor.ReplayCategory.MODEL)
        {
            sheets.addAll(GroupSheets.shadowSheets(replay));
        }

        if (all || category == UIReplaysEditor.ReplayCategory.MODEL)
        {
            sheets.addAll(mobTrackSheets(replay));
        }

        AddonTrackPresentation.decorate(sheets, poseTabs, poseTabMetas);

        return new Result(sheets, poseTabs, poseTabMetas);
    }

    /** Whether a form property belongs in the Pose tab rather than the Model tab. */
    static boolean isPoseTrack(String name)
    {
        return name.startsWith("transform")
            || name.startsWith("pose")
            || name.startsWith("pose_overlay")
            || name.startsWith("shape_keys");
    }

    /** Whether a model has something that can reach. */
    private static boolean hasChains(Form form)
    {
        return form instanceof ModelForm model && model.bones.getAll().stream().anyMatch((value) -> value instanceof FormBone bone && bone.hasChain());
    }

    /** Whether a track of the form has keys already: the lists of many entries (a Particle group) leave the empty ones out. */
    private static boolean hasKeys(Replay replay, String path)
    {
        KeyframeChannel<?> channel = replay.properties.properties.get(path);

        return channel != null && !channel.isEmpty();
    }

    /**
     * The tracks of the NBT keys and of the data tracker of a mob form that the capture wrote: they are not properties of the
     * form, so the list of its properties does not have them. Named after the key or the entry, which are data and not text of the editor.
     */
    private static List<UIKeyframeSheet> mobTrackSheets(Replay replay)
    {
        List<UIKeyframeSheet> sheets = new ArrayList<>();

        if (!(replay.form.get() instanceof MobForm))
        {
            return sheets;
        }

        List<String> ids = new ArrayList<>();

        for (Map.Entry<String, KeyframeChannel> entry : replay.properties.properties.entrySet())
        {
            if (NbtTrackId.isAnyTrack(entry.getKey()) && !entry.getValue().isEmpty())
            {
                ids.add(entry.getKey());
            }
        }

        ids.sort(null);

        for (String id : ids)
        {
            String name = NbtTrackId.isTrack(id) ? NbtTrackId.flatKey(id) : NbtTrackId.dataName(id);

            sheets.add(new UIKeyframeSheet(id, IKey.raw(name), UIReplaysEditor.getColor(id), false, replay.properties.properties.get(id), null).icon(Icons.MORE));
        }

        return sheets;
    }

    public static Set<String> collectFilterKeys(List<UIKeyframeSheet> sheets)
    {
        Set<String> keys = new LinkedHashSet<>();

        for (UIKeyframeSheet sheet : sheets)
        {
            keys.add(filterKey(sheet));
            if (!sheet.id.startsWith("pov/") && sheet.isBoneTrack && BBSSettings.disabledSheets.get().contains(sheet.title.get()))
            {
                keys.add(sheet.title.get());
            }
        }

        return keys;
    }

    public static String filterKey(UIKeyframeSheet sheet)
    {
        if (sheet.id.startsWith("pov/"))
        {
            BaseValue owner = sheet.channel.getParent();
            while (owner != null && !(owner instanceof ReplayPov))
            {
                owner = owner.getParent();
            }
            return owner == null ? sheet.id : sheet.channel.getRelativePath(owner).toString();
        }
        return sheet.isBoneTrack ? sheet.id : StringUtils.fileName(sheet.id);
    }

    public static void applyDisabledFilter(List<UIKeyframeSheet> sheets, Set<String> disabled)
    {
        Set<String> filters = normalizeDisabledFilters(disabled);
        sheets.removeIf(v ->
        {
            if (v.id.startsWith("pov/"))
            {
                return filters.contains(filterKey(v));
            }
            String filterKey = v.isBoneTrack ? v.title.get() : StringUtils.fileName(v.id);

            for (String s : filters)
            {
                if (filterKey.equals(s) || v.id.equals(s) || v.id.endsWith("/" + s))
                {
                    return true;
                }
            }

            return false;
        });
    }

    public static Set<String> normalizeDisabledFilters(Set<String> filters)
    {
        Set<String> normalized = new LinkedHashSet<>();
        for (String filter : filters)
        {
            int root = filter.startsWith("pov/") ? filter.lastIndexOf("/pov/") : -1;
            normalized.add(root < 0 ? filter : filter.substring(root + 1));
        }
        return normalized;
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
        UIReplaysEditor.ReplayCategory category,
        Replay replay,
        Map<UIKeyframeSheet, List<UIKeyframeSheet>> poseTabs,
        Map<UIKeyframeSheet, TreeGuides.Meta> poseTabMetas
    )
    {
        boolean all = category == UIReplaysEditor.ReplayCategory.ALL;
        List<UIKeyframeSheet> ordered = new ArrayList<>(formSheets);
        formSheets.clear();
        for (UIKeyframeSheet sheet : ordered)
        {
            sheets.add(sheet);
            if ((all || category == UIReplaysEditor.ReplayCategory.POSE)
                && form instanceof IPosedForm && sheet.channel.getFactory() == KeyframeFactories.POSE
                && PerLimbService.isPoseName(StringUtils.fileName(sheet.id)))
            {
                List<UIKeyframeSheet> bones = new ArrayList<>();
                Map<String, TreeGuides.Meta> metas = new HashMap<>();
                UIReplaysEditorUtils.addBoneTrackSheets(form, replay.properties, bones, metas, StringUtils.fileName(sheet.id), replay.shownHiddenBones.get().contains(sheet.id));
                if (!bones.isEmpty())
                {
                    poseTabs.put(sheet, bones);
                    for (UIKeyframeSheet bone : bones)
                    {
                        poseTabMetas.put(bone, metas.getOrDefault(bone.id, TreeGuides.Meta.ROOT));
                    }
                    sheets.addAll(bones);
                }
            }
        }
    }
}
