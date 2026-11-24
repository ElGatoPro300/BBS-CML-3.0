package mchorse.bbs_mod.modifiers.overrides;

/**
 * What a rule does to the value it targets. The operand is the rule's value;
 * the base is the value produced so far (default, keys, earlier rules).
 */
public enum OverrideOp
{
    /** Replace the value. */
    SET,
    /** Base plus operand. */
    ADD,
    /** Base times operand. */
    MULTIPLY,
    /** The smaller of both. */
    MIN,
    /** The larger of both. */
    MAX
}
