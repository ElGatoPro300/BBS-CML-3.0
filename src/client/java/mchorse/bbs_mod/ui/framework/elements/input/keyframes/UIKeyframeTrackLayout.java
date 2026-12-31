package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.replays.TrackPresentation;
import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.film.capture.nbt.NbtTrackId;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.clips.CurveClipTrackCatalog;
import mchorse.bbs_mod.ui.utils.KeyframeTrackCatalog;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.shaders.ShaderCurveCatalog.Classification;
import mchorse.bbs_mod.utils.shaders.ShaderCurveCatalog.Subcategory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Groups existing sheets without replacing their channels or pose relationships. */
public final class UIKeyframeTrackLayout
{
    public static final class TrackGroup extends UIKeyframeGroup
    {
        public final String id;

        private TrackGroup(String id, IKey title, int color, boolean collapsed)
        {
            super(title);
            this.id = id;
            this.color = color;
            this.collapsed = collapsed;
        }

        @Override
        public List<UIKeyframeElement> getVisibleChildren()
        {
            if (!this.collapsed || !this.id.startsWith("body:")) return super.getVisibleChildren();

            /* Attached body parts keep their own disclosure state when the owner's channels are folded. */
            return this.children.stream()
                .filter(child -> child instanceof TrackGroup group && group.id.startsWith("body:"))
                .toList();
        }
    }

    /** @return a group of tracks that something outside the arrangement fills, such as the emitters of a Particle group */
    public static TrackGroup customGroup(String id, IKey title, int color, boolean collapsed)
    {
        return new TrackGroup(id, title, color, collapsed);
    }

    /** The id of the group of the NBT tracks of a mob. */
    public static final String NBT_GROUP = ":" + KeyframeTrackCatalog.Family.NBT.id();

    private final Map<String, Boolean> collapsed = new HashMap<>();
    private List<UIKeyframeElement> elements = List.of();

    public static void remember(List<UIKeyframeElement> elements, Map<String, Boolean> collapsed)
    {
        for (UIKeyframeElement element : elements)
        {
            if (element instanceof TrackGroup group)
            {
                collapsed.put(group.id, group.collapsed);
                remember(group.children, collapsed);
            }
        }
    }

    public static List<UIKeyframeElement> arrange(List<UIKeyframeSheet> sheets, Map<String, Boolean> collapsed)
    {
        return arrange(sheets, collapsed, BBSSettings.editorBodyPartsCollapsed != null && BBSSettings.editorBodyPartsCollapsed.get());
    }

