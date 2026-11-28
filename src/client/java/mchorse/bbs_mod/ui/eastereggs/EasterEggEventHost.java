package mchorse.bbs_mod.ui.eastereggs;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.eastereggs.EasterEggDefinition;
import mchorse.bbs_mod.eastereggs.EasterEggProgress;
import mchorse.bbs_mod.eastereggs.EasterEggRegistry;
import mchorse.bbs_mod.eastereggs.EasterEggSessionTracker;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.dashboard.panels.UIDashboardPanel;
import mchorse.bbs_mod.ui.dashboard.textures.UITextureManagerPanel;
import mchorse.bbs_mod.ui.eastereggs.events.AchievementToastOverlay;
import mchorse.bbs_mod.ui.eastereggs.events.CmlTokenBannerOverlay;
import mchorse.bbs_mod.ui.eastereggs.events.DiscoBarOverlay;
import mchorse.bbs_mod.ui.eastereggs.events.KonamiConfettiOverlay;
import mchorse.bbs_mod.ui.eastereggs.events.StolenAnimationsOverlay;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.model_blocks.UIModelBlockPanel;
import mchorse.bbs_mod.ui.morphing.UIMorphingPanel;
import mchorse.bbs_mod.ui.particles.UIParticleSchemePanel;

import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

/**
 * Collaborator owned by {@code UIDashboard} that hosts all registered easter egg
 * visual events, tracks session counters, unlocks achievements, and renders
 * active celebrations or golden toasts.
 */
public class EasterEggEventHost
{
    private final Map<String, IEasterEggOverlay> overlays = new LinkedHashMap<>();
    private final AchievementToastOverlay toast = new AchievementToastOverlay();
    private final EasterEggSessionTracker tracker = new EasterEggSessionTracker();
    private final Random random = new Random();

    private int lastPrimaryColor;
    private boolean primaryColorInitialized;

    public EasterEggEventHost()
    {
        this.register(EasterEggRegistry.ID_CML_TOKEN, new CmlTokenBannerOverlay());
        this.register(EasterEggRegistry.ID_KONAMI_CODE, new KonamiConfettiOverlay());
        this.register(EasterEggRegistry.ID_DISCO_MODE, new DiscoBarOverlay());
        this.register(EasterEggRegistry.ID_STOLEN_ANIMATIONS, new StolenAnimationsOverlay());
    }

    public void register(String id, IEasterEggOverlay overlay)
    {
        if (id != null && !id.isEmpty() && overlay != null)
        {
            this.overlays.put(id, overlay);
        }
    }

    public boolean hasReplayableEffect(String id)
    {
        return id != null && EasterEggRegistry.byId(id) != null;
    }

    public void onDashboardOpened()
    {
        if (LocalTime.now().getHour() == 3)
        {
            this.unlock(EasterEggRegistry.ID_NIGHT_OWL);
        }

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

    public void onKeyPressed(int keyCode)
    {
        if (this.tracker.recordKey(keyCode))
        {
            this.triggerAndUnlock(EasterEggRegistry.ID_KONAMI_CODE);
        }
    }

    public void onBrandClicked()
    {
        if (this.tracker.recordBrandPoke(System.currentTimeMillis()))
        {
            this.unlock(EasterEggRegistry.ID_STOP_POKING);
        }
    }

    public void onPanelOpened(UIDashboardPanel panel)
    {
        String key = this.resolveChaosPanelKey(panel);

        if (key != null && this.tracker.recordPanelVisit(key))
        {
            this.unlock(EasterEggRegistry.ID_CHAOS_ARCHITECT);
        }
    }

    public void onDocumentSaved(BaseValue data)
    {
        if (this.tracker.recordSave(System.currentTimeMillis()))
        {
            this.unlock(EasterEggRegistry.ID_COMPULSIVE_SAVE);
        }

        if (data instanceof Film film)
        {
            for (String milestoneId : this.tracker.evaluateFilmMilestones(film))
            {
                this.unlock(milestoneId);
            }
        }
    }

    public void onVideoExported()
    {
        this.unlock(EasterEggRegistry.ID_FIRST_EXPORT);
    }

    public void onUndoPerformed()
    {
        if (this.tracker.recordUndo())
        {
            this.unlock(EasterEggRegistry.ID_TIME_TRAVELER);
        }
    }

    public void onBezierCurveEdited()
    {
        this.unlock(EasterEggRegistry.ID_CURVE_SURGEON);
    }

    public void onProjectImported()
    {
        this.unlock(EasterEggRegistry.ID_STOLEN_ANIMATIONS);
    }

    public void unlock(String id)
    {
        if (!EasterEggProgress.unlock(id))
        {
            return;
        }

        this.playCelebration(id);
    }

    public void triggerAndUnlock(String id)
    {
        EasterEggProgress.unlock(id);
        this.playCelebration(id);
    }

    public void replay(String id)
    {
        this.playCelebration(id);
    }

    public void stopAll()
    {
        this.toast.stop();

        for (IEasterEggOverlay overlay : this.overlays.values())
        {
            overlay.stop();
        }
    }

    public void render(UIRenderingContext context, int width, int height)
    {
        this.pollPrimaryColorChange();

        for (IEasterEggOverlay overlay : this.overlays.values())
        {
            overlay.render(context, width, height);
        }

        this.toast.render(context, width, height);
    }

    private void playCelebration(String id)
    {
        IEasterEggOverlay overlay = this.overlays.get(id);

        if (overlay != null)
        {
            overlay.trigger();
        }

        /* Token CML has its own giant full banner; all other achievements show the golden toast */
        if (!EasterEggRegistry.ID_CML_TOKEN.equals(id))
        {
            EasterEggDefinition definition = EasterEggRegistry.byId(id);

            if (definition != null)
            {
                this.toast.enqueue(definition);
            }
        }
    }

    private void pollPrimaryColorChange()
    {
        if (BBSSettings.primaryColor == null)
        {
            return;
        }

        int current = BBSSettings.primaryColor.get();

        if (!this.primaryColorInitialized)
        {
            this.lastPrimaryColor = current;
            this.primaryColorInitialized = true;

            return;
        }

        if (current != this.lastPrimaryColor)
        {
            this.lastPrimaryColor = current;

            if (this.tracker.recordPrimaryColorChange())
            {
                this.triggerAndUnlock(EasterEggRegistry.ID_DISCO_MODE);
            }
        }
    }

    private String resolveChaosPanelKey(UIDashboardPanel panel)
    {
        if (panel instanceof UIFilmPanel)
        {
            return "film";
        }
        if (panel instanceof UIMorphingPanel)
        {
            return "morphing";
        }
        if (panel instanceof UIModelBlockPanel)
        {
            return "model_blocks";
        }
        if (panel instanceof UITextureManagerPanel)
        {
            return "textures";
        }
        if (panel instanceof UIParticleSchemePanel)
        {
            return "particles";
        }

        return null;
    }
}
