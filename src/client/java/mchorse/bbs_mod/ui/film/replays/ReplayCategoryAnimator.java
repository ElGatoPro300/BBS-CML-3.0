package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.ui.utils.animation.Easing;
import mchorse.bbs_mod.ui.utils.animation.UIAnimation;
import mchorse.bbs_mod.ui.utils.animation.UIAnimations;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Tracks smooth expand/collapse accordion progress per replay category. */
final class ReplayCategoryAnimator
{
    private final Map<String, UIAnimation> animations = new HashMap<>();

    UIAnimation getOrCreate(String category, boolean collapsed)
    {
        return this.animations.computeIfAbsent(category,
            (key) -> new UIAnimation(UIAnimations.DURATION, Easing.HERMITE, collapsed ? 0F : 1F));
    }

    void syncExpanded(String category, boolean collapsed)
    {
        if (category == null || category.isEmpty())
        {
            return;
        }

        UIAnimation animation = this.getOrCreate(category, collapsed);

        if (!collapsed)
        {
            animation.forward();
        }
    }

    void setExpanded(String category, boolean expanded)
    {
        if (category == null || category.isEmpty())
        {
            return;
        }

        UIAnimation animation = this.getOrCreate(category, expanded);

        if (expanded)
        {
            animation.forward();
        }
        else
        {
            animation.backward();
        }
    }

    void retainAll(Set<String> categories)
    {
        this.animations.keySet().removeIf((name) -> !categories.contains(name));
    }

    boolean isAnimating()
    {
        for (UIAnimation animation : this.animations.values())
        {
            if (animation.isAnimating())
            {
                return true;
            }
        }

        return false;
    }

    boolean updateAndCheckFinishedCollapse(Set<String> collapsedCategories)
    {
        boolean pruned = false;

        for (Map.Entry<String, UIAnimation> entry : this.animations.entrySet())
        {
            UIAnimation animation = entry.getValue();
            boolean wasAnimating = animation.isAnimating();

            animation.update();

            if (wasAnimating && animation.isClosed() && collapsedCategories.contains(entry.getKey()))
            {
                pruned = true;
            }
        }

        return pruned;
    }

    boolean shouldIncludeChildren(String category, Set<String> collapsedCategories)
    {
        if (!collapsedCategories.contains(category))
        {
            return true;
        }

        UIAnimation animation = this.animations.get(category);

        return UIAnimations.isEnabled() && animation != null && animation.getValue() > 0F;
    }

    float getValue(String category, boolean collapsed)
    {
        UIAnimation animation = this.animations.get(category);

        if (animation == null)
        {
            return collapsed ? 0F : 1F;
        }

        return UIAnimations.isEnabled() ? animation.getValue() : (collapsed ? 0F : 1F);
    }

    float getRawProgress(String category, boolean collapsed)
    {
        UIAnimation animation = this.animations.get(category);

        if (animation == null)
        {
            return collapsed ? 0F : 1F;
        }

        return animation.getProgress();
    }
}
