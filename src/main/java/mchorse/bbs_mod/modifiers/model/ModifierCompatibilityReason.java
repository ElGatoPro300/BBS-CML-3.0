package mchorse.bbs_mod.modifiers.model;

/**
 * Why a modifier type is or is not compatible with a form snapshot.
 */
public enum ModifierCompatibilityReason
{
    OK,
    INCOMPATIBLE_FORM_TYPE,
    NO_VIABLE_SCOPE,
    REQUIRES_BODY_PARTS,
    TYPE_SPECIFIC
}
