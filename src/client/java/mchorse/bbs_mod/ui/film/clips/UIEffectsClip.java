package mchorse.bbs_mod.ui.film.clips;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.effects.EffectsPropertyEditor;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.film.utils.keyframes.UIFilmKeyframes;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.utils.TreeGuides;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

public class UIEffectsClip extends UIClip<EffectsClip>
{
    public static class EffectGroup
    {
        public final IKey title;
        public final Icon icon;
        public final int color;
        public final List<String> channels;

        public EffectGroup(IKey title, Icon icon, int color, List<String> channels)
        {
            this.title = title;
            this.icon = icon;
            this.color = color;
            this.channels = channels;
        }
    }

    public static final List<EffectGroup> EFFECT_GROUPS = List.of(
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_ABERRATION, Icons.CAMERA, 0xFF8A2BE2, EffectsClip.GROUP_ABERRATION),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_LENS, Icons.SPHERE, 0xFF20B2AA, EffectsClip.GROUP_LENS),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_GRADE, Icons.COLOR, 0xFFFFA500, EffectsClip.GROUP_GRADE),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_BLOOM, Icons.LIGHT, 0xFFFFE066, EffectsClip.GROUP_BLOOM),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_GRADIENT, Icons.COLOR, 0xFF2EB8B8, EffectsClip.GROUP_GRADIENT),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_VIGNETTE, Icons.MATERIAL, 0xFF708090, EffectsClip.GROUP_VIGNETTE),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_GRAIN, Icons.PARTICLE, 0xFFDAA520, EffectsClip.GROUP_GRAIN),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_VHS, Icons.CONSOLE, 0xFF9370DB, EffectsClip.GROUP_VHS),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_VINTAGE, Icons.FILM, 0xFFCD853F, EffectsClip.GROUP_VINTAGE),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_BLUR, Icons.REFRESH, 0xFF4682B4, EffectsClip.GROUP_BLUR),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_DOF, Icons.CAMERA, 0xFF5F9EA0, EffectsClip.GROUP_DOF),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_FOCUS, Icons.FRUSTUM, 0xFF7AB8F5, EffectsClip.GROUP_FOCUS),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_UNDERWATER, Icons.DROP, 0xFF0E7C9C, EffectsClip.GROUP_UNDERWATER),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_RAIN, Icons.DROP, 0xFF00CED1, EffectsClip.GROUP_RAIN),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_HEAT, Icons.SUN, 0xFFFF4500, EffectsClip.GROUP_HEAT),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_LIGHT_LEAK, Icons.LIGHT, 0xFFFFD700, EffectsClip.GROUP_LIGHT_LEAK),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_PIXELATE, Icons.BLOCK, 0xFF66CC66, EffectsClip.GROUP_PIXELATE),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_GLITCH, Icons.CONSOLE, 0xFFFF33AA, EffectsClip.GROUP_GLITCH),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_CRT, Icons.CAMERA, 0xFF44AA88, EffectsClip.GROUP_CRT),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_HALFTONE, Icons.PARTICLE, 0xFFEE8844, EffectsClip.GROUP_HALFTONE),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_CARTOON, Icons.MATERIAL, 0xFFFF9F5A, EffectsClip.GROUP_CARTOON),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_OUTLINE, Icons.POSE, 0xFFA0B0C0, EffectsClip.GROUP_OUTLINE),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_SORT, Icons.GRAPH, 0xFFE066C2, EffectsClip.GROUP_SORT),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_SWIRL, Icons.REFRESH, 0xFF3FA7D6, EffectsClip.GROUP_SWIRL),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_SPEEDLINES, Icons.SHARD, 0xFF66CCFF, EffectsClip.GROUP_SPEEDLINES),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_COLOR, Icons.COLOR, 0xFFDC143C, EffectsClip.GROUP_COLOR),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_LETTERBOX, Icons.FILM, 0xFF2F4F4F, EffectsClip.GROUP_LETTERBOX),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_EYE, Icons.VISIBLE, 0xFFBA55D3, EffectsClip.GROUP_EYE),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_IMPACT, Icons.SHARD, 0xFFFF2442, EffectsClip.GROUP_IMPACT)
    );

    private final Set<String> expandedGroupIds = new HashSet<>();

    private EffectsPropertyEditor properties;
    public UIKeyframeEditor keyframes;
    public UIButton edit;
    public UISection effectsSection;

    public UIEffectsClip(EffectsClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    public static void offerEffectsGroups(UIContext context, Set<String> existingCategories, Consumer<EffectGroup> callback)
    {
        EffectsClipTrackCatalog.offerEffectsGroups(context, existingCategories, callback);
    }

    public static void offerEffectsKeys(UIContext context, List<String> existing, Consumer<String> callback)
    {
        EffectsClipTrackCatalog.offerEffectsKeys(context, existing, callback);
    }

    public static IKey getTrackTitle(String channelId)
    {
        return EffectsClipTrackCatalog.getTrackTitle(channelId);
    }

    public static Icon getTrackIcon(String channelId)
    {
        return EffectsClipTrackCatalog.getTrackIcon(channelId);
    }

    public static int getTrackColor(String channelId)
    {
        return EffectsClipTrackCatalog.getTrackColor(channelId);
    }

    @Override
    protected void registerUI()
    {
        super.registerUI();
        this.properties = new EffectsPropertyEditor(this.clip, this.editor, this::fillData);

        this.keyframes = UIClip.inspect(new UIKeyframeEditor((consumer) -> new UIFilmKeyframes(this.editor, consumer)), this.editor);
        this.keyframes.view.backgroundRenderer((context) ->
        {
            UIReplaysEditor.renderBackground(context, this.keyframes.view, (Clips) this.clip.getParent(), this.clip.tick.get());
        });
        this.keyframes.view.duration(() -> this.clip.duration.get());
        this.keyframes.setUndoId("effects_keyframes");

        this.keyframes.view.context((menu) ->
        {
            menu.action(Icons.ADD, UIKeys.CAMERA_PANELS_EFFECTS_ADD_GROUP, () ->
            {
                this.openEffectsPicker(UIEffectsPickerOverlayPanel.Tab.EFFECTS);
            }).order(-4);

            menu.action(Icons.MORE, UIKeys.CAMERA_PANELS_EFFECTS_ADD_CHANNEL, () ->
            {
                this.openEffectsPicker(UIEffectsPickerOverlayPanel.Tab.CHANNELS);
            }).order(-3);

            int mouseY = this.getContext().mouseY;
            UIKeyframeSheet sheet = this.keyframes.view.getDopeSheet().getSheet(mouseY);

            if (sheet == null)
            {
                UIKeyframeGroup group = this.keyframes.view.getDopeSheet().getGroup(mouseY);

                if (group != null)
                {
                    sheet = this.findFirstSheet(group);
                }
            }

            if (sheet != null)
            {
                UIKeyframeSheet targetSheet = sheet;

                menu.action(Icons.REMOVE, UIKeys.CAMERA_PANELS_EFFECTS_REMOVE, Colors.RED, () ->
                {
                    this.removeEffectCategory(targetSheet);
                });
            }
        });

        this.edit = new UIButton(UIKeys.CAMERA_PANELS_EDIT_KEYFRAMES, (b) ->
        {
            this.properties.animate();
            this.editor.embedView(this.keyframes);
            this.keyframes.view.resetView();
            this.keyframes.view.getGraph().clearSelection();
        });
        this.edit.keys().register(Keys.FORMS_EDIT, () -> this.edit.clickItself());
    }

    private void openEffectsPicker(UIEffectsPickerOverlayPanel.Tab initialTab)
    {
        List<String> existing = new ArrayList<>();

        for (KeyframeChannel<?> channel : this.clip.channels.getAllKeyframeChannels())
        {
            existing.add(channel.getId());
        }

        EffectsClipTrackCatalog.offerEffectsPicker(
            this.getContext(),
            initialTab,
            existing,
            this::addGroupChannels,
            this::removeGroupChannels,
            this::addSingleChannel,
            this::removeSingleChannel
        );
    }

    private void addGroupChannels(EffectGroup group)
    {
        BaseValue.edit(this.clip, (clip) ->
        {
            for (String channelId : group.channels)
            {
                if (clip.channels.get(channelId) == null)
                {
                    if (EffectsClip.isColorChannelId(channelId))
                    {
                        clip.channels.addChannel(channelId, KeyframeFactories.COLOR);
                    }
                    else
                    {
                        clip.channels.addChannel(channelId, KeyframeFactories.DOUBLE);
                    }
                }
            }
        });

        this.fillData();
    }

    private void removeGroupChannels(EffectGroup group)
    {
        BaseValue.edit(this.clip, (clip) ->
        {
            for (String channelId : group.channels)
            {
                KeyframeChannel<?> channel = (KeyframeChannel<?>) clip.channels.get(channelId);

                if (channel != null)
                {
                    clip.channels.removeChannel(channel);
                }

                KeyframeChannel<?> staticChannel = (KeyframeChannel<?>) clip.staticValues.get(channelId);

                if (staticChannel != null)
                {
                    clip.staticValues.removeChannel(staticChannel);
                }
            }
        });

        this.fillData();
    }

    private void addSingleChannel(String channelId)
    {
        if (this.clip.channels.get(channelId) == null)
        {
            if (EffectsClip.isColorChannelId(channelId))
            {
                this.clip.channels.addChannel(channelId, KeyframeFactories.COLOR);
            }
            else
            {
                this.clip.channels.addChannel(channelId, KeyframeFactories.DOUBLE);
            }
        }

        this.fillData();
    }

    private void removeSingleChannel(String channelId)
    {
        BaseValue.edit(this.clip, (clip) ->
        {
            KeyframeChannel<?> channel = (KeyframeChannel<?>) clip.channels.get(channelId);

            if (channel != null)
            {
                clip.channels.removeChannel(channel);
            }

            KeyframeChannel<?> staticChannel = (KeyframeChannel<?>) clip.staticValues.get(channelId);

            if (staticChannel != null)
            {
                clip.staticValues.removeChannel(staticChannel);
            }
        });

        this.fillData();
    }

    private UIKeyframeSheet findFirstSheet(UIKeyframeGroup group)
    {
        for (UIKeyframeElement child : group.children)
        {
            if (child instanceof UIKeyframeSheet childSheet)
            {
                return childSheet;
            }
            if (child instanceof UIKeyframeGroup childGroup)
            {
                UIKeyframeSheet nested = this.findFirstSheet(childGroup);

                if (nested != null)
                {
                    return nested;
                }
            }
        }

        return null;
    }

    private void removeEffectCategory(UIKeyframeSheet sheet)
    {
        String category = EffectsClip.getChannelCategory(sheet.channel.getId());

        if ("other".equals(category))
        {
            this.clip.channels.removeChannel(sheet.channel);
            this.fillData();

            return;
        }

        BaseValue.edit(this.clip, (clip) ->
        {
            for (KeyframeChannel<?> channel : new ArrayList<>(clip.channels.getAllKeyframeChannels()))
            {
                if (category.equals(EffectsClip.getChannelCategory(channel.getId())))
                {
                    clip.channels.removeChannel(channel);
                }
            }

            for (KeyframeChannel<?> channel : new ArrayList<>(clip.staticValues.getAllKeyframeChannels()))
            {
                if (category.equals(EffectsClip.getChannelCategory(channel.getId())))
                {
                    clip.staticValues.removeChannel(channel);
                }
            }
        });

        this.fillData();
    }

    private UIKeyframeSheet createKeyframeSheet(KeyframeChannel<?> channel, boolean separator)
    {
        int color = getTrackColor(channel.getId());
        Icon icon = getTrackIcon(channel.getId());
        IKey title = getTrackTitle(channel.getId());

        UIKeyframeSheet sheet = new UIKeyframeSheet(channel.getId(), title, color, separator, channel, null);

        sheet.icon(icon);

        return sheet;
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.effectsSection = new UISection(UIKeys.CAMERA_PANELS_KEYFRAMES, this.edit);
        this.panels.add(this.effectsSection);
        for (UISection section : this.properties.sections)
        {
            this.panels.add(section);
        }
    }

    @Override
    public void fillData()
    {
        super.fillData();
        this.properties.fill();

        if (this.keyframes.view.getDopeSheet() != null)
        {
            Set<String> currentExpanded = this.keyframes.view.getDopeSheet().getExpandedPoseTabIds();

            if (!currentExpanded.isEmpty())
            {
                this.expandedGroupIds.addAll(currentExpanded);
            }
        }

        this.keyframes.view.removeAllSheets();

        Map<String, List<KeyframeChannel<?>>> channelsByCategory = new LinkedHashMap<>();

        for (KeyframeChannel<?> channel : this.clip.channels.getAllKeyframeChannels())
        {
            String category = EffectsClip.getChannelCategory(channel.getId());

            channelsByCategory.computeIfAbsent(category, (k) -> new ArrayList<>()).add(channel);
        }

        List<String> categories = new ArrayList<>(channelsByCategory.keySet());

        categories.sort((a, b) -> Integer.compare(EffectsClip.getCategoryOrderIndex(a), EffectsClip.getCategoryOrderIndex(b)));

        List<UIKeyframeSheet> allSheets = new ArrayList<>();
        Map<UIKeyframeSheet, List<UIKeyframeSheet>> poseTabs = new HashMap<>();
        Map<UIKeyframeSheet, TreeGuides.Meta> poseTabMetas = new HashMap<>();
        String lastCategory = null;

        for (String category : categories)
        {
            List<KeyframeChannel<?>> catChannels = channelsByCategory.get(category);

            catChannels.sort((a, b) -> Integer.compare(EffectsClip.getChannelOrderIndex(a.getId()), EffectsClip.getChannelOrderIndex(b.getId())));

            if (catChannels.isEmpty())
            {
                continue;
            }

            boolean separator = lastCategory != null && !lastCategory.equals(category);
            lastCategory = category;

            KeyframeChannel<?> primary = catChannels.get(0);
            boolean hasSubcategories = EffectsClip.getChannelSubcategory(primary.getId()) != null;

            if (hasSubcategories)
            {
                for (int i = 0; i < catChannels.size(); i++)
                {
                    allSheets.add(this.createKeyframeSheet(catChannels.get(i), i == 0 && separator));
                }

                continue;
            }

            UIKeyframeSheet primarySheet = this.createKeyframeSheet(primary, separator);

            allSheets.add(primarySheet);

            if (catChannels.size() > 1)
            {
                List<UIKeyframeSheet> childSheets = new ArrayList<>();

                for (int i = 1; i < catChannels.size(); i++)
                {
                    KeyframeChannel<?> childChannel = catChannels.get(i);
                    UIKeyframeSheet childSheet = this.createKeyframeSheet(childChannel, false);

                    childSheets.add(childSheet);
                    poseTabMetas.put(childSheet, new TreeGuides.Meta(1, 0, i == catChannels.size() - 1));
                }

                poseTabs.put(primarySheet, childSheets);
                allSheets.addAll(childSheets);
            }
        }

        for (UIKeyframeSheet sheet : allSheets)
        {
            this.keyframes.view.addSheet(sheet);
        }

        this.keyframes.view.organizeTracks();
        this.keyframes.view.getDopeSheet().configurePoseTabs(poseTabs, poseTabMetas, this.expandedGroupIds);
    }

    @Override
    public void applyUndoData(MapType data)
    {
        if (data.getString("embed").equals("effects"))
        {
            this.editor.embedView(this.keyframes);
            this.keyframes.view.resetView();
        }

        super.applyUndoData(data);
    }

    @Override
    public void collectUndoData(MapType data)
    {
        if (this.keyframes.hasParent())
        {
            data.putString("embed", "effects");
        }

        super.collectUndoData(data);
    }

    @Override
    public UIKeyframeEditor getKeyframeEmbedEditor()
    {
        return this.keyframes;
    }
}
