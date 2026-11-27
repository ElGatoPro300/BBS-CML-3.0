package mchorse.bbs_mod.eastereggs;

import mchorse.bbs_mod.resources.Link;

/**
 * Immutable domain definition of an achievement / easter egg entry.
 */
public record EasterEggDefinition(
    String id,
    EasterEggCategory category,
    boolean secret,
    String titleKey,
    String descriptionKey,
    String hintKey,
    Link iconTexture,
    String iconId,
    double dashboardOpenChance
)
{}
