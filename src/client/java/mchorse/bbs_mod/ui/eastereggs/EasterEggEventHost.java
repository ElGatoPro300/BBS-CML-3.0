package mchorse.bbs_mod.ui.eastereggs;

import mchorse.bbs_mod.eastereggs.EasterEggDefinition;
import mchorse.bbs_mod.eastereggs.EasterEggProgress;
import mchorse.bbs_mod.eastereggs.EasterEggRegistry;
import mchorse.bbs_mod.ui.eastereggs.events.CmlTokenBannerOverlay;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

/**
 * Collaborator owned by {@code UIDashboard} that hosts all registered easter egg
 * visual events, handles random dashboard-open triggers, and supports replaying
 * unlocked events from the Achievements panel.
 */
public class EasterEggEventHost
{
    private final Map<String, IEasterEggOverlay> overlays = new LinkedHashMap<>();
    private final Random random = new Random();

    public EasterEggEventHost()
    {
        this.register(EasterEggRegistry.ID_CML_TOKEN, new CmlTokenBannerOverlay());
    }

    public void register(String id, IEasterEggOverlay overlay)
    {
        if (id != null && !id.isEmpty() && overlay != null)
        {
            this.overlays.put(id, overlay);
        }
    }

    public boolean hasOverlay(String id)
    {
        return id != null && this.overlays.containsKey(id);
    }

    /**
     * Rolls any easter eggs configured with a dashboard-open probability.
     * At most one random event fires per dashboard open.
     */
    public void onDashboardOpened()
    {
        for (EasterEggDefinition definition : EasterEggRegistry.all())
        {
            double chance = definition.dashboardOpenChance();

            if (chance > 0D && this.random.nextDouble() < chance)
            {
                this.triggerAndUnlock(definition.id());

                return;
            }
        }
    }

    public void triggerAndUnlock(String id)
    {
        EasterEggProgress.unlock(id);
        this.replay(id);
    }

    public void replay(String id)
    {
        IEasterEggOverlay overlay = this.overlays.get(id);

        if (overlay != null)
        {
            overlay.trigger();
        }
    }

    public void stopAll()
    {
        for (IEasterEggOverlay overlay : this.overlays.values())
        {
            overlay.stop();
        }
    }

    public void render(UIRenderingContext context, int width, int height)
    {
        for (IEasterEggOverlay overlay : this.overlays.values())
        {
            overlay.render(context, width, height);
        }
    }
}