    public static List<UIKeyframeElement> arrange(List<UIKeyframeSheet> sheets, Map<String, Boolean> collapsed, boolean bodyPartsCollapsed)
    {
        List<UIKeyframeElement> elements = new ArrayList<>();
        Map<String, TrackGroup> groups = new LinkedHashMap<>();
        CurveClipTrackCatalog.Context curveContext = null;

        for (UIKeyframeSheet sheet : sheets)
        {
            if (CurveClipTrackCatalog.isCurveSheet(sheet))
            {
                if (curveContext == null)
                {
                    curveContext = CurveClipTrackCatalog.Context.capture();
                }

                arrangeCurveSheet(sheet, curveContext, elements, groups, collapsed);
                continue;
            }

            Form form = sheet.property == null ? null : FormUtils.getForm(sheet.property);
            String path = bodyPath(sheet.id);
            List<UIKeyframeElement> container = elements;
            String prefix = "";

            if (!path.isEmpty())
            {
                for (String index : path.split("/"))
                {
                    prefix = prefix.isEmpty() ? index : prefix + "/" + index;
                    String id = "body:" + prefix;
                    TrackGroup body = groups.get(id);

                    if (body == null)
                    {
                        String name = bodyName(form, prefix);
                        IKey title = () -> name + " · " + L10n.lang("bbs.ui.forms.editor.body_part").get();
                        int color = Colors.HSVtoRGB(Math.floorMod(prefix.hashCode() * 137, 360) / 360F, 0.45F, 0.9F).getRGBColor();
                        body = new TrackGroup(id, title, color, collapsed.getOrDefault(id, bodyPartsCollapsed));
                        groups.put(id, body);
                        container.add(body);
                    }

                    container = body.children;
                }
            }

            KeyframeTrackCatalog.Family family = KeyframeTrackCatalog.family(sheet.id, sheet.isBoneTrack);
            String effect = sheet.property == null && sheet.id.contains(".") ? sheet.id.substring(0, sheet.id.indexOf('.')) : "";

            if (!EffectsClip.CATEGORY_ORDER.contains(effect))
            {
                effect = "";
            }
            TrackPresentation custom = BBSModClient.getTrackPresentations().get(sheet.id);
            String id = prefix + ":" + (custom != null ? custom.groupId() : effect.isEmpty() ? family.id() : "effect:" + effect);
            TrackGroup group = groups.get(id);

            if (group == null)
            {
                IKey title = L10n.lang(custom != null ? custom.groupLabelKey() : effect.isEmpty() ? "bbs.ui.keyframes.track_group." + family.id()
                    : "bbs.ui.camera.panels.effects.group." + effect);
                /* The tracks of the NBT of a mob are many and rarely wanted: the group starts folded */
                group = new TrackGroup(id, title, custom != null ? custom.color() : effect.isEmpty() ? family.color : sheet.color, collapsed.getOrDefault(id, family == KeyframeTrackCatalog.Family.NBT));
                groups.put(id, group);
                container.add(group);
            }

            TrackGroup targetGroup = group;

            if (!effect.isEmpty())
            {
                String subcategory = EffectsClip.getChannelSubcategory(sheet.id);

                if (subcategory != null)
                {
                    String subId = id + ":" + subcategory;
                    TrackGroup subGroup = groups.get(subId);

                    if (subGroup == null)
                    {
                        IKey subTitle = L10n.lang("bbs.ui.camera.panels.effects.subgroup." + subcategory);
                        int subColor = KeyframeTrackCatalog.subcategoryTone(group.color, EffectsClip.getSubcategoryOrderIndex(subcategory));
                        boolean defaultCollapsed = !EffectsClip.isPrimarySubcategory(subcategory);
                        subGroup = new TrackGroup(subId, subTitle, subColor, collapsed.getOrDefault(subId, defaultCollapsed));
                        groups.put(subId, subGroup);
                        group.children.add(subGroup);
                    }

                    targetGroup = subGroup;
                }
            }

            /* The entries of the data tracker go in a group of their own inside the one of the NBT */
            if (NbtTrackId.isDataTrack(sheet.id))
            {
                String subId = id + ":data";
                TrackGroup subGroup = groups.get(subId);

                if (subGroup == null)
                {
                    subGroup = new TrackGroup(subId, L10n.lang("bbs.ui.keyframes.track_group.nbt_data"), group.color, collapsed.getOrDefault(subId, false));
                    subGroup.child = true;
                    groups.put(subId, subGroup);
                    group.children.add(subGroup);
                }

                targetGroup = subGroup;
            }

            if (!sheet.isBoneTrack && family != KeyframeTrackCatalog.Family.ACTIONS)
            {
                sheet.color = effect.isEmpty() ? KeyframeTrackCatalog.color(sheet.id) : KeyframeTrackCatalog.shade(targetGroup.color, sheet.id);
            }

            if (custom != null)
            {
                sheet.color = custom.color();
                sheet.title = L10n.lang(custom.labelKey());
            }

            int repeatAxis = BlockRepeatTracks.axis(sheet);

            if (repeatAxis >= 0 && custom == null)
            {
                targetGroup = repeatGroup(groups, targetGroup, collapsed);
                BlockRepeatTracks.style(sheet, repeatAxis);
            }

            if (custom == null && PathPointSheets.isPoint(sheet))
            {
                targetGroup = pointsGroup(groups, targetGroup, collapsed, sheet);
            }

            sheet.separator = false;
            targetGroup.add(sheet);
        }

        groups.values().forEach(group -> AddonTrackPresentation.order(group.children));
        groups.values().forEach(group -> PathPointSheets.fold(group, collapsed));

        return elements;
    }

    /**
     * The group of the NBT tracks of a mob among the arranged elements, moved right over the appearance one, where the
     * single NBT track is; when no track made the group, an empty one is made.
     */
    public static TrackGroup nbtGroup(List<UIKeyframeElement> elements, Map<String, Boolean> collapsed)
    {
        String id = NBT_GROUP;

        TrackGroup group = findGroup(elements, id);

        if (group == null)
        {
            group = new TrackGroup(id, L10n.lang("bbs.ui.keyframes.track_group." + KeyframeTrackCatalog.Family.NBT.id()),
                KeyframeTrackCatalog.Family.NBT.color, collapsed.getOrDefault(id, true));
        }

        elements.remove(group);

        TrackGroup appearance = findGroup(elements, ":" + KeyframeTrackCatalog.Family.APPEARANCE.id());

        elements.add(Math.max(0, elements.indexOf(appearance)), group);

        return group;
    }

    private static TrackGroup findGroup(List<UIKeyframeElement> elements, String id)
    {
        for (UIKeyframeElement element : elements)
        {
            if (element instanceof TrackGroup group && group.id.equals(id))
            {
                return group;
            }
        }

        return null;
    }

