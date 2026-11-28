package mchorse.bbs_mod.eastereggs;

/**
 * Display sections for the Achievements overlay panel.
 */
public enum EasterEggCategory
{
    SECRET("bbs.ui.achievements.category.secret"),
    ANIMATOR("bbs.ui.achievements.category.animator");

    public final String titleKey;

    EasterEggCategory(String titleKey)
    {
        this.titleKey = titleKey;
    }
}
