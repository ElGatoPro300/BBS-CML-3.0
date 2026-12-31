package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.film.groups.GroupCombine;
import mchorse.bbs_mod.film.groups.GroupTrackSet;
import mchorse.bbs_mod.film.groups.GroupTree;
import mchorse.bbs_mod.film.groups.ReplayGroups;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.Replays;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.BillboardForm;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.List;

/**
 * The tracks of a group: the properties that every form inside it has, drawn like the tracks of a
 * form (same color and icon per property). The channels live in the group; the ones of a property
 * that is no longer common are kept in it, not shown, and come back if the group has it again.
 */
final class GroupSheets
{
    private GroupSheets()
    {}

    @SuppressWarnings({"rawtypes", "unchecked"})
    static List<UIKeyframeSheet> build(Replay group, UIReplaysEditor.ReplayCategory category)
    {
        boolean all = category == UIReplaysEditor.ReplayCategory.ALL;
        boolean model = category == UIReplaysEditor.ReplayCategory.MODEL;
        boolean pose = category == UIReplaysEditor.ReplayCategory.POSE;
        List<UIKeyframeSheet> sheets = new ArrayList<>();

        if (!all && !model && !pose)
        {
            return sheets;
        }

        List<Form> forms = membersForms(group);

        if (forms.isEmpty())
        {
            /* Nothing inside: the properties every kind of form has */
            forms = List.of(new BillboardForm(), new ModelForm(), new MobForm());
        }

        List<List<GroupTrackSet.Property>> sets = new ArrayList<>();

        for (Form form : forms)
        {
            sets.add(properties(form));
        }

        /* The sheets edit a copy of a form of the group, never a live form of the film */
        Form template = forms.get(0);

        for (GroupTrackSet.Property property : GroupTrackSet.common(sets))
        {
            boolean isPose = ReplayChannelSheetBuilder.isPoseTrack(property.path());

            if (!(all || (model && !isPose) || (pose && isPose)))
            {
                continue;
            }

            KeyframeChannel channel = group.properties.getOrCreate(template, property.path());
            BaseValueBasic formProperty = FormUtils.getProperty(template, property.path());

            if (channel != null && formProperty != null)
            {
                sheets.add(new UIKeyframeSheet(UIReplaysEditor.getColor(property.path()), false, channel, formProperty)
                    .icon(UIReplaysEditor.getIcon(property.path())));
            }
        }

        if (all || model)
        {
            sheets.addAll(shadowSheets(group));
        }

        return sheets;
    }

    /** The shadow tracks, which a group and a replay with a form share. */
    static List<UIKeyframeSheet> shadowSheets(Replay replay)
    {
        List<UIKeyframeSheet> sheets = new ArrayList<>();

        for (String shadowKey : GroupCombine.SHADOW_CHANNELS)
        {
            BaseValue value = replay.keyframes.get(shadowKey);

            if (value instanceof KeyframeChannel<?> channel)
            {
                sheets.add(new UIKeyframeSheet(
                    shadowKey,
                    switch (shadowKey)
                    {
                        case "shadow_size" -> UIKeys.FILM_REPLAY_SHADOW_SIZE;
                        case "shadow_size_z" -> UIKeys.FILM_REPLAY_SHADOW_SIZE_Z;
                        case "shadow_offset_x" -> UIKeys.FILM_REPLAY_SHADOW_OFFSET_X;
                        case "shadow_offset_y" -> UIKeys.FILM_REPLAY_SHADOW_OFFSET_Y;
                        case "shadow_offset_z" -> UIKeys.FILM_REPLAY_SHADOW_OFFSET_Z;
                        default -> UIKeys.FILM_REPLAY_SHADOW_OPACITY;
                    },
                    Colors.GRAY,
                    false,
                    channel,
                    shadowDefault(replay, shadowKey)
                ).icon(Icons.CIRCLE));
            }
        }

        return sheets;
    }

    /** What the first keyframe of a shadow track starts with: the shadow the replay has without keyframes. */
    private static BaseValueBasic<?> shadowDefault(Replay replay, String key)
    {
        return switch (key)
        {
            case "shadow_size" -> new ValueFloat(key, replay.shadowSize.get());
            case "shadow_size_z" -> new ValueFloat(key, replay.shadowSizeZ.get());
            case "shadow_offset_x" -> new ValueFloat(key, replay.shadowOffsetX.get());
            case "shadow_offset_y" -> new ValueFloat(key, replay.shadowOffsetY.get());
            case "shadow_offset_z" -> new ValueFloat(key, replay.shadowOffsetZ.get());
            /* The opacity track multiplies the opacity of the replay, so it starts by leaving it as it is */
            default -> new ValueFloat(key, 1F);
        };
    }

    /** Copies of the forms of the replays below the group, at any depth. */
    private static List<Form> membersForms(Replay group)
    {
        List<Form> forms = new ArrayList<>();

        if (!(group.getParent() instanceof Replays replays))
        {
            return forms;
        }

        List<Replay> all = replays.getList();
        int index = all.indexOf(group);

        if (index < 0)
        {
            return forms;
        }

        GroupTree tree = ReplayGroups.tree(all);

        for (int below : tree.descendantsOf(index))
        {
            Replay member = all.get(below);

            if (!member.isGroup.get() && member.form.get() != null)
            {
                forms.add(FormUtils.copy(member.form.get()));
            }
        }

        return forms;
    }

    /** The animatable properties of the form itself: the ones of its parts and its poses change with the model. */
    private static List<GroupTrackSet.Property> properties(Form form)
    {
        List<GroupTrackSet.Property> properties = new ArrayList<>();

        for (String path : FormUtils.collectPropertyPaths(form))
        {
            if (path.contains("/") || path.startsWith("pose") || path.startsWith("shape_keys"))
            {
                continue;
            }

            BaseValueBasic property = FormUtils.getProperty(form, path);

            if (property instanceof BaseKeyframeFactoryValue<?> factory && property.isVisible())
            {
                properties.add(new GroupTrackSet.Property(path, factory.getFactory()));
            }
        }

        return properties;
    }
}
