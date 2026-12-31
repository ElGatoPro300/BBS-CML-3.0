package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.camera.clips.effects.EffectsClip.EffectFamily;
import mchorse.bbs_mod.camera.clips.effects.EffectsParameters;
import mchorse.bbs_mod.camera.values.ValueChannels;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.clips.EffectsClipTrackCatalog;
import mchorse.bbs_mod.ui.film.clips.UIEffectsClip;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIAnchorKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.utils.KeyframeTrackCatalog;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/** Direct effect controls; all mutations use the film editor transaction boundary. */
public final class EffectsPropertyEditor
{
    public final List<UISection> sections = new ArrayList<>();
    private final EffectsClip clip;
    private final IUIClipsDelegate editor;
    private final Runnable refresh;
    private final Map<String, UITrackpad> numbers = new LinkedHashMap<>();
    private final Map<String, UIColor> colors = new LinkedHashMap<>();
    private final Map<String, UICirculate> choices = new LinkedHashMap<>();
    private final Map<String, UIToggle> toggles = new LinkedHashMap<>();
    private final List<EffectSectionEntry> effectSections = new ArrayList<>();
    private final UIToggle animated;
    private final UIToggle relativeSizes;
    private final UITrackpad intensity;
    private final UITrackpad seed;
    private final UITextbox search;
    private final UICirculate familyFilter;
    private final UIToggle onlyActive;

