package mchorse.bbs_mod.ui.film.replays.capture;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.capture.CaptureConditions;
import mchorse.bbs_mod.film.capture.MobCaptureAreaScanner;
import mchorse.bbs_mod.film.capture.MobCaptureRecorder;
import mchorse.bbs_mod.film.capture.MobCaptureSetup;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * The entities a take captures: the switch that turns it on, and two tabs with the entities found around the player (with a summary of
 * the conditions) and the conditions of the search. {@link #take()} gives the choices when the take starts.
 */
public final class UIEntityCapturePage extends UIElement
{
    private static final int TABS_TOP = MobCaptureConditionsTab.FIELD_HEIGHT + 4;
    private static final int PAGES_TOP = TABS_TOP + MobCaptureTabButton.HEIGHT + 8;
    private static final int TAB_LINE = 0xFF3C3C3C;

    private final MobCaptureSetup setup = new MobCaptureSetup();
    private final Set<String> openedTypes = new HashSet<>();
    /** The entities that already got their starting mark of the vanilla mob playback. */
    private final Set<Integer> vanillaSeen = new HashSet<>();
    private final UIToggle capture;
    private final MobCaptureTabButton entitiesTab;
    private final MobCaptureTabButton conditionsTab;
    private final MobCaptureEntitiesTab entities;
    private final MobCaptureConditionsTab conditions;

    /** @param capturing whether the capture starts on */
    public UIEntityCapturePage(boolean capturing)
    {
        this.setup.loadFromPreferences();
        this.syncOrigin();

        this.capture = MobCaptureConditionsTab.toggle(UIKeys.FILM_MOB_CAPTURE_CAPTURE_ENTITIES, capturing, UIKeys.FILM_MOB_CAPTURE_CAPTURE_ENTITIES_TOOLTIP, (value) -> this.updateEnabled());
        this.capture.relative(this).x(0).y(0);

        this.entitiesTab = new MobCaptureTabButton(UIKeys.FILM_MOB_CAPTURE_TAB_ENTITIES, Icons.LIST, (b) -> this.showTab(false));
        this.conditionsTab = new MobCaptureTabButton(UIKeys.FILM_MOB_CAPTURE_TAB_CONDITIONS, Icons.GEAR, (b) -> this.showTab(true));

        UIElement tabs = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                super.render(context);

                context.batcher.box(this.area.x, this.area.ey() - 1, this.area.ex(), this.area.ey(), TAB_LINE);
            }
        };

        tabs.relative(this).x(0).y(TABS_TOP).w(1F).h(MobCaptureTabButton.HEIGHT);
        this.entitiesTab.relative(tabs).x(0).y(0);
        this.conditionsTab.relative(this.entitiesTab).x(1F).y(0);
        tabs.add(this.entitiesTab, this.conditionsTab);

        this.entities = new MobCaptureEntitiesTab(this.setup, this.openedTypes, () -> this.showTab(true), this::rescan);
        this.conditions = new MobCaptureConditionsTab(this.setup, this::rescan, this.entities::updateSummary);

        this.entities.relative(this).x(0).y(PAGES_TOP).w(1F).h(1F, -PAGES_TOP);
        this.conditions.relative(this).x(0).y(PAGES_TOP).w(1F).h(1F, -PAGES_TOP);

        this.add(this.capture, tabs, this.entities, this.conditions);
        this.updateEnabled();
        this.showTab(false);
    }

    public boolean isCapturing()
    {
        return this.capture.getValue();
    }

    /** Looks for the entities again: what was around the last time may have left. */
    public void open()
    {
        this.rescan();
    }

    /** The choices for the take that starts, which are saved for the next one; {@code null} when it captures no entities. */
    public MobCaptureSetup take()
    {
        if (!this.isCapturing())
        {
            return null;
        }

        this.setup.saveToPreferences();

        return this.setup;
    }

    @Override
    public void render(UIContext context)
    {
        /* With the player as the origin, the origin is where the player is now */
        if (this.setup.usePlayerOrigin)
        {
            this.syncOrigin();
            this.conditions.syncFields();
            this.entities.updateSummary();
        }

        super.render(context);

        if (!this.isCapturing())
        {
            context.batcher.box(this.area.x, this.area.y + PAGES_TOP, this.area.ex(), this.area.ey(), Colors.A50);
        }
    }

    private void updateEnabled()
    {
        this.entities.setEnabled(this.isCapturing());
        this.conditions.setEnabled(this.isCapturing());
    }

    private void showTab(boolean conditionsTab)
    {
        this.entitiesTab.setSelected(!conditionsTab);
        this.conditionsTab.setSelected(conditionsTab);
        this.entities.setVisible(!conditionsTab);
        this.conditions.setVisible(conditionsTab);

        if (!conditionsTab)
        {
            this.entities.updateSummary();
            this.entities.layout();
        }

        this.resize();
    }

    /** Looks for the mobs again with the current conditions and rebuilds the list. */
    private void rescan()
    {
        this.syncOrigin();

        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        Map<String, MobCaptureAreaScanner.TypeBucket> buckets = player == null ? new LinkedHashMap<>() : MobCaptureAreaScanner.scan(this.area(), this.setup.capturePlayers);

        /* What was picked and is no longer in the area is forgotten */
        Set<Integer> found = new HashSet<>();

        buckets.values().forEach((bucket) -> bucket.entities.forEach((entity) -> found.add(entity.getId())));
        this.setup.selectedEntityIds.retainAll(found);
        this.setup.vanillaPlaybackEntityIds.retainAll(found);

        /* An entity seen for the first time starts with the default of the settings; what the user changes after stays */
        if (BBSSettings.recordingVanillaMobPlaybackDefault.get())
        {
            buckets.values().forEach((bucket) -> bucket.entities.forEach((entity) ->
            {
                if (this.vanillaSeen.add(entity.getId()) && MobCaptureRecorder.allowsVanillaPlayback(entity, this.setup.playerModelForms))
                {
                    this.setup.vanillaPlaybackEntityIds.add(entity.getId());
                }
            }));
        }

        this.entities.show(buckets, this.area());
        this.resize();
    }

    /** With the player as the origin, the origin is where the player is now. */
    private void syncOrigin()
    {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;

        if (this.setup.usePlayerOrigin && player != null)
        {
            this.setup.originX = player.getX();
            this.setup.originY = player.getY();
            this.setup.originZ = player.getZ();
        }
    }

    private CaptureConditions area()
    {
        return new CaptureConditions(this.setup.areaSize, this.setup.originX, this.setup.originY, this.setup.originZ, this.setup.includeHeight);
    }
}
