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
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The window that opens before a take to pick the mobs around the player to put in the film, with
 * two tabs: the entities found, and the conditions of the search. It hands the choices over as a
 * {@link MobCaptureSetup} when the take starts.
 */
public class UIMobCaptureOverlayPanel extends UIOverlayPanel
{
    private static UIMobCaptureOverlayPanel opened;

    private final MobCaptureSetup setup = new MobCaptureSetup();
    private final Consumer<MobCaptureSetup> callback;
    private final Set<String> openedTypes = new HashSet<>();
    /** The entities that already got their starting mark of the vanilla mob playback. */
    private final Set<Integer> vanillaSeen = new HashSet<>();
    private final UIButton entitiesTab;
    private final UIButton conditionsTab;
    private final UIScrollView entities = UI.scrollView(5, 6);
    private final UIScrollView conditions = UI.scrollView(5, 6);
    private final UILabel summary;
    private final UILabel conditionsSummary;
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

        this.setup.loadFromPreferences();
        this.syncOrigin();

        this.entitiesTab = new UIButton(UIKeys.FILM_MOB_CAPTURE_TAB_ENTITIES, (b) -> this.showTab(false));
        this.conditionsTab = new UIButton(UIKeys.FILM_MOB_CAPTURE_TAB_CONDITIONS, (b) -> this.showTab(true));
        this.summary = UI.label(UIKeys.FILM_MOB_CAPTURE_SUMMARY.format("0", "0"));
        this.conditionsSummary = UI.label(UIKeys.FILM_MOB_CAPTURE_SUMMARY_RADIUS.format("0"));

        UIButton refresh = new UIButton(UIKeys.FILM_MOB_CAPTURE_REFRESH, (b) -> this.rescan());
        UIButton all = new UIButton(UIKeys.FILM_MOB_CAPTURE_SELECT_ALL, (b) -> this.pickAll(true));
        UIButton none = new UIButton(UIKeys.FILM_MOB_CAPTURE_DESELECT_ALL, (b) -> this.pickAll(false));
        UIButton start = new UIButton(UIKeys.FILM_MOB_CAPTURE_START, (b) -> this.start());
        UIElement tabs = UI.row(5, 0, 20, this.entitiesTab, this.conditionsTab);
        UIElement tools = UI.row(5, 0, 20, refresh, all, none);
        UIElement footer = UI.column(5, 0, this.summary, this.conditionsSummary, start);

        tabs.relative(this.content).x(6).y(6).w(1F, -12).h(20);
        tools.relative(this.content).x(6).y(30).w(1F, -12).h(20);
        this.entities.relative(this.content).x(6).y(54).w(1F, -12).h(1F, -138);
        this.conditions.relative(this.content).x(6).y(30).w(1F, -12).h(1F, -114);
        footer.relative(this.content).x(6).y(1F, -80).w(1F, -12).h(74);

        this.content.add(tabs, tools, this.entities, this.conditions, footer);

        this.showTab(false);
        this.rescan();

        opened = this;
    }

    private void showTab(boolean conditionsTab)
    {
        this.entities.setVisible(!conditionsTab);
        this.conditions.setVisible(conditionsTab);

        if (conditionsTab)
        {
            MobCaptureConditionsTab.fill(this.conditions, this.setup, () ->
            {
                this.syncOrigin();
                this.rescan();
            });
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

        this.refreshEntities();
    }

    private void refreshEntities()
    {
        MobCaptureEntitiesTab.fill(this.entities, this.buckets, this.setup, this.area(), this.openedTypes, this::refreshEntities);
        this.updateSummary();

        if (this.entities.getParent() != null)
        {
            this.entities.resize();
        }
    }

    private void updateSummary()
    {
        int[] counts = MobCaptureEntitiesTab.counts(this.buckets, this.setup);

        this.summary.label = UIKeys.FILM_MOB_CAPTURE_SUMMARY.format(String.valueOf(counts[0]), String.valueOf(counts[1]));

        boolean show = BBSSettings.recordingMobCaptureConditionsSummary.get();

        this.conditionsSummary.setVisible(show);
        this.conditionsSummary.label = UIKeys.FILM_MOB_CAPTURE_SUMMARY_RADIUS.format(String.valueOf((int) this.setup.areaSize));
    }

    private void pickAll(boolean picked)
    {
        this.setup.selectedEntityIds.clear();

        if (picked)
        {
            this.buckets.values().forEach((bucket) -> bucket.entities.forEach((entity) -> this.setup.selectedEntityIds.add(entity.getId())));
        }

        this.refreshEntities();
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
}
