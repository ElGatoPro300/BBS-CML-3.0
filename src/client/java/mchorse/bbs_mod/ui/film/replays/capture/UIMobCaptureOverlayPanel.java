package mchorse.bbs_mod.ui.film.replays.capture;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.capture.CaptureConditions;
import mchorse.bbs_mod.film.capture.MobCaptureAreaScanner;
import mchorse.bbs_mod.film.capture.MobCaptureRecorder;
import mchorse.bbs_mod.film.capture.MobCaptureSetup;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The window that opens before a take to pick the mobs around the player to put in the film. It
 * has three tabs: the entities found (with a summary of the conditions), the conditions of the
 * search, and what the take records of the player. The choices about the entities are handed over
 * as a {@link MobCaptureSetup} when the take starts.
 */
public class UIMobCaptureOverlayPanel extends UIOverlayPanel
{
    private static final int MARGIN = 12;
    private static final int DESCRIPTION_HEIGHT = 36;
    private static final int PAGES_TOP = 8 + DESCRIPTION_HEIGHT + 4 + MobCaptureTabButton.HEIGHT + 8;
    private static final int FOOTER_SPACE = 36;
    private static final int BUTTON_WIDTH = 100;
    private static final int BUTTON_GAP = 8;
    private static final int TAB_LINE = 0xFF3C3C3C;

    private static UIMobCaptureOverlayPanel opened;

    private final MobCaptureSetup setup = new MobCaptureSetup();
    private final Consumer<MobCaptureSetup> callback;
    private final Set<String> openedTypes = new HashSet<>();
    /** The entities that already got their starting mark of the vanilla mob playback. */
    private final Set<Integer> vanillaSeen = new HashSet<>();
    private final MobCaptureTabButton entitiesTab;
    private final MobCaptureTabButton conditionsTab;
    private final MobCaptureTabButton playerTab;
    private final MobCaptureEntitiesTab entities;
    private final MobCaptureConditionsTab conditions;
    private final UIPlayerCapturePage player = new UIPlayerCapturePage();
    private Map<String, MobCaptureAreaScanner.TypeBucket> buckets = new LinkedHashMap<>();
    /** Runs when the window is closed without starting the take (null when nobody waits for that). */
    private Runnable onCancel;
    private boolean started;

    /**
     * Opens it over a window that is already open (the film editor). The choices go to the callback
     * when the take starts; closing it without starting calls {@code onCancel}.
     */
    public static void openOnContext(UIContext context, Consumer<MobCaptureSetup> callback, Runnable onCancel)
    {
        if (context == null || isOpened())
        {
            return;
        }

        UIMobCaptureOverlayPanel panel = new UIMobCaptureOverlayPanel(callback);

        panel.onCancel = onCancel;
        panel.onClose((event) ->
        {
            if (!panel.started && panel.onCancel != null)
            {
                panel.onCancel.run();
            }
        });

        UIOverlay.addOverlay(context, panel, 500, 480);
    }

    /** Opens it over the game, as the window of a screen of its own. */
    public static void openInGame(Consumer<MobCaptureSetup> callback)
    {
        if (isOpened())
        {
            return;
        }

        UIMobCaptureOverlayPanel panel = new UIMobCaptureOverlayPanel(callback);

        panel.onClose((event) -> MinecraftClient.getInstance().setScreen(null));

        UIScreen.open(new UIBaseMenu()
        {
            @Override
            public boolean canHideHUD()
            {
                return false;
            }

            @Override
            public void onOpen(UIBaseMenu oldMenu)
            {
                super.onOpen(oldMenu);

                UIOverlay.addOverlay(this.context, panel, 500, 480).noBackground();
            }
        });
    }

    public static boolean isOpened()
    {
        return opened != null && opened.hasParent();
    }