    public EffectsPropertyEditor(EffectsClip clip, IUIClipsDelegate editor, Runnable refresh)
    {
        this.clip = clip;
        this.editor = editor;
        this.refresh = refresh;
        this.animated = new UIToggle(UIKeys.FORMS_EDITORS_GENERAL_ANIMATABLE, button ->
        {
            this.edit(target -> this.changeMode(target, button.getValue()));
            this.refresh.run();
        });
        this.relativeSizes = new UIToggle(UIKeys.CAMERA_PANELS_EFFECTS_RELATIVE_SIZES, button -> this.editor.editMultiple(this.clip.relativeSizes, target -> target.set(button.getValue())));
        this.relativeSizes.tooltip(UIKeys.CAMERA_PANELS_EFFECTS_RELATIVE_SIZES_TOOLTIP);
        this.intensity = new UITrackpad(value -> this.editor.editMultiple(this.clip.intensity, target -> target.set(value))).limit(0D, 1D);
        this.seed = new UITrackpad(value -> this.editor.editMultiple(this.clip.seed, target -> target.set(value.intValue()))).integer();
        this.search = new UITextbox(100, text -> this.applyFilter());
        this.search.placeholder(UIKeys.GENERAL_SEARCH);
        this.familyFilter = new UICirculate(button -> this.applyFilter());
        this.familyFilter.addLabel(UIKeys.EFFECTS_PICKER_FAMILY_ALL);
        for (EffectFamily family : EffectFamily.values())
        {
            this.familyFilter.addLabel(EffectsClipTrackCatalog.getFamilyTitle(family));
        }
        this.onlyActive = new UIToggle(UIKeys.EFFECTS_INSPECTOR_ONLY_ACTIVE, button -> this.applyFilter());
        this.sections.add(new UISection(UIKeys.C_CLIP.get("bbs:effects"), this.animated,
            UI.label(UIKeys.EFFECT_PROPERTIES.get("intensity")), this.intensity,
            UI.label(UIKeys.EFFECT_PROPERTIES.get("seed")), this.seed, this.relativeSizes,
            this.search, this.familyFilter, this.onlyActive));
        for (UIEffectsClip.EffectGroup group : UIEffectsClip.EFFECT_GROUPS)
        {
            String category = EffectsClip.getChannelCategory(group.channels.get(0));
            UIToggle enabled = new UIToggle(UIKeys.CAMERA_PANELS_ENABLED, button ->
            {
                this.edit(target ->
                {
                    ((ValueBoolean) target.groups.get(category)).set(button.getValue());
                    if (button.getValue())
                    {
                        for (String id : group.channels)
                        {
                            this.ensureDefault(target.activeValues(), id);
                        }
                    }
                });
                this.refresh.run();
            });
            this.toggles.put(category, enabled);
            UISection section = new UISection(group.title, enabled);
            section.accent(group.color, group.channels.size());
            boolean hasSubcategories = !group.channels.isEmpty() && EffectsClip.getChannelSubcategory(group.channels.get(0)) != null;
            if (hasSubcategories)
            {
                Map<String, List<String>> subGroups = new LinkedHashMap<>();
                for (String id : group.channels)
                {
                    String sub = EffectsClip.getChannelSubcategory(id);
                    subGroups.computeIfAbsent(sub == null ? "base" : sub, k -> new ArrayList<>()).add(id);
                }
                for (Map.Entry<String, List<String>> entry : subGroups.entrySet())
                {
                    String sub = entry.getKey();
                    List<String> subChannels = entry.getValue();
                    UISection subSection = new UISection(L10n.lang("bbs.ui.camera.panels.effects.subgroup." + sub));
                    int subColor = KeyframeTrackCatalog.subcategoryTone(group.color, EffectsClip.getSubcategoryOrderIndex(sub));
                    subSection.accent(subColor, subChannels.size());
                    subSection.setExpanded(EffectsClip.isPrimarySubcategory(sub));
                    for (String id : subChannels)
                    {
                        this.addChannelField(subSection, id);
                    }
                    section.addFields(subSection);
                }
            }
            else
            {
                for (String id : group.channels)
                {
                    this.addChannelField(section, id);
                }
            }
            if (group.channels == EffectsClip.GROUP_FOCUS)
            {
                this.addFocusTarget(section);
            }
            else if (group.channels == EffectsClip.GROUP_BLOOM)
            {
                section.addFields(new UIButton(UIKeys.CAMERA_PANELS_EFFECTS_BLOOM_DIRT_TEXTURE, button ->
                    UITexturePicker.open(button.getContext(), this.clip.dirtTexture.get(),
                        link -> this.editor.editMultiple(this.clip.dirtTexture, target -> target.set(link)))));
            }
            section.addFields(new UIButton(UIKeys.EFFECT_PROPERTIES.get("reset"), button ->
            {
                this.edit(target ->
                {
                    for (String id : group.channels)
                    {
                        if (EffectsClip.isColorChannelId(id))
                        {
                            this.put(target, id, Color.rgba(EffectsParameters.neutralColor(id)), KeyframeFactories.COLOR);
                        }
                        else
                        {
                            this.put(target, id, EffectsParameters.neutral(id), KeyframeFactories.DOUBLE);
                        }
                    }
                });
                this.refresh.run();
            }));
            this.sections.add(section);
            this.effectSections.add(new EffectSectionEntry(group, category, EffectsClip.getCategoryFamily(category), section));
        }
    }

    /** An actor, or a bone of it, that stays in focus wherever it goes. */
    private void addFocusTarget(UISection section)
    {
        UIButton actor = new UIButton(UIKeys.CAMERA_PANELS_EFFECTS_FOCUS_ACTOR, button ->
        {
            UIFilmPanel panel = button.getParent(UIFilmPanel.class);

            if (panel != null)
            {
                UIAnchorKeyframeFactory.displayActors(button.getContext(), panel.getController().getEntities(), this.clip.focusActor.get(),
                    index -> this.editor.editMultiple(this.clip.focusActor, target -> target.set(index)));
            }
        });
        UIButton bone = new UIButton(UIKeys.GENERIC_KEYFRAMES_ANCHOR_PICK_ATTACHMENT, button ->
            UIAnchorKeyframeFactory.displayAttachments(button.getParent(UIFilmPanel.class), this.clip.focusActor.get(), this.clip.focusBone.get(),
                attachment -> this.editor.editMultiple(this.clip.focusBone, target -> target.set(attachment))));

        actor.tooltip(UIKeys.CAMERA_PANELS_EFFECTS_FOCUS_ACTOR_TOOLTIP);
        section.addFields(actor, bone);
    }