    private static TrackGroup repeatGroup(Map<String, TrackGroup> groups, TrackGroup parent, Map<String, Boolean> collapsed)
    {
        String id = parent.id + BlockRepeatTracks.GROUP_SUFFIX;
        TrackGroup group = groups.get(id);

        if (group == null)
        {
            group = new TrackGroup(id, UIKeys.FORMS_EDITORS_BLOCK_REPEAT_SECTION, BlockRepeatTracks.GROUP_COLOR, collapsed.getOrDefault(id, false));
            groups.put(id, group);
            parent.children.add(group);
        }

        return group;
    }

    private static TrackGroup pointsGroup(Map<String, TrackGroup> groups, TrackGroup parent, Map<String, Boolean> collapsed, UIKeyframeSheet sheet)
    {
        String id = parent.id + PathPointSheets.GROUP_SUFFIX;
        TrackGroup group = groups.get(id);

        if (group == null)
        {
            group = new TrackGroup(id, UIKeys.FORMS_PATH_POINTS, sheet.color, collapsed.getOrDefault(id, false));
            group.icon = Icons.CURVES;
            group.child = true;
            groups.put(id, group);
            parent.children.add(group);
        }

        return group;
    }

    private static void arrangeCurveSheet(
        UIKeyframeSheet sheet,
        CurveClipTrackCatalog.Context context,
        List<UIKeyframeElement> elements,
        Map<String, TrackGroup> groups,
        Map<String, Boolean> collapsed
    )
    {
        Classification classification = CurveClipTrackCatalog.classify(sheet.id, context);
        String catId = ":curve:" + classification.category.id;
        TrackGroup group = groups.get(catId);

        if (group == null)
        {
            IKey title = CurveClipTrackCatalog.getCategoryTitle(classification.category);
            int color = CurveClipTrackCatalog.getCategoryColor(classification.category);

            group = new TrackGroup(catId, title, color, collapsed.getOrDefault(catId, false));
            group.icon = CurveClipTrackCatalog.getCategoryIcon(classification.category);
            groups.put(catId, group);
            elements.add(group);
        }

        TrackGroup targetGroup = group;
        Subcategory subcategory = classification.subcategory;

        if (subcategory != null)
        {
            String subId = catId + ":" + subcategory.id;
            TrackGroup subGroup = groups.get(subId);

            if (subGroup == null)
            {
                IKey subTitle = CurveClipTrackCatalog.getSubcategoryTitle(subcategory);
                int subColor = CurveClipTrackCatalog.getSubcategoryColor(subcategory);

                subGroup = new TrackGroup(subId, subTitle, subColor, collapsed.getOrDefault(subId, false));
                subGroup.icon = CurveClipTrackCatalog.getSubcategoryIcon(subcategory);
                subGroup.child = true;
                groups.put(subId, subGroup);
                group.children.add(subGroup);
            }

            targetGroup = subGroup;
        }

        sheet.color = CurveClipTrackCatalog.getTrackColor(sheet.id, classification);
        sheet.icon(CurveClipTrackCatalog.getTrackIcon(classification));
        sheet.separator = false;
        targetGroup.add(sheet);
    }

    private static String bodyPath(String id)
    {
        StringBuilder path = new StringBuilder();

        for (String segment : id.split("/"))
        {
            if (segment.isEmpty() || !segment.chars().allMatch(Character::isDigit))
            {
                break;
            }
            if (!path.isEmpty())
            {
                path.append('/');
            }
            path.append(segment);
        }

        return path.toString();
    }

    private static String bodyName(Form form, String path)
    {
        while (form != null && !path.equals(FormUtils.getPath(form)))
        {
            form = form.getParentForm();
        }

        if (form != null && form.getParent() instanceof BodyPart part)
        {
            String name = form.trackName.get().isEmpty() ? form.getDisplayName() : form.trackName.get();

            if (name.isEmpty())
            {
                name = form.getFormId();
            }

            name += " [" + path + "]";

            if (!part.bone.get().isEmpty())
            {
                name += " / " + part.bone.get();
            }

            return name;
        }

        return path;
    }

    public void remember()
    {
        remember(this.elements, this.collapsed);
    }

    public void clear()
    {
        this.remember();
        this.elements = List.of();
    }

    public void copyState(UIKeyframeTrackLayout previous)
    {
        previous.remember();
        this.collapsed.putAll(previous.collapsed);
    }

    public List<UIKeyframeElement> organize(List<UIKeyframeSheet> sheets)
    {
        this.remember();
        this.elements = arrange(sheets, this.collapsed);

        return this.elements;
    }
}
