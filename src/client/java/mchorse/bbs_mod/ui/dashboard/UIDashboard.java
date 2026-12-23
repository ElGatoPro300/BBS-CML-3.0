package mchorse.bbs_mod.ui.dashboard;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.client.events.RegisterDashboardPanelsEvent;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.camera.OrbitCamera;
import mchorse.bbs_mod.camera.controller.OrbitCameraController;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.collab.commits.CommitUi;
import mchorse.bbs_mod.collab.ui.UICollabHubOverlayPanel;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.ui.UISettingsOverlayPanel;
import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.creator.UICreatorPanel;
import mchorse.bbs_mod.ui.dashboard.panels.IFlightSupported;
import mchorse.bbs_mod.ui.dashboard.panels.UIDashboardPanel;
import mchorse.bbs_mod.ui.dashboard.panels.UIDashboardPanels;
import mchorse.bbs_mod.ui.dashboard.panels.UIDataDashboardPanel;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.dashboard.panels.tabs.DataTab;
import mchorse.bbs_mod.ui.dashboard.textures.UITextureManagerPanel;
import mchorse.bbs_mod.ui.dashboard.utils.UIOrbitCamera;
import mchorse.bbs_mod.ui.dashboard.utils.UIOrbitCameraKeys;
import mchorse.bbs_mod.ui.dashboard.welcome.UIWelcomeOverlayPanel;
import mchorse.bbs_mod.ui.eastereggs.EasterEggEventHost;
import mchorse.bbs_mod.ui.eastereggs.UIEasterEggsOverlayPanel;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIMessageOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.model.UIModelSettingsPanel;
import mchorse.bbs_mod.ui.model_blocks.UIModelBlockPanel;
import mchorse.bbs_mod.ui.morphing.UIMorphingPanel;
import mchorse.bbs_mod.ui.news.NewsService;
import mchorse.bbs_mod.ui.news.UIAboutOverlayPanel;
import mchorse.bbs_mod.ui.particles.UIParticleSchemePanel;
import mchorse.bbs_mod.ui.utility.UIUtilityOverlayPanel;
import mchorse.bbs_mod.ui.utility.audio.UIAudioEditorPanel;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.UIChalkboard;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.Perspective;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;

