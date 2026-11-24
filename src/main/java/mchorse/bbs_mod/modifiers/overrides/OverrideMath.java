package mchorse.bbs_mod.modifiers.overrides;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;

/**
 * Type-aware application of an {@link OverrideOp}. Every value travels as a
 * {@code double}: ints are rounded, bools are 0 / 1, enums are option indices
 * and colors are packed ARGB ints. Zero-UI.
 *
 * <ul>
 *   <li><b>FLOAT:</b> the plain operation.</li>
 *   <li><b>INT:</b> the plain operation, rounded.</li>
 *   <li><b>BOOL:</b> {@code SET} replaces; {@code ADD} and {@code MAX} are OR;
 *       {@code MULTIPLY} and {@code MIN} are AND.</li>
 *   <li><b>ENUM:</b> only {@code SET} (other operations keep the base); the
 *       index is clamped to the options when their count is known.</li>
 *   <li><b>COLOR:</b> {@code SET} replaces; the others work per ARGB channel
 *       (add and min / max clamped to 0..255, multiply as a 0..1 factor).</li>
 * </ul>
 */
public final class OverrideMath
{
    private OverrideMath()
    {
    }

    public static double apply(ValueType type, OverrideOp op, double base, double operand)
    {
        return apply(type, op, base, operand, 0);
    }

    /**
     * @param optionCount number of options for {@link ValueType#ENUM} (0 = unknown, no clamp)
     */
    public static double apply(ValueType type, OverrideOp op, double base, double operand, int optionCount)
    {
        if (type == null || op == null)
        {
            return base;
        }

        switch (type)
        {
            case INT:
                return Math.round(number(op, base, operand));
            case BOOL:
                return bool(op, base, operand);
            case ENUM:
                return enumIndex(op, base, operand, optionCount);
            case COLOR:
                return color(op, (int) (long) base, (int) (long) operand);
            default:
                return number(op, base, operand);
        }
    }

    private static double number(OverrideOp op, double base, double operand)
    {
        switch (op)
        {
            case ADD:
                return base + operand;
            case MULTIPLY:
                return base * operand;
            case MIN:
                return Math.min(base, operand);
            case MAX:
                return Math.max(base, operand);
            default:
                return operand;
        }
    }

    private static double bool(OverrideOp op, double base, double operand)
    {
        boolean a = base != 0D;
        boolean b = operand != 0D;

        switch (op)
        {
            case ADD:
            case MAX:
                return a || b ? 1D : 0D;
            case MULTIPLY:
            case MIN:
                return a && b ? 1D : 0D;
            default:
                return b ? 1D : 0D;
        }
    }

    private static double enumIndex(OverrideOp op, double base, double operand, int optionCount)
    {
        if (op != OverrideOp.SET)
        {
            return base;
        }

        int index = (int) Math.round(operand);

        return optionCount > 0 ? Math.max(0, Math.min(optionCount - 1, index)) : Math.max(0, index);
    }

    private static double color(OverrideOp op, int base, int operand)
    {
        if (op == OverrideOp.SET)
        {
            return operand & 0xFFFFFFFFL;
        }

        int out = 0;

        for (int shift = 0; shift <= 24; shift += 8)
        {
            int a = (base >>> shift) & 0xFF;
            int b = (operand >>> shift) & 0xFF;
            double value;

            switch (op)
            {
                case ADD:
                    value = a + b;
                    break;
                case MULTIPLY:
                    value = a * (b / 255D);
                    break;
                case MIN:
                    value = Math.min(a, b);
                    break;
                default:
                    value = Math.max(a, b);
                    break;
            }

            out |= ((int) Math.max(0D, Math.min(255D, Math.round(value)))) << shift;
        }

        return out & 0xFFFFFFFFL;
    }
}