    private void addChannelField(UISection section, String id)
    {
        section.addFields(UI.label(UIEffectsClip.getTrackTitle(id)));
        if (EffectsClip.isColorChannelId(id))
        {
            UIColor field = new UIColor(value -> this.write(id, Color.rgba(value), KeyframeFactories.COLOR)).withAlpha();
            this.colors.put(id, field);
            section.addFields(field);
        }
        else if (EffectsParameters.isChoice(id))
        {
            UICirculate field = new UICirculate((button) -> this.write(id, (double) button.getValue(), KeyframeFactories.DOUBLE));

            EffectsClipTrackCatalog.getChoices(id).forEach(field::addLabel);
            this.choices.put(id, field);
            section.addFields(field);
        }
        else
        {
            UITrackpad field = new UITrackpad(value -> this.write(id, value, KeyframeFactories.DOUBLE))
                .limit(EffectsParameters.min(id), EffectsParameters.max(id));
            this.numbers.put(id, field);
            section.addFields(field);
        }
    }

    private void edit(Consumer<EffectsClip> mutation)
    {
        this.editor.editMultiple(this.clip.channels, values ->
        {
            if (values.getParent() instanceof EffectsClip target)
            {
                BaseValue.edit(target, mutation);
            }
        });
    }

    private void ensureDefault(ValueChannels values, String id)
    {
        if (EffectsClip.isColorChannelId(id))
        {
            this.seed(values, id, Color.rgba(EffectsParameters.neutralColor(id)), KeyframeFactories.COLOR);
        }
        else
        {
            this.seed(values, id, EffectsParameters.neutral(id), KeyframeFactories.DOUBLE);
        }
    }

    @SuppressWarnings("unchecked")
    private <T> void seed(ValueChannels values, String id, T value, IKeyframeFactory<T> factory)
    {
        KeyframeChannel<T> channel = (KeyframeChannel<T>) values.get(id);
        if (channel == null)
        {
            channel = values.addChannel(id, factory);
        }
        if (channel.isEmpty())
        {
            channel.insert(0F, value);
        }
    }

    private <T> void write(String id, T value, IKeyframeFactory<T> factory)
    {
        this.edit(target -> this.put(target, id, value, factory));
        String category = EffectsClip.getChannelCategory(id);
        this.toggles.get(category).setValue(this.clip.isGroupEnabled(category));
    }

    @SuppressWarnings("unchecked")
    private <T> void put(EffectsClip target, String id, T value, IKeyframeFactory<T> factory)
    {
        ValueChannels values = target.activeValues();
        KeyframeChannel<T> channel = (KeyframeChannel<T>) values.get(id);
        if (channel == null)
        {
            channel = values.addChannel(id, factory);
        }
        channel.insert(target.animated.get() ? this.editor.getCursor() - target.tick.get() : 0F, factory.copy(value));
    }

    private void changeMode(EffectsClip target, boolean enabled)
    {
        if (target.animated.get() == enabled)
        {
            return;
        }
        ValueChannels source = target.activeValues();
        ValueChannels destination = enabled ? target.channels : target.staticValues;
        float tick = target.animated.get() ? this.editor.getCursor() - target.tick.get() : 0F;
        if (!enabled)
        {
            destination.removeAll();
        }
        for (KeyframeChannel<?> channel : source.getAllKeyframeChannels())
        {
            this.copySample(destination, channel, tick, enabled);
        }
        target.animated.set(enabled);
    }

    @SuppressWarnings("unchecked")
    private <T> void copySample(ValueChannels destination, KeyframeChannel<T> source, float tick, boolean preserve)
    {
        if (source.isEmpty())
        {
            return;
        }
        KeyframeChannel<T> channel = (KeyframeChannel<T>) destination.get(source.getId());
        if (channel == null)
        {
            channel = destination.addChannel(source.getId(), source.getFactory());
        }
        if (!preserve || channel.isEmpty())
        {
            channel.insert(0F, source.getFactory().copy(source.interpolate(tick, null)));
        }
    }