import org.lwjgl.glfw.GLFW;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public class UIDashboard extends UIBaseMenu
{
    private final NewsService news = new NewsService();

    private UIDashboardPanels panels;

    private UIMenuBar menuBar;

    /* Camera data */
    public final UIOrbitCamera orbitUI = new UIOrbitCamera();
    public final UIOrbitCameraKeys orbitKeysUI = new UIOrbitCameraKeys(this);
    public final OrbitCamera orbit = this.orbitUI.orbit;
    public final OrbitCameraController camera = new OrbitCameraController(this.orbit, 5);

    private UISettingsOverlayPanel settingsPanel;
    private Perspective lastPerspective = Perspective.FIRST_PERSON;

    private UIChalkboard chalkboard;
    private final EasterEggEventHost easterEggs = new EasterEggEventHost();

    /** The world this dashboard, and so every document it has open, belongs to (see {@link BBSModClient#getWorldSession()}). */
    public final int worldSession = BBSModClient.getWorldSession();
    private final UIHomeBackground background = new UIHomeBackground();
    private final Area backgroundArea = new Area();

    public UIDashboard()
    {
        super();

        this.orbitUI.setControl(true);

        /* Setup panels */
        this.panels = new UIDashboardPanels();
        this.panels.getEvents().register(UIDashboardPanels.PanelEvent.class, (e) ->
        {
            this.orbitUI.setControl(this.panels.isFlightSupported());

            /* With Restrict on, dragging only starts inside the 3D viewport of the film, not on its whole panel */
            if (this.panels.panel instanceof UIFilmPanel film)
            {
                this.orbitUI.setViewport(() -> BBSSettings.editorOrbitRestrictToViewport.get() ? film.preview.getViewport() : null);
            }
            else
            {
                this.orbitUI.setViewport(null);
            }

            if (this.panels.panel instanceof IFlightSupported panel)
            {
                this.orbit.setFovRoll(panel.supportsRollFOVControl());
            }

            this.copyCurrentEntityCamera();
            this.syncMenuBar();
        });
        this.menuBar = new UIMenuBar(this);
        /* The whole viewport: a panel bar down one side runs the full height of the
         * screen, so the two are fitted around each other rather than stacked */
        this.panels.relative(this.viewport).xy(0, 0).w(1F).h(1F);
        this.panels.positionCallback = this::placeMenuBar;
        this.panels.setTopInset(UIMenuBar.HEIGHT);
        this.registerPanels();

        BBSMod.events.post(new RegisterDashboardPanelsEvent(this));

        this.main.add(this.panels, this.menuBar);

        this.settingsPanel = new UISettingsOverlayPanel();

        this.chalkboard = new UIChalkboard();
        this.chalkboard.full(this.getRoot());

        /* The entity selector button is hidden; UISelectorsOverlayPanel is still around */
        this.getRoot().prepend(this.orbitUI);
        this.getRoot().add(this.orbitKeysUI);
        this.getRoot().add(this.chalkboard);

        /* Register keys */
        IKey category = UIKeys.DASHBOARD_CATEGORY;

        this.overlay.keys().register(Keys.TOGGLE_VISIBILITY, this::toggleInterface).category(category);
        this.overlay.keys().register(Keys.OPEN_UTILITY_PANEL, this::openUtilityPanel);

        this.showAnnoyingPopups();
    }

    public void openWelcomeWizard()
    {
        for (IUIElement element : this.overlay.getChildren())
        {
            if (element instanceof UIWelcomeOverlayPanel)
            {
                return;
            }
        }

        UIWelcomeOverlayPanel welcome = new UIWelcomeOverlayPanel();
        welcome.full(this.overlay);
        this.overlay.add(welcome);
        this.overlay.resize();
    }

    public NewsService news()
    {
        return this.news;
    }

    private void showAnnoyingPopups()
    {
        if (BBSSettings.welcomeShown != null && !BBSSettings.welcomeShown.get())
        {
            this.openWelcomeWizard();
        }

        if (BBSRendering.isOptifinePresent())
        {
            UIOverlay.addOverlay(this.context, new UIMessageOverlayPanel(
                UIKeys.DASHBOARD_OPTIFINE_EW_TITLE,
                UIKeys.DASHBOARD_OPTIFINE_EW_DESCRIPTION
            ));
        }
    }

    /** Follows whether the open panel wants the menu bar. */
    public void syncMenuBar()
    {
        boolean visible = this.panels.panel == null || this.panels.panel.hasMenuBar();

        if (this.menuBar != null && this.menuBar.isVisible() != visible)
        {
            this.menuBar.setVisible(visible);
            this.panels.setTopInset(visible ? UIMenuBar.HEIGHT : 0);
        }
    }

    /**
     * Put the menu bar beside the panel bar rather than above it.
     *
     * <p>A bar down the left or the right goes the whole height of the screen, so the
     * menu bar starts after it or stops before it. A bar along the top takes the top,
     * and the menu bar sits under it. Along the bottom nothing is in its way.</p>
     */
    private void placeMenuBar(int position)
    {
        int bar = UIDashboardPanels.TASK_BAR_HEIGHT;

        this.menuBar.resetFlex().relative(this.viewport).h(UIMenuBar.HEIGHT);

        if (position == UIDashboardPanels.LEFT)
        {
            this.menuBar.xy(bar, 0).w(1F, -bar);
        }
        else if (position == UIDashboardPanels.RIGHT)
        {
            this.menuBar.xy(0, 0).w(1F, -bar);
        }
        else
        {
            this.menuBar.xy(0, position == UIDashboardPanels.TOP ? bar : 0).w(1F);
        }

        this.main.resize();
    }

    public void openSettings()
    {
        UIOverlay.addOverlay(this.context, this.settingsPanel,
            BBSSettings.settingsWindowWidth.get(), BBSSettings.settingsWindowHeight.get());
    }

    public void openSettings(String categoryId)
    {
        this.settingsPanel.selectCategory("bbs", categoryId);
        this.openSettings();
    }

    /** The file manager, for finding a project by browsing rather than by name. */
    public void openAsset()
    {
        UIOverlay.addOverlay(this.context, new UIOpenAssetOverlayPanel(this), 520, 330);
    }

    public void openAbout()
    {
        UIOverlay.addOverlay(this.context, new UIAboutOverlayPanel(this.news), 0.72F, 0.85F);
    }

    public void openAchievements()
    {
        UIOverlay.addOverlay(this.context, new UIEasterEggsOverlayPanel(this.easterEggs), 0.58F, 0.72F);
    }

    public EasterEggEventHost getEasterEggs()
    {
        return this.easterEggs;
    }

    public void openCollabHub()
    {
        UICollabHubOverlayPanel.openOrFocus(this.context, this, UICollabHubOverlayPanel.Tab.SESSION, "");
    }

    public void openServerBehaviors()
    {
        UICollabHubOverlayPanel.openOrFocus(this.context, this, UICollabHubOverlayPanel.Tab.BEHAVIORS, "");
    }

    public void openFilmCommits()
    {
        this.openFilmCommits("");
    }

    public void openFilmCommits(String filmId)
    {
        UICollabHubOverlayPanel.openOrFocus(this.context, this, UICollabHubOverlayPanel.Tab.COMMITS, filmId);
    }

    public void openUtilityPanel()
    {
        if (UIOverlay.has(this.context))
        {
            return;
        }

        UIOverlay.addOverlay(this.context, new UIUtilityOverlayPanel(UIKeys.UTILITY_TITLE, null), 240, 160);
    }

    /** Hide the whole interface, leaving the scene, and bring it back. */
    public void toggleInterface()
    {
        if (!this.panels.panel.canToggleVisibility())
        {
            return;
        }

        this.main.toggleVisible();
        this.resize(this.width, this.height);

        if (!this.main.isVisible() && this.panels.panel instanceof UIFilmPanel)
        {
            UIFilmPanel.applyExportSizeToBBS();
        }
    }

    /**
     * Open a project, focusing an already open tab when there is one and switching
     * editors when the project lives in another one.
     *
     * <p>Either way Home gives up its slot in the strip to what it opened: a project in
     * the workspace takes the Home tab over, and one in another editor cannot, so the
     * Home tab is dropped instead. Every way in goes through here, so the home screen
     * and the menu bar cannot end up routing differently.</p>
     */
    public void openProject(ContentType type, String id)
    {
        UIDataDashboardPanel panel = type == null ? null : type.get(this);

        if (panel == null || id == null)
        {
            return;
        }

        /* The panel has to be active before any data lands in it: filling wires up
         * cameras, entities and render sizing, all of which assume the panel that is
         * appearing is the one being filled */
        this.setPanel(panel);

        for (int i = 0; i < panel.tabs.size(); i++)
        {
            if (id.equals(((DataTab) panel.tabs.get(i)).dataId))
            {
                panel.switchTab(i);

                return;
            }
        }

        int home = panel.findHomeTab();

        if (home >= 0)
        {
            /* Take over the home tab that was just browsed instead of stacking another
             * one next to it. pickData loads into whichever tab is current. */
            panel.currentTab = home;
            panel.pickData(id);

            return;
        }

        panel.tabs.add(new DataTab(id));
        panel.switchTab(panel.tabs.size() - 1);

        this.consumeWorkspaceHome(panel);
    }

    /**
     * A project opened in an editor other than the workspace cannot take the Home tab
     * over, since Home lives in the workspace, so drop it and let the project have the
     * slot as it would have done.
     */
    private void consumeWorkspaceHome(UIDataDashboardPanel opened)
    {
        for (UIDashboardPanel other : this.panels.panels)
        {
            if (!(other instanceof UIDataDashboardPanel<?> workspace && workspace.isWorkspace()))
            {
                continue;
            }

            int home = workspace.findHomeTab();

            if (home >= 0)
            {
                workspace.dropTab(home);

                /* dropTab syncs the strip of the panel that owned the tab, but the one
                 * on screen belongs to the panel just switched to, so nudge that too */
                if (opened.tabBar != null)
                {
                    opened.tabBar.sync();
                }
            }

            return;
        }
    }

    public Icon getRecentIcon(ContentType type)
    {
        if (type == ContentType.AUDIOS)
        {
            return Icons.SOUND;
        }
        if (type == ContentType.MODELS)
        {
            return Icons.BLOCK;
        }
        return type == ContentType.PARTICLES ? Icons.PARTICLE : Icons.FILM;
    }

    /** Bring up the workspace's home screen, wherever the user currently is. */
    public void openHome()
    {
        UIFilmPanel film = this.getPanel(UIFilmPanel.class);

        if (film == null)
        {
            return;
        }

        this.setPanel(film);

        int home = film.findHomeTab();

        if (home >= 0)
        {
            film.switchTab(home);
        }
        else
        {
            film.addTab();
        }
    }

    public void copyCurrentEntityCamera()
    {
        Entity cameraEntity = MinecraftClient.getInstance().getCameraEntity();
        Vec3d eyePos = cameraEntity.getEyePos();
        Camera camera = new Camera();

        camera.position.set(eyePos.getX(), eyePos.getY(), eyePos.getZ());
        camera.rotation.set(MathUtils.toRad(cameraEntity.getPitch()), MathUtils.toRad(cameraEntity.getHeadYaw() - 180), 0);
        camera.fov = MathUtils.toRad(MinecraftClient.getInstance().options.getFov().getValue().floatValue());

        this.orbit.setup(camera);
        this.camera.setup(BBSModClient.getCameraController().camera, 0F);
    }

    public UIDashboardPanels getPanels()
    {
        return this.panels;
    }

    @Override
    protected boolean handleControlCaptureMouse(int button, boolean pressed)
    {
        if (!(this.panels.panel instanceof UIFilmPanel filmPanel))
        {
            return false;
        }

        if (filmPanel.getFlightLook().isCapturing())
        {
            return true;
        }

        return pressed
            ? filmPanel.getController().handleControlMousePress(button)
            : filmPanel.getController().handleControlMouseRelease(button);
    }

    @Override
    protected boolean shouldParkMouseWhileControlling()
    {
        return this.panels.panel instanceof UIFilmPanel filmPanel
            && (filmPanel.getController().shouldParkUiMouse() || filmPanel.getFlightLook().isCapturing());
    }

    @Override
    public boolean handleKey(int key, int scanCode, int action, int mods)
    {
        if (action == GLFW.GLFW_PRESS && !this.context.isFocused())
        {
            this.easterEggs.onKeyPressed(key);
        }

        if (key == GLFW.GLFW_KEY_ESCAPE && action == GLFW.GLFW_PRESS
            && this.panels.panel instanceof UIFilmPanel filmPanel && filmPanel.getFlightLook().escape())
        {
            return true;
        }

        return super.handleKey(key, scanCode, action, mods);
    }

    @Override
    public boolean mouseScrolled(int x, int y, double horizontal, double vertical)
    {
        if (this.panels.panel instanceof UIFilmPanel filmPanel && filmPanel.getFlightLook().isCapturing())
        {
            this.orbit.scroll((int) vertical);
            return true;
        }

        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override
    public boolean canPause()
    {
        return this.panels.panel != null && this.panels.panel.canPause();
    }

    @Override
    public boolean canRefresh()
    {
        return this.panels.panel != null && this.panels.panel.canRefresh();
    }

    @Override
    public void onOpen(UIBaseMenu oldMenu)
    {
        super.onOpen(oldMenu);

        this.lastPerspective = MinecraftClient.getInstance().options.getPerspective();

        MinecraftClient.getInstance().options.setPerspective(Perspective.FIRST_PERSON);

        if (oldMenu != this)
        {
            this.panels.open();
            this.setPanel(this.panels.panel);
            this.showAnnoyingPopups();
            this.easterEggs.onDashboardOpened();
        }

        BBSModClient.getCameraController().add(this.camera);
    }

    @Override
    public void onClose(UIBaseMenu nextMenu)
    {
        super.onClose(nextMenu);

        if (nextMenu != this)
        {
            /* Any way of leaving (Escape, another screen) restores the game mode */
            EditorSpectatorHelper.restore();
            this.panels.close();
            this.easterEggs.stopAll();
        }

        this.orbit.reset();
        BBSModClient.getCameraController().remove(this.camera);

        MinecraftClient.getInstance().options.setPerspective(this.lastPerspective);
    }

    @Override
    protected void closeMenu()
    {
        EditorSpectatorHelper.restore();
        super.closeMenu();

        if (!this.main.isVisible())
        {
            this.main.setVisible(true);
        }
    }

    protected void registerPanels()
    {
        /* The workspace: films, particles and audio all open from its unified home, so
         * its button is pinned beside settings rather than sitting in the panel strip */
        this.panels.registerPinnedPanel(new UIFilmPanel(this), UIKeys.PANELS_TABS_NEW_TAB, Icons.SERVER);

        this.panels.registerPanel(new UIMorphingPanel(this), UIKeys.MORPHING_TITLE, Icons.MORPH);
        this.panels.registerPanel(new UIModelBlockPanel(this), UIKeys.MODEL_BLOCKS_TITLE, Icons.BLOCK);
        this.panels.registerPanel(new UITextureManagerPanel(this), UIKeys.TEXTURES_TOOLTIP, Icons.MATERIAL);
        CommitUi.install(this);
        this.panels.registerDevPanel(new UICreatorPanel(this), UIKeys.PANELS_UI_CREATOR, Icons.CODE);

        /* Hidden from the task bar, reached through the workspace home instead */
        this.panels.registerHiddenPanel(new UIParticleSchemePanel(this));
        this.panels.registerHiddenPanel(new UIModelSettingsPanel(this));
        this.panels.registerHiddenPanel(new UIAudioEditorPanel(this));

        this.setPanel(this.getPanel(UIFilmPanel.class));
    }

    public <T> T getPanel(Class<T> clazz)
    {
        return this.panels.getPanel(clazz);
    }

    /** Registers an addon menu using native popup, layout and localization behavior. */
    public void registerMenu(String id, IKey label, BooleanSupplier visible,
        Consumer<ContextMenuManager> builder)
    {
        this.menuBar.registerMenu(id, label, visible, builder);
    }

    public void setPanel(UIDashboardPanel panel)
    {
        this.panels.setPanel(panel);
        this.menuBar.resize();
        this.easterEggs.onPanelOpened(panel);
    }

    @Override
    public void update()
    {
        super.update();

        if (this.panels.panel != null)
        {
            this.panels.panel.update();
        }
    }

    @Override
    protected void preRenderMenu(UIRenderingContext context)
    {
        if (!this.main.isVisible())
        {
            if (this.panels.panel != null)
            {
                this.panels.panel.renderPanelBackground(this.context);
            }

            return;
        }

        if (this.panels.panel != null && this.panels.panel.needsBackground())
        {
            this.background(context);
        }
        else
        {
            context.batcher.gradientVBox(0, 0, this.width, this.height / 8, Colors.A25, 0);
            context.batcher.gradientVBox(0, this.height - this.height / 8, this.width, this.height, 0, Colors.A25);
        }
    }

    private void background(UIRenderingContext context)
    {
        this.backgroundArea.set(0, 0, this.width, this.height);
        this.background.render(this.context, this.backgroundArea);
    }

    @Override
    protected void postRenderMenu(UIRenderingContext context)
    {
        this.easterEggs.render(context, this.width, this.height);
    }

    @Override
    public void startRenderFrame(float tickDelta)
    {
        super.startRenderFrame(tickDelta);

        if (this.panels.panel != null)
        {
            this.panels.panel.startRenderFrame(tickDelta);
        }
    }

    public void renderInWorld(WorldRenderContext context)
    {
        super.renderInWorld(context);

        if (this.panels.panel != null)
        {
            this.panels.panel.renderInWorld(context);
        }
    }
}