    public UIMobCaptureOverlayPanel(Consumer<MobCaptureSetup> callback)
    {
        super(UIKeys.FILM_MOB_CAPTURE_TITLE);

        this.callback = callback;
        this.resizable(400, 420);

        this.setup.loadFromPreferences();
        this.syncOrigin();

        UIText description = new UIText(UIKeys.FILM_MOB_CAPTURE_DESCRIPTION).textAnchorX(0.5F);

        description.relative(this.content).x(0.5F).y(8).w(0.9F).h(DESCRIPTION_HEIGHT).anchorX(0.5F);

        this.entitiesTab = new MobCaptureTabButton(UIKeys.FILM_MOB_CAPTURE_TAB_ENTITIES, Icons.LIST, (b) -> this.showTab(Tab.ENTITIES));
        this.conditionsTab = new MobCaptureTabButton(UIKeys.FILM_MOB_CAPTURE_TAB_CONDITIONS, Icons.GEAR, (b) -> this.showTab(Tab.CONDITIONS));
        this.playerTab = new MobCaptureTabButton(UIKeys.FILM_MOB_CAPTURE_TAB_PLAYER, Icons.PLAYER, (b) -> this.showTab(Tab.PLAYER));

        UIElement tabs = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                super.render(context);

                context.batcher.box(this.area.x, this.area.ey() - 1, this.area.ex(), this.area.ey(), TAB_LINE);
            }
        };

        tabs.relative(this.content).x(MARGIN).y(8 + DESCRIPTION_HEIGHT + 4).w(1F, -MARGIN * 2).h(MobCaptureTabButton.HEIGHT);
        this.entitiesTab.relative(tabs).x(0).y(0);
        this.conditionsTab.relative(this.entitiesTab).x(1F).y(0);
        this.playerTab.relative(this.conditionsTab).x(1F).y(0);
        tabs.add(this.entitiesTab, this.conditionsTab, this.playerTab);

        this.entities = new MobCaptureEntitiesTab(this.setup, this.openedTypes, () -> this.showTab(Tab.CONDITIONS), this::rescan);
        this.conditions = new MobCaptureConditionsTab(this.setup, () ->
        {
            this.syncOrigin();
            this.rescan();
        }, this.entities::updateSummary);

        this.entities.relative(this.content).x(MARGIN).y(PAGES_TOP).w(1F, -MARGIN * 2).h(1F, -(PAGES_TOP + FOOTER_SPACE));
        this.conditions.relative(this.content).x(MARGIN).y(PAGES_TOP).w(1F, -MARGIN * 2).h(1F, -(PAGES_TOP + FOOTER_SPACE));
        this.player.relative(this.content).x(MARGIN).y(PAGES_TOP).w(1F, -MARGIN * 2).h(1F, -(PAGES_TOP + FOOTER_SPACE));

        UIButton cancel = new UIButton(UIKeys.GENERAL_CANCEL, (b) -> this.close());
        UIButton start = new UIButton(UIKeys.FILM_MOB_CAPTURE_START, (b) -> this.start());

        cancel.w(BUTTON_WIDTH).h(20);
        start.w(BUTTON_WIDTH).h(20);

        UIElement footer = UI.row(BUTTON_GAP, 0, 20, cancel, start);

        footer.w(BUTTON_WIDTH * 2 + BUTTON_GAP).h(20);
        footer.relative(this.content).x(0.5F).y(1F, -MARGIN).anchor(0.5F, 1F);

        this.content.add(description, tabs, this.entities, this.conditions, this.player, footer);

        this.showTab(Tab.ENTITIES);
        this.rescan();

        opened = this;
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
    }

    private void showTab(Tab tab)
    {
        this.entitiesTab.setSelected(tab == Tab.ENTITIES);
        this.conditionsTab.setSelected(tab == Tab.CONDITIONS);
        this.playerTab.setSelected(tab == Tab.PLAYER);
        this.entities.setVisible(tab == Tab.ENTITIES);
        this.conditions.setVisible(tab == Tab.CONDITIONS);
        this.player.setVisible(tab == Tab.PLAYER);

        if (tab == Tab.ENTITIES)
        {
            this.entities.updateSummary();
            this.entities.layout();
        }

        this.content.resize();
    }

    /** Looks for the mobs again with the current conditions and rebuilds the list. */
    private void rescan()
    {
        this.syncOrigin();

        ClientPlayerEntity player = MinecraftClient.getInstance().player;

        this.buckets = player == null ? new LinkedHashMap<>() : MobCaptureAreaScanner.scan(this.area(), this.setup.capturePlayers);

        /* What was picked and is no longer in the area is forgotten */
        Set<Integer> found = new HashSet<>();

        this.buckets.values().forEach((bucket) -> bucket.entities.forEach((entity) -> found.add(entity.getId())));
        this.setup.selectedEntityIds.retainAll(found);
        this.setup.vanillaPlaybackEntityIds.retainAll(found);

        /* An entity seen for the first time starts with the default of the settings; what the user changes after stays */
        if (BBSSettings.recordingVanillaMobPlaybackDefault.get())
        {
            this.buckets.values().forEach((bucket) -> bucket.entities.forEach((entity) ->
            {
                if (this.vanillaSeen.add(entity.getId()) && MobCaptureRecorder.allowsVanillaPlayback(entity, this.setup.playerModelForms))
                {
                    this.setup.vanillaPlaybackEntityIds.add(entity.getId());
                }
            }));
        }

        this.entities.show(this.buckets, this.area());

        if (this.entities.getParent() != null)
        {
            this.content.resize();
        }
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

    private void start()
    {
        this.setup.saveToPreferences();
        this.setup.captureMobs = true;
        this.started = true;
        this.close();
        this.callback.accept(this.setup);
    }

    private enum Tab
    {
        ENTITIES, CONDITIONS, PLAYER
    }
}
