package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.camera.clips.effects.EffectsParameters;
import mchorse.bbs_mod.camera.values.ValueChannels;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.clips.UIEffectsClip;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.KeyframeTrackCatalog;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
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
    private final Map<String, UIToggle> toggles = new LinkedHashMap<>();
    private final UIToggle animated;
    private final UITrackpad intensity;
    private final UITrackpad seed;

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
        this.intensity = new UITrackpad(value -> this.editor.editMultiple(this.clip.intensity, target -> target.set(value))).limit(0D, 1D);
        this.seed = new UITrackpad(value -> this.editor.editMultiple(this.clip.seed, target -> target.set(value.intValue()))).integer();
        this.sections.add(new UISection(UIKeys.C_CLIP.get("bbs:effects"), this.animated,
            UI.label(UIKeys.EFFECT_PROPERTIES.get("intensity")), this.intensity,
            UI.label(UIKeys.EFFECT_PROPERTIES.get("seed")), this.seed));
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
        }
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
        this.intensity.setValue(this.clip.intensity.get());
        this.seed.setValue(this.clip.seed.get());
        this.numbers.forEach((id, field) -> field.setValue(this.sample(id, EffectsParameters.neutral(id))));
        this.colors.forEach((id, field) -> field.setColor(this.sample(id, Color.rgba(EffectsParameters.neutralColor(id))).getARGBColor()));
        this.toggles.forEach((id, field) -> field.setValue(this.clip.isGroupEnabled(id)
            && this.clip.activeValues().getAllKeyframeChannels().stream().anyMatch(channel -> !channel.isEmpty() && EffectsClip.getChannelCategory(channel.getId()).equals(id))));
    }
}