    @SuppressWarnings("unchecked")
    private <T> T sample(String id, T fallback)
    {
        KeyframeChannel<T> channel = (KeyframeChannel<T>) this.clip.activeValues().get(id);
        return channel == null || channel.isEmpty() ? fallback
            : channel.interpolate(this.clip.animated.get() ? this.editor.getCursor() - this.clip.tick.get() : 0F, fallback);
    }

    public void animate()
    {
        this.edit(target -> this.changeMode(target, true));
        this.refresh.run();
    }

    public void fill()
    {
        this.animated.setValue(this.clip.animated.get());
        this.relativeSizes.setValue(this.clip.relativeSizes.get());
        this.intensity.setValue(this.clip.intensity.get());
        this.seed.setValue(this.clip.seed.get());
        this.numbers.forEach((id, field) -> field.setValue(this.sample(id, EffectsParameters.neutral(id))));
        this.choices.forEach((id, field) -> field.setValue((int) Math.round(this.sample(id, 0D))));
        this.colors.forEach((id, field) -> field.setColor(this.sample(id, Color.rgba(EffectsParameters.neutralColor(id))).getARGBColor()));
        this.toggles.forEach((id, field) -> field.setValue(this.isCategoryActive(id)));
        this.applyFilter();
    }

    private boolean isCategoryActive(String category)
    {
        return this.clip.isGroupEnabled(category)
            && this.clip.activeValues().getAllKeyframeChannels().stream()
                .anyMatch(channel -> !channel.isEmpty() && EffectsClip.getChannelCategory(channel.getId()).equals(category));
    }

    private void applyFilter()
    {
        String rawQuery = this.search.getText();
        String needle = rawQuery == null ? "" : rawQuery.trim().toLowerCase(Locale.ROOT);
        int familyIdx = this.familyFilter.getValue();
        EffectFamily selectedFamily = familyIdx > 0 && familyIdx <= EffectFamily.values().length
            ? EffectFamily.values()[familyIdx - 1]
            : null;
        boolean activeOnly = this.onlyActive.getValue();
        UIElement parent = null;

        for (EffectSectionEntry entry : this.effectSections)
        {
            boolean visible = true;

            if (selectedFamily != null && entry.family != selectedFamily)
            {
                visible = false;
            }

            if (visible && activeOnly && !this.isCategoryActive(entry.category))
            {
                visible = false;
            }

            if (visible && !needle.isEmpty() && !this.matchesEntry(entry, needle))
            {
                visible = false;
            }

            entry.section.setVisible(visible);

            if (parent == null)
            {
                parent = entry.section.getParent();
            }
        }

        if (parent != null)
        {
            parent.resize();
        }
    }

    private boolean matchesEntry(EffectSectionEntry entry, String needle)
    {
        if (entry.group.title.get().toLowerCase(Locale.ROOT).contains(needle)
            || EffectsClipTrackCatalog.getFamilyTitle(entry.family).get().toLowerCase(Locale.ROOT).contains(needle))
        {
            return true;
        }

        for (String channelId : entry.group.channels)
        {
            if (channelId.toLowerCase(Locale.ROOT).contains(needle)
                || UIEffectsClip.getTrackTitle(channelId).get().toLowerCase(Locale.ROOT).contains(needle))
            {
                return true;
            }
        }

        return false;
    }

    private static final class EffectSectionEntry
    {
        final UIEffectsClip.EffectGroup group;
        final String category;
        final EffectFamily family;
        final UISection section;

        EffectSectionEntry(UIEffectsClip.EffectGroup group, String category, EffectFamily family, UISection section)
        {
            this.group = group;
            this.category = category;
            this.family = family;
            this.section = section;
        }
    }
}
