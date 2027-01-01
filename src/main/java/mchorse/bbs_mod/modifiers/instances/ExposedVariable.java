package mchorse.bbs_mod.modifiers.instances;

import java.util.List;

/**
 * Descriptor of one variable a modifier type exposes to rules and formulas.
 * The formula name is {@code var.<id>}.
 *
 * <ul>
 *   <li>{@link Kind#CONTEXT}: read-only facts (e.g. {@code index}, {@code count}).</li>
 *   <li>{@link Kind#INSTANCE}: per-instance values a rule may override (e.g. the
 *       opacity of a copy); {@code defaultValue} is what the type's basic
 *       parameters produce when no rule applies.</li>
 * </ul>
 *
 * @param id             stable identifier (dotted, no spaces)
 * @param enumOptions    option ids for {@link ValueType#ENUM} (value = option index), else empty
 * @param nameKey        localization key of the display name
 * @param descriptionKey localization key of the one-line description
 */
public record ExposedVariable(
    String id,
    Kind kind,
    ValueType type,
    double defaultValue,
    List<String> enumOptions,
    String nameKey,
    String descriptionKey
)
{
    public enum Kind
    {
        CONTEXT,
        INSTANCE
    }

    public enum ValueType
    {
        FLOAT,
        INT,
        BOOL,
        COLOR,
        ENUM,
        /** A set of members (the bones of a Limbs modifier); only rules over targets use it. */
        SET
    }

    public static final String NAMESPACE = "var.";

    public static ExposedVariable context(String id, ValueType type, String nameKey, String descriptionKey)
    {
        return new ExposedVariable(id, Kind.CONTEXT, type, 0D, List.of(), nameKey, descriptionKey);
    }

    public static ExposedVariable instance(
        String id,
        ValueType type,
        double defaultValue,
        String nameKey,
        String descriptionKey
    )
    {
        return new ExposedVariable(id, Kind.INSTANCE, type, defaultValue, List.of(), nameKey, descriptionKey);
    }

    /** {@link #instance} whose name and description keys are {@code <prefix><id>} and {@code <prefix><id>.description}. */
    public static ExposedVariable prefixed(String prefix, String id, ValueType type, double defaultValue)
    {
        return instance(id, type, defaultValue, prefix + id, prefix + id + ".description");
    }

    /** The envelope of a type that reads it ({@code IModifierType#supportsEnvelope}): how strong the modifier is, 0 to 1. */
    public static ExposedVariable envelope()
    {
        return instance("envelope", ValueType.FLOAT, 1D, "bbs.ui.forms.editors.modifiers.envelope", "bbs.ui.forms.editors.modifiers.wind.tip.envelope");
    }

    public static ExposedVariable instanceEnum(
        String id,
        List<String> options,
        int defaultIndex,
        String nameKey,
        String descriptionKey
    )
    {
        return new ExposedVariable(id, Kind.INSTANCE, ValueType.ENUM, defaultIndex, List.copyOf(options), nameKey, descriptionKey);
    }

    /** Name used inside formulas, e.g. {@code var.index}. */
    public String formulaName()
    {
        return NAMESPACE + this.id;
    }

    public boolean isWritable()
    {
        return this.kind == Kind.INSTANCE;
    }
}
