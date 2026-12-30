package mchorse.bbs_mod.ui.text;

import mchorse.bbs_mod.text.style.TextStyleField;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Color;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The controls of the style of a text, a section for each group, for whatever stores it. */
public final class UITextStyle
{
    private final Access access;
    private final Map<String, UISection> sections = new LinkedHashMap<>();
    private final List<Runnable> fillers = new ArrayList<>();

    public interface Access
    {
        <T> T read(TextStyleField<T> field);

        <T> void write(TextStyleField<T> field, T value);
    }

    public UITextStyle(Collection<TextStyleField<?>> fields, Access access)
    {
        this.access = access;

        for (TextStyleField<?> field : fields)
        {
            this.sections.computeIfAbsent(field.group, (group) -> new UISection(TextStyleTracks.group(group)));
            this.addControl(field);
        }
    }

    /** Takes the controls out of their sections. */
    public List<UIElement> takeControls()
    {
        List<UIElement> controls = new ArrayList<>();

        for (UISection section : this.sections.values())
        {
            for (IUIElement child : section.fields.getChildren())
            {
                controls.add((UIElement) child);
            }

            section.fields.removeAll();
        }

        return controls;
    }

    public Collection<UISection> getSections()
    {
        return this.sections.values();
    }

    public void fill()
    {
        this.fillers.forEach(Runnable::run);
    }

    @SuppressWarnings("unchecked")
    private void addControl(TextStyleField<?> field)
    {
        UISection section = this.sections.get(field.group);

        switch (field.kind)
        {
            case NUMBER -> this.addNumber(section, (TextStyleField<Float>) field);
            case COLOR -> this.addColor(section, (TextStyleField<Color>) field);
            case FLAG -> this.addFlag(section, (TextStyleField<Boolean>) field);
            case OPTION -> this.addOption(section, (TextStyleField<Integer>) field);
        }
    }

    private void addNumber(UISection section, TextStyleField<Float> field)
    {
        UITrackpad trackpad = new UITrackpad((value) -> this.access.write(field, value.floatValue()));

        trackpad.limit(field.min, field.max).values(0.1F, 0.01F, 1F).increment(0.5F);
        section.addFields(UI.labelRow(TextStyleTracks.label(field), trackpad));
        this.fillers.add(() -> trackpad.setValue(this.access.read(field)));
    }

    private void addColor(UISection section, TextStyleField<Color> field)
    {
        UIColor color = new UIColor((value) -> this.access.write(field, Color.rgba(value))).withAlpha();

        section.addFields(UI.labelRow(TextStyleTracks.label(field), color));
        this.fillers.add(() -> color.setColor(this.access.read(field).getARGBColor()));
    }

    private void addFlag(UISection section, TextStyleField<Boolean> field)
    {
        UIToggle toggle = new UIToggle(TextStyleTracks.label(field), (button) -> this.access.write(field, button.getValue()));

        section.addFields(toggle);
        this.fillers.add(() -> toggle.setValue(this.access.read(field)));
    }

    private void addOption(UISection section, TextStyleField<Integer> field)
    {
        UICirculate circulate = new UICirculate((button) -> this.access.write(field, button.getValue()));

        for (int i = 0; i < field.options.size(); i++)
        {
            circulate.addLabel(TextStyleTracks.option(field, i));
        }

        section.addFields(UI.labelRow(TextStyleTracks.label(field), circulate));
        this.fillers.add(() -> circulate.setValue(this.access.read(field)));
    }
}
