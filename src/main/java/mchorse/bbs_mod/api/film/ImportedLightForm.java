package mchorse.bbs_mod.api.film;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.utils.colors.Color;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;

/**
 * A form that stands for the light of another program, and where its properties come from. The importer reads the light at
 * every frame: a property that does not change is set in the form, and one that does gets keyframes. The place, the
 * visibility and the name of the form are of the importer.
 */
public final class ImportedLightForm
{
    /**
     * A number that goes from one keyframe to the next one.
     *
     * @param angle whether it is in degrees, so from 359 to 1 it goes on to 361
     */
    public record Amount(BaseValueBasic<Float> property, ToDoubleFunction<ImportedLight> source, double tolerance, boolean angle)
    {}

    /** A color that goes from one keyframe to the next one. */
    public record Tint(ValueColor property, Function<ImportedLight, Color> source)
    {}

    /** A value that jumps at each keyframe. */
    public record Choice<T>(BaseValueBasic<T> property, Function<ImportedLight, T> source)
    {}

    private final Form form;
    private final List<Amount> amounts = new ArrayList<>();
    private final List<Tint> tints = new ArrayList<>();
    private final List<Choice<?>> choices = new ArrayList<>();

    public ImportedLightForm(Form form)
    {
        this.form = Objects.requireNonNull(form, "Form");
    }

    /** @param tolerance how far the keyframes may be from the light, in the units of the property */
    public ImportedLightForm amount(BaseValueBasic<Float> property, ToDoubleFunction<ImportedLight> source, double tolerance)
    {
        this.amounts.add(new Amount(property, source, tolerance, false));

        return this;
    }

    /** The same for an angle in degrees, which takes the short way from one keyframe to the next one. */
    public ImportedLightForm angle(BaseValueBasic<Float> property, ToDoubleFunction<ImportedLight> source, double tolerance)
    {
        this.amounts.add(new Amount(property, source, tolerance, true));

        return this;
    }

    public ImportedLightForm color(ValueColor property)
    {
        return this.color(property, ImportedLight::color);
    }

    /** @param source what the color of the property is, for a form that lights with it in another way */
    public ImportedLightForm color(ValueColor property, Function<ImportedLight, Color> source)
    {
        this.tints.add(new Tint(property, source));

        return this;
    }

    public <T> ImportedLightForm choice(BaseValueBasic<T> property, Function<ImportedLight, T> source)
    {
        this.choices.add(new Choice<>(property, source));

        return this;
    }

    public Form getForm()
    {
        return this.form;
    }

    public List<Amount> getAmounts()
    {
        return List.copyOf(this.amounts);
    }

    public List<Tint> getColors()
    {
        return List.copyOf(this.tints);
    }

    public List<Choice<?>> getChoices()
    {
        return List.copyOf(this.choices);
    }
}
