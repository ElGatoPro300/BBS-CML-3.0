package mchorse.bbs_mod.modifiers.types.variables;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

import java.util.UUID;

/**
 * One variable declared by a {@link VariablesModifier}. The {@code uid} is the
 * stable identity (keyframe channels bind to it, so renaming never breaks
 * keys); {@code value} is the default, the keys live in the replay / state.
 * Floats, ints (rounded) and bools (at least 0.5 is true) share one float
 * channel.
 */
public class DeclaredVariable extends ValueGroup
{
    public static final String TYPE_FLOAT = "float";
    public static final String TYPE_INT = "int";
    public static final String TYPE_BOOL = "bool";

    public final ValueString uid = new ValueString("uid", UUID.randomUUID().toString());
    public final ValueString name = new ValueString("name", "");
    public final ValueString type = new ValueString("type", TYPE_FLOAT);
    public final ValueFloat value = new ValueFloat("value", 0F);
    /** Readable by every modifier of the host stack (not only by this modifier's rules). */
    public final ValueBoolean published = new ValueBoolean("published", false);

    public DeclaredVariable(String id)
    {
        super(id);

        this.add(this.uid);
        this.add(this.name);
        this.add(this.type);
        this.add(this.value);
        this.add(this.published);
    }

    public DeclaredVariable()
    {
        this("");
    }

    public void regenerateUid()
    {
        this.uid.set(UUID.randomUUID().toString());
    }

    public ValueType getValueType()
    {
        switch (this.type.get())
        {
            case TYPE_INT:
                return ValueType.INT;
            case TYPE_BOOL:
                return ValueType.BOOL;
            default:
                return ValueType.FLOAT;
        }
    }

    /** Next type in the cycle float, int, bool. */
    public static String nextType(String type)
    {
        if (TYPE_FLOAT.equals(type))
        {
            return TYPE_INT;
        }

        return TYPE_INT.equals(type) ? TYPE_BOOL : TYPE_FLOAT;
    }

    /** Converts a raw channel value to what a formula sees for this type. */
    public double toFormulaValue(double raw)
    {
        switch (this.getValueType())
        {
            case INT:
                return Math.round(raw);
            case BOOL:
                return raw >= 0.5D ? 1D : 0D;
            default:
                return raw;
        }
    }
}
