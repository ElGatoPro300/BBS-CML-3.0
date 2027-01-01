package mchorse.bbs_mod.ui.dashboard;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.world.WorldControlHelper;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.mcp.ui.UIMcpBadge;
import mchorse.bbs_mod.projects.ProjectTrail;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.addons.UIAddonsOverlayPanel;
import mchorse.bbs_mod.ui.dashboard.panels.UIDataDashboardPanel;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.film.FilmViewportStrip;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.UIFilmStatusIcons;
import mchorse.bbs_mod.ui.film.UIFilmWorkLogOverlay;
import mchorse.bbs_mod.ui.film.project.FilmProjectActions;
import mchorse.bbs_mod.ui.film.project.MineimatorProjectActions;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIDropdown;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import mchorse.bbs_mod.ui.model.UIModelSettingsPanel;
import mchorse.bbs_mod.ui.model_blocks.UIModelBlockPanel;
import mchorse.bbs_mod.ui.particles.UIParticleSchemePanel;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.context.ContextAction;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.world.level.gamerules.GameRules;

import java.util.HashSet;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The bar of menus along the top of the dashboard.
 *
 * <p>Every item opens the same context menu the rest of BBS uses, so the entries look
 * and behave like every other menu and cost nothing while closed: a menu is built when
 * it is opened and thrown away when it closes.</p>
 *
 * <p>The entries themselves delegate to the dashboard rather than reimplementing
 * anything, so a menu item and the keybind that does the same thing cannot drift.</p>
 */
public class UIMenuBar extends UIElement
{
    private static final FrameMask[] FRAME_MASKS = {
        new FrameMask("2.39:1", 2.39F), new FrameMask("1.85:1", 1.85F), new FrameMask("16:9", 16F / 9F),
        new FrameMask("4:3", 4F / 3F), new FrameMask("1:1", 1F), new FrameMask("4:5", 0.8F), new FrameMask("9:16", 9F / 16F)
    };

    public static final int HEIGHT = 18;

    /** Space either side of a label, and the inset of the first one. */
    private static final int ITEM_PAD = 9;
    private static final int LEFT = 4;
    /** The arrow a row draws to say it opens a menu of its own. */
    private static final int CHEVRON_W = 4;
    private static final int CHEVRON_H = CHEVRON_W * 2 - 1;
    /**
     * A menu takes itself down when clicked outside, and its own button counts as
     * outside. Without this window the same click would reopen it, so it could never
     * be closed by clicking the button again.
     */
    private static final long REOPEN_GRACE_MS = 100L;
    /**
     * Rows draw their icon at the 16 it is in the atlas. Whole multiples of that are
     * the only sizes that stay crisp, since every source pixel then lands on a whole
     * number of screen pixels; anything in between resamples and comes out muddy.
     */
    private static final int ICON = 16;
    private static final int ICON_X = 5;
    private static final int LABEL_X = ICON_X + ICON + 5;

    private final UIDashboard dashboard;
    private final UIElement items;
    private final UIFilmStatusIcons filmStatus;
    private final Set<String> addonIds = new HashSet<>();

    /** Width every menu in the bar takes, measured off the File menu once. */
    private int menuWidth;
    /** Rows in a submenu do not drive hovering, or pointing at one would close it. */
    private boolean buildingSubmenu;
    /** The row whose submenu is up, so hovering it again is not a reopen. */
    private ContextAction submenuOwner;

    public UIMenuBar(UIDashboard dashboard)
    {
        this.dashboard = dashboard;

        this.items = new UIElement();
        this.items.relative(this).x(LEFT).y(0).h(1F).row(0).resize();

        this.items.add(
            new UIMenuBrand(UIKeys.MENU_BBS, () -> this.dashboard.getEasterEggs().onBrandClicked()),
            this.item(UIKeys.MENU_FILE, this::fileMenu).badge(this::hasUnsavedChanges),
            this.item(UIKeys.MENU_EDIT, this::editMenu),
            this.item(UIKeys.MENU_TOOLS, this::toolsMenu),
            this.item(UIKeys.MENU_WINDOW, this::windowMenu),
            this.item(UIKeys.MENU_WORLD, this::worldMenu),
            this.item(UIKeys.MENU_HELP, this::helpMenu)
        );

        this.filmStatus = new UIFilmStatusIcons(dashboard);
        this.filmStatus.relative(this).x(1F, -UIFilmStatusIcons.WIDTH - 4).y(0).w(UIFilmStatusIcons.WIDTH).h(1F);

        UILocalServerBadge localBadge = new UILocalServerBadge();
        localBadge.relative(this).x(1F, -UIFilmStatusIcons.WIDTH - UIMcpBadge.WIDTH - UILocalServerBadge.MAX_WIDTH - 10).y(0).w(UILocalServerBadge.MAX_WIDTH).h(1F);

        UIMcpBadge mcpBadge = new UIMcpBadge();
        mcpBadge.relative(this).x(1F, -UIFilmStatusIcons.WIDTH - UIMcpBadge.WIDTH - 6).y(0).w(UIMcpBadge.WIDTH).h(1F);

        this.add(new UIRenderable(this::renderBackground), this.items, localBadge, mcpBadge, this.filmStatus);
    }

    public void registerMenu(String id, IKey label, BooleanSupplier visible, Consumer<ContextMenuManager> builder)
    {
        if (!this.addonIds.add(id))
        {
            throw new IllegalArgumentException("Duplicate dashboard menu: " + id);
        }
        UIMenuItem item = this.item(label, builder);
        item.visibility = visible;
        this.items.add(item);
        this.resize();
    }

    /** @return whether the panel that is open has data with changes that are not saved */
    private boolean hasUnsavedChanges()
    {
        return this.dashboard.getPanels().panel instanceof UIDataDashboardPanel<?> panel && panel.getData() != null && panel.hasUnsavedChanges();
    }

    /** A small red dot, round, centered on the point: the mark of something that is pending. */
    private static void dot(UIContext context, int cx, int cy)
    {
        int color = Colors.RED;

        context.batcher.box(cx - 1, cy - 2, cx + 2, cy + 3, color);
        context.batcher.box(cx - 2, cy - 1, cx + 3, cy + 2, color);
    }

    private UIMenuItem item(IKey label, Consumer<ContextMenuManager> builder)
    {
        return new UIMenuItem(label, builder);
    }

    @Override
    public void resize()
    {
        this.menuWidth = 0;

        for (IUIElement element : this.items.getChildren())
        {
            if (element instanceof UIMenuBrand brand)
            {
                brand.updateWidth();
            }
            else if (element instanceof UIMenuItem item)
            {
                item.updateWidth();
            }
        }

        super.resize();
    }

    /**
     * Hang a submenu off the row that opened it, leaving that row's own menu up. The
     * parent is whatever menu is currently open, which is the one the row lives in.
     */
    private void openSubmenu(ContextAction owner, Area row, Consumer<ContextMenuManager> builder)
    {
        UIContext context = this.getContext();

        if (!(context != null && context.contextMenu instanceof UIDropdown.UIDropdownList parent))
        {
            return;
        }

        UIDropdown.UIDropdownList list = new UIDropdown.UIDropdownList(row, true)
            .minWidth(this.getMenuWidth(context));
        ContextMenuManager manager = new ContextMenuManager().custom(list);

        this.buildingSubmenu = true;
        builder.accept(manager);
        this.buildingSubmenu = false;

        manager.create();

        this.submenuOwner = owner;
        parent.openSubmenu(context, list);
    }

    private void openMenu(UIMenuItem item)
    {
        UIContext context = this.getContext();

        if (context == null)
        {
            return;
        }

        ContextMenuManager manager = new ContextMenuManager()
            .custom(new UIDropdown.UIDropdownList(item.area).minWidth(this.getMenuWidth(context)))
            .onClose((e) ->
            {
                item.closedAt = System.currentTimeMillis();
                this.submenuOwner = null;
            });

        item.builder.accept(manager);
        context.replaceContextMenu(manager.create());
    }

    /**
     * The File menu's width, which every menu in the bar then takes as its minimum so
     * they all line up. Measured once off the real rows rather than being a number
     * picked by hand, so it keeps up with the font and with what File holds.
     */
    private int getMenuWidth(UIContext context)
    {
        if (this.menuWidth == 0)
        {
            ContextMenuManager manager = new ContextMenuManager();

            this.fileMenu(manager);

            for (ContextAction action : manager.actions)
            {
                this.menuWidth = Math.max(this.menuWidth, action.getWidth(context.batcher.getFont()));
            }
        }

        return this.menuWidth;
    }

    /**
     * Follow the pointer across a menu: a row that owns a submenu opens it, and any
     * other row closes whatever is open. Only rows in the menu the bar itself opened
     * take part, or pointing at something inside a submenu would close that submenu.
     */
    private void hoverRow(ContextAction action)
    {
        if (action == this.submenuOwner)
        {
            return;
        }

        UIContext context = this.getContext();

        if (context == null)
        {
            return;
        }

        /* Claimed now, before the work below is put off to the start of the next frame:
         * this runs from render, so otherwise every frame in between would queue the
         * same open again. */
        this.submenuOwner = action instanceof UISubmenu ? action : null;

        /*
         * Opening or closing a menu adds to or removes from the overlay, and this runs
         * while the overlay is walking its children to draw them, which blows up. The
         * menu drains these before the next frame starts instead.
         */
        if (action instanceof UISubmenu submenu)
        {
            context.defer(submenu::open);
        }
        else if (context.contextMenu instanceof UIDropdown.UIDropdownList parent)
        {
            context.defer(parent::closeSubmenu);
        }
    }

    private void renderBackground(UIContext context)
    {
        this.filmStatus.refresh();

        int ey = this.area.ey();

        if (BBSSettings.isSurfaceBlur())
        {
            UIHomeBackground.renderAuroraSurface(context, this.area);
        }
        else
        {
            context.batcher.box(this.area.x, this.area.y, this.area.ex(), ey, BBSSettings.neutralDarkest());
        }

        context.batcher.box(this.area.x, ey - 1, this.area.ex(), ey,
            BBSSettings.outlineFor(BBSSettings.neutralDarkest()));
    }

    /* Menus */

    private void fileMenu(ContextMenuManager menu)
    {
        menu.action(new UISubmenu(Icons.ADD, UIKeys.MENU_NEW, this::newMenu));
        this.row(menu, Icons.FOLDER, UIKeys.MENU_OPEN, this.dashboard::openAsset);

        if (this.dashboard.getPanels().panel instanceof UIDataDashboardPanel<?> panel && panel.getData() != null)
        {
            this.saveRow(menu, panel);
        }

        menu.action(new UISubmenu(Icons.TIME, UIKeys.MENU_RECENT, this::recentMenu));
        UIFilmPanel film = this.dashboard.getPanels().panel instanceof UIFilmPanel active
            ? active : this.dashboard.getPanel(UIFilmPanel.class);
        if (film != null)
        {
            if (this.dashboard.getPanels().panel == film && film.getData() != null)
            {
                this.row(menu, Icons.REFRESH, UIKeys.FILM_BACKUPS_MENU, film::openBackupsOverlay);
                this.row(menu, Icons.UPLOAD, UIKeys.FILM_PROJECT_EXPORT, () -> FilmProjectActions.exportProject(film));
                this.checkRow(menu, () -> film.getData().worldExport.enabled.get(), UIKeys.FILM_PROJECT_WORLD,
                    () -> BaseValue.edit(film.getData().worldExport.enabled, (value) -> value.set(!value.get())));
            }

            this.row(menu, Icons.FOLDER, UIKeys.FILM_PROJECT_IMPORT, () -> FilmProjectActions.chooseImport(film));
            this.row(menu, Icons.FOLDER, UIKeys.FILM_MINEIMATOR_IMPORT, () -> MineimatorProjectActions.chooseImport(film));
        }
        this.row(menu, Icons.SETTINGS, UIKeys.CONFIG_TITLE, this.dashboard::openSettings);
    }

    /**
     * A row that carries something out. Picking one takes the whole bar down, submenu
     * and menu together: the stock menu only removes the list the row lived in, which
     * for a submenu entry would leave the menu it hangs off still open behind it.
     */
    private void row(ContextMenuManager menu, Icon icon, IKey label, Runnable runnable)
    {
        this.row(menu, icon, false, label, runnable);
    }

    private void checkRow(ContextMenuManager menu, BooleanSupplier active, IKey label, Runnable runnable)
    {
        UIMenuAction row = new UIMenuAction(Icons.CHECKMARK, !active.getAsBoolean(), label, runnable);

        row.stayOpen = true;
        row.live = () -> active.getAsBoolean() ? Icons.CHECKMARK : Icons.NONE;
        row.liveDimmed = () -> !active.getAsBoolean();
        menu.action(row);
    }

    /** The row that saves the panel that is open: with the icon that already has the red dot of something pending while it has changes that are not saved. */
    private void saveRow(ContextMenuManager menu, UIDataDashboardPanel<?> panel)
    {
        UIMenuAction row = new UIMenuAction(panel.hasUnsavedChanges() ? Icons.SAVE : Icons.SAVED, false, UIKeys.GENERAL_SAVE, () ->
        {
            this.closeMenus();
            panel.saveManually();
        });

        row.live = () -> panel.hasUnsavedChanges() ? Icons.SAVE : Icons.SAVED;
        row.tooltip(UIKeys.GENERAL_SAVE_SHORTCUT);
        menu.action(row);
    }

    private void row(ContextMenuManager menu, Icon icon, boolean dimmed, IKey label, Runnable runnable)
    {
        menu.action(new UIMenuAction(icon, dimmed, label, () ->
        {
            this.closeMenus();
            runnable.run();
        }));
    }

    private void closeMenus()
    {
        UIContext context = this.getContext();

        if (context != null)
        {
            /* Closes the head of the chain, which takes its submenu with it */
            context.closeContextMenu();
        }
    }

    /** Creating goes through the home screen's own flow, so the prompt is the same one. */
    private void newMenu(ContextMenuManager menu)
    {
        UIFilmPanel film = this.dashboard.getPanel(UIFilmPanel.class);

        if (film == null || film.selectionPanel == null)
        {
            return;
        }

        /* The home screen may not be in the interface (another editor is open), so the window goes in the context of the menu bar */
        UIContext context = this.getContext();

        for (ContentType type : film.selectionPanel.getTypes())
        {
            if (!type.canCreate())
            {
                continue;
            }
            this.row(menu, film.selectionPanel.getTypeIcon(type), film.selectionPanel.getTypeLabel(type),
                () -> film.selectionPanel.addTyped(type, context));
        }
    }

    /** The projects opened most recently, newest first, across every editor. */
    private void recentMenu(ContextMenuManager menu)
    {
        for (ProjectTrail.Entry entry : ProjectTrail.get())
        {
            ContentType type = ContentType.getType(entry.typeId());

            if (type == null)
            {
                continue;
            }

            UIDataDashboardPanel panel = type.get(this.dashboard);

            if (panel != null)
            {
                this.row(menu, this.dashboard.getRecentIcon(type), IKey.raw(entry.id()),
                    () -> this.dashboard.openProject(type, entry.id()));
            }
        }
    }

    private void editMenu(ContextMenuManager menu)
    {
        this.row(menu, Icons.UNDO, UIKeys.MENU_UNDO, this::undoActive);
        this.row(menu, Icons.REDO, UIKeys.MENU_REDO, this::redoActive);
    }

    private void undoActive()
    {
        if (this.dashboard.getPanels().panel instanceof UIModelSettingsPanel models)
        {
            models.history(false);
            return;
        }
        if (this.dashboard.getPanels().panel instanceof UIFilmPanel film)
        {
            film.undo();
        }
        else if (this.dashboard.getPanels().panel instanceof UIModelBlockPanel modelBlocks)
        {
            modelBlocks.undo();
        }
        else if (this.dashboard.getPanels().panel instanceof UIParticleSchemePanel particles)
        {
            particles.undo();
        }
    }

    private void redoActive()
    {
        if (this.dashboard.getPanels().panel instanceof UIModelSettingsPanel models)
        {
            models.history(true);
            return;
        }
        if (this.dashboard.getPanels().panel instanceof UIFilmPanel film)
        {
            film.redo();
        }
        else if (this.dashboard.getPanels().panel instanceof UIModelBlockPanel modelBlocks)
        {
            modelBlocks.redo();
        }
        else if (this.dashboard.getPanels().panel instanceof UIParticleSchemePanel particles)
        {
            particles.redo();
        }
    }

    private void toolsMenu(ContextMenuManager menu)
    {
        this.row(menu, Icons.BLOCK, UIKeys.ADDONS_TITLE, () ->
            UIOverlay.addOverlay(this.getContext(), new UIAddonsOverlayPanel(this.dashboard.news()), 0.85F, 0.8F));

        this.submenu(menu, Icons.WRENCH, UIKeys.MENU_TOOLS_EDITOR, this::editorToolsMenu);
        this.submenu(menu, Icons.LAYOUT, UIKeys.MENU_TOOLS_GUIDES, this::guidesToolsMenu);
        this.submenu(menu, Icons.FRUSTUM, UIKeys.FILM_GUIDES_FRAME_MASK, this::frameMaskMenu);
        this.film((film) ->
        {
            if (film.getData() != null)
            {
                this.submenu(menu, Icons.BOOKMARK, UIKeys.FILM_VIEW_SAVED, film.getViewNavigation()::fillSavedViews);
            }
        });
        this.submenu(menu, Icons.TIME, UIKeys.MENU_TOOLS_HISTORY, this::historyToolsMenu);
        this.submenu(menu, Icons.GLOBE, UIKeys.MENU_TOOLS_COLLABORATION, this::collabToolsMenu);
    }

    private void guidesToolsMenu(ContextMenuManager menu)
    {
        this.checkRow(menu, BBSSettings.editorRuleOfThirds::get, UIKeys.FILM_GUIDES_RULE_OF_THIRDS,
            () -> FilmViewportStrip.toggleGuide(BBSSettings.editorRuleOfThirds));
        this.checkRow(menu, BBSSettings.editorCenterLines::get, UIKeys.FILM_GUIDES_CENTER_LINES,
            () -> FilmViewportStrip.toggleGuide(BBSSettings.editorCenterLines));
        this.checkRow(menu, BBSSettings.editorCrosshair::get, UIKeys.FILM_GUIDES_CROSSHAIR,
            () -> FilmViewportStrip.toggleGuide(BBSSettings.editorCrosshair));
        this.checkRow(menu, BBSSettings.editorSafeMargins::get, UIKeys.FILM_GUIDES_SAFE_MARGINS,
            () -> FilmViewportStrip.toggleGuide(BBSSettings.editorSafeMargins));
    }

    private void frameMaskMenu(ContextMenuManager menu)
    {
        for (FrameMask mask : FRAME_MASKS)
        {
            this.checkRow(menu, () -> BBSSettings.editorFrameMask.get() == mask.aspect(), IKey.constant(mask.name()),
                () -> FilmViewportStrip.toggleFrameMask(mask.aspect()));
        }
    }

    private record FrameMask(String name, float aspect)
    {}

    private void editorToolsMenu(ContextMenuManager menu)
    {
        DashboardWindowActions actions = this.activeWindowActions();

        if (actions != null)
        {
            actions.fillToolsMenu(menu);
        }

        this.film((film) ->
        {
            if (film.getData() != null)
            {
                this.checkRow(menu, BBSSettings.editorLoop::get,
                    UIKeys.CAMERA_EDITOR_KEYS_LOOPING_TITLE, () -> BBSSettings.editorLoop.set(!BBSSettings.editorLoop.get()));
            }
        });
    }

    private void historyToolsMenu(ContextMenuManager menu)
    {
        DashboardWindowActions actions = this.activeWindowActions();

        if (actions != null)
        {
            actions.fillHistoryToolsMenu(menu);
        }

        this.film((film) ->
        {
            if (film.getData() != null)
            {
                menu.action(Icons.TIME, UIKeys.FILM_WORK_LOG, () ->
                    UIOverlay.addOverlay(this.getContext(), new UIFilmWorkLogOverlay(film.getData()), 360, 0.6F));
            }
        });
    }

    private void collabToolsMenu(ContextMenuManager menu)
    {
        menu.action(Icons.USER, UIKeys.COLLAB_HUB_TITLE, this.dashboard::openCollabHub);
        menu.action(Icons.GRAPH, UIKeys.COLLAB_COMMITS_TITLE, this.dashboard::openFilmCommits);
        menu.action(Icons.GLOBE, UIKeys.COLLAB_BEHAVIORS_TITLE, this.dashboard::openServerBehaviors);

        DashboardWindowActions actions = this.activeWindowActions();

        if (actions != null)
        {
            actions.fillCollabToolsMenu(menu);
        }
    }

    private DashboardWindowActions activeWindowActions()
    {
        if (this.dashboard.getPanels().panel instanceof UIDataDashboardPanel<?> panel
            && panel.getData() != null && panel instanceof DashboardWindowActions actions)
        {
            return actions;
        }

        return null;
    }

    private void appendActions(ContextMenuManager menu, Consumer<ContextMenuManager> builder)
    {
        ContextMenuManager actions = new ContextMenuManager();

        builder.accept(actions);

        for (ContextAction action : actions.actions)
        {
            if (action instanceof UIMenuAction menuAction)
            {
                menu.action(menuAction);
            }
            else
            {
                this.row(menu, action.icon, action.label, action.runnable);
            }
        }
    }

    private void windowMenu(ContextMenuManager menu)
    {
        DashboardWindowActions actions = this.activeWindowActions();

        if (actions != null)
        {
            this.submenu(menu, Icons.LAYOUT, UIKeys.FILM_WORKSPACE_PANELS, actions::fillPanelsMenu);
            this.submenu(menu, Icons.LAYOUT, UIKeys.FILM_WORKSPACE_LAYOUT, actions::fillLayoutMenu);
        }

        this.row(menu, Icons.VISIBLE, UIKeys.DASHBOARD_CONTEXT_TOGGLE_VISIBILITY, this.dashboard::toggleInterface);
        this.row(menu, Icons.WRENCH, UIKeys.UTILITY_TITLE, this.dashboard::openUtilityPanel);
    }

    private void submenu(ContextMenuManager menu, Icon icon, IKey label, Consumer<ContextMenuManager> builder)
    {
        ContextMenuManager actions = new ContextMenuManager();
        builder.accept(actions);
        if (!actions.actions.isEmpty())
        {
            menu.action(new UISubmenu(icon, label, submenu -> this.appendActions(submenu, builder)));
        }
    }

    private void worldMenu(ContextMenuManager menu)
    {
        menu.action(new UISubmenu(Icons.TIME, UIKeys.WORLD_SECTION_TIME, this::timeMenu));
        menu.action(new UISubmenu(Icons.SUN, UIKeys.WORLD_SECTION_WEATHER, this::weatherMenu));
        menu.action(new UISubmenu(Icons.CHICKEN, UIKeys.WORLD_SECTION_MOBS, this::mobsMenu));
        menu.action(new UISubmenu(Icons.LIGHT, UIKeys.WORLD_SECTION_GAMMA, this::gammaMenu));
        menu.action(new UISubmenu(Icons.ORBIT, UIKeys.WORLD_SUN_PATH_ROTATION, this::sunPathMenu));
    }

    private void timeMenu(ContextMenuManager menu)
    {
        this.checkRow(menu, () -> !WorldControlHelper.readGamerule(GameRules.RULE_DAYLIGHT, true), UIKeys.WORLD_FREEZE_TIME, () ->
            WorldControlHelper.setGamerule(GameRules.RULE_DAYLIGHT, !WorldControlHelper.readGamerule(GameRules.RULE_DAYLIGHT, true)));

        this.row(menu, Icons.SUN, UIKeys.WORLD_TIME_DAY, () -> WorldControlHelper.setTimeOfDay(1000L));
        this.row(menu, Icons.SUN, UIKeys.WORLD_TIME_NOON, () -> WorldControlHelper.setTimeOfDay(6000L));
        this.row(menu, Icons.MOON, UIKeys.WORLD_TIME_NIGHT, () -> WorldControlHelper.setTimeOfDay(13000L));
        this.row(menu, Icons.MOON, UIKeys.WORLD_TIME_MIDNIGHT, () -> WorldControlHelper.setTimeOfDay(18000L));
    }

    /** The turn of the sun's path, in steps of an eighth of a turn; the fine value is the world setting of the same name. */
    private void sunPathMenu(ContextMenuManager menu)
    {
        for (int degrees : new int[] {0, 45, 90, 135, 180, -45, -90, -135})
        {
            this.checkRow(menu, () -> Math.abs(WorldControlHelper.getSunPathRotation() - degrees) < 0.5F, IKey.constant(degrees + "\u00b0"), () ->
                WorldControlHelper.setSunPathRotation(degrees));
        }
    }

    private void weatherMenu(ContextMenuManager menu)
    {
        this.checkRow(menu, () -> !WorldControlHelper.readGamerule(GameRules.RULE_WEATHER_CYCLE, true), UIKeys.WORLD_PAUSE_WEATHER, () ->
            WorldControlHelper.setGamerule(GameRules.RULE_WEATHER_CYCLE, !WorldControlHelper.readGamerule(GameRules.RULE_WEATHER_CYCLE, true)));

        this.row(menu, Icons.SUN, UIKeys.WORLD_WEATHER_CLEAR, WorldControlHelper::setWeatherClear);
        this.row(menu, Icons.DROP, UIKeys.WORLD_WEATHER_RAIN, WorldControlHelper::setWeatherRain);
        this.row(menu, Icons.SNOWFLAKE, UIKeys.WORLD_WEATHER_THUNDER, WorldControlHelper::setWeatherThunder);
    }

    private void mobsMenu(ContextMenuManager menu)
    {
        this.checkRow(menu, () -> WorldControlHelper.readGamerule(GameRules.RULE_DOMOBSPAWNING, true), UIKeys.WORLD_MOB_SPAWN, () ->
            WorldControlHelper.setGamerule(GameRules.RULE_DOMOBSPAWNING, !WorldControlHelper.readGamerule(GameRules.RULE_DOMOBSPAWNING, true)));

        this.row(menu, Icons.TRASH, UIKeys.WORLD_KILL_ALL_MOBS, () -> WorldControlHelper.killAllMobs(null));
    }

    private void gammaMenu(ContextMenuManager menu)
    {
        boolean nightVision = WorldControlHelper.hasNightVision();
        this.row(menu, Icons.VISIBLE, UIKeys.WORLD_GAMMA_NIGHT_VISION, () ->
            WorldControlHelper.setNightVision(!nightVision));

        this.row(menu, Icons.LIGHT, UIKeys.WORLD_GAMMA_NORMAL, () -> WorldControlHelper.setGammaPercent(100D));
        this.row(menu, Icons.SPHERE, UIKeys.WORLD_GAMMA_SEMI, () -> WorldControlHelper.setGammaPercent(750D));
        this.row(menu, Icons.SUN, UIKeys.WORLD_GAMMA_FULL, () -> WorldControlHelper.setGammaPercent(1500D));

        if (WorldControlHelper.isGammaOverrideEnabled())
        {
            this.row(menu, Icons.CLOSE, UIKeys.WORLD_GAMMA_OVERRIDE, WorldControlHelper::clearGammaOverride);
        }
    }

    private void helpMenu(ContextMenuManager menu)
    {
        this.row(menu, Icons.SPHERE, UIKeys.WELCOME_TITLE, this.dashboard::openWelcomeWizard);
        this.row(menu, Icons.KEY, UIKeys.MENU_KEYBINDS, this.dashboard::openSettings);
        this.row(menu, Icons.FAVORITE, UIKeys.ACHIEVEMENTS_TITLE, this.dashboard::openAchievements);
        this.row(menu, Icons.HELP, UIKeys.ABOUT_TITLE, this.dashboard::openAbout);
    }

    /* Entries */

    /** Film-only tools. Undo/redo use {@link #undoActive}. */
    private void film(Consumer<UIFilmPanel> action)
    {
        if (this.dashboard.getPanels().panel instanceof UIFilmPanel film)
        {
            action.accept(film);
        }
    }

    /**
     * A menu row. Same as the stock one but for the icon, which the base draws at the
     * atlas's own 16 with a 22 wide gutter; here it is scaled down and the label pulled
     * in to match, so the bar's menus read tighter than a right click menu.
     */
    private class UIMenuAction extends ContextAction
    {
        /** Whether pointing at this row drives the submenu, see {@link #hoverRow}. */
        private final boolean hovers;
        private final boolean dimmed;
        private boolean stayOpen;
        private BooleanSupplier liveDimmed;
        /** The icon read every frame, for a row of a menu that stays open while what it shows changes (the save row, with a Ctrl+S): {@code null} for the fixed icon. */
        private Supplier<Icon> live;

        public UIMenuAction(Icon icon, IKey label, Runnable runnable)
        {
            this(icon, false, label, runnable);
        }

        public UIMenuAction(Icon icon, boolean dimmed, IKey label, Runnable runnable)
        {
            super(icon, label, runnable);

            this.dimmed = dimmed;
            this.hovers = !UIMenuBar.this.buildingSubmenu;
        }

        @Override
        public boolean closesMenu()
        {
            return !this.stayOpen;
        }

        @Override
        public int getWidth(FontRenderer font)
        {
            return LABEL_X + font.getWidth(this.label.get()) + ICON_X;
        }

        @Override
        public void render(UIContext context, FontRenderer font, int x, int y, int w, int h, boolean hover, boolean selected)
        {
            if (hover && this.hovers)
            {
                UIMenuBar.this.hoverRow(this);
            }

            this.renderBackground(context, x, y, w, h, hover, selected);

            boolean isDimmed = this.liveDimmed != null ? this.liveDimmed.getAsBoolean() : this.dimmed;
            Icon icon = this.live == null ? this.icon : this.live.get();

            if (icon != null && icon != Icons.NONE && icon.texture != null)
            {
                Texture texture = BBSModClient.getTextures().getTexture(icon.texture);

                if (texture != null && texture != BBSModClient.getTextures().getError())
                {
                    int iconColor = isDimmed ? Colors.setA(Colors.WHITE, 0.25F) : Colors.WHITE;

                    context.batcher.texturedBox(texture, iconColor, x + ICON_X, y + (h - ICON) / 2, ICON, ICON,
                        icon.x, icon.y, icon.x + icon.w, icon.y + icon.h,
                        icon.textureW, icon.textureH);
                }
            }

            int textColor = isDimmed && !hover ? Colors.setA(Colors.WHITE, 0.75F) : Colors.WHITE;
            context.batcher.text(this.label.get(), x + LABEL_X, y + (h - font.getHeight()) / 2 + 1, textColor, false);
        }
    }

    /** A row that opens a menu of its own beside itself instead of doing something. */
    private class UISubmenu extends UIMenuAction
    {
        /** Filled in as the row draws, so the submenu knows where to hang off it. */
        private final Area row = new Area();

        private final Consumer<ContextMenuManager> builder;

        public UISubmenu(Icon icon, IKey label, Consumer<ContextMenuManager> builder)
        {
            super(icon, false, label, null);

            this.builder = builder;
            this.runnable = this::open;
        }

        private void open()
        {
            UIMenuBar.this.openSubmenu(this, this.row, this.builder);
        }

        @Override
        public boolean closesMenu()
        {
            return false;
        }

        @Override
        public int getWidth(FontRenderer font)
        {
            return super.getWidth(font) + CHEVRON_W + 8;
        }

        @Override
        public void render(UIContext context, FontRenderer font, int x, int y, int w, int h, boolean hover, boolean selected)
        {
            super.render(context, font, x, y, w, h, hover, selected);

            this.row.set(x, y, w, h);

            int cx = x + w - CHEVRON_W - 5;
            int cy = y + (h - CHEVRON_H) / 2;

            for (int i = 0; i < CHEVRON_W; i++)
            {
                context.batcher.box(cx + i, cy + i, cx + i + 1, cy + CHEVRON_H - i, Colors.WHITE);
            }
        }
    }

    private void saveCurrent()
    {
        if (this.dashboard.getPanels().panel instanceof UIDataDashboardPanel<?> data)
        {
            data.save();
        }
    }

    /** The name at the head of the bar. Sits there and is read, unless poked 15 times. */
    private static class UIMenuBrand extends UIElement
    {
        private final IKey label;
        private final Runnable onPoke;

        public UIMenuBrand(IKey label, Runnable onPoke)
        {
            this.label = label;
            this.onPoke = onPoke;

            this.updateWidth();
            this.h(HEIGHT);
        }

        @Override
        public boolean subMouseClicked(UIContext context)
        {
            if (this.area.isInside(context) && context.mouseButton == 0 && this.onPoke != null)
            {
                this.onPoke.run();

                return true;
            }

            return super.subMouseClicked(context);
        }

        public void updateWidth()
        {
            this.w(Batcher2D.getDefaultTextRenderer().getWidth(this.label.get()) + ITEM_PAD * 2);
        }

        @Override
        public void resize()
        {
            this.updateWidth();
            super.resize();
        }

        @Override
        public void render(UIContext context)
        {
            FontRenderer font = context.batcher.getFont();
            String text = font.limitToWidth(this.label.get(), Math.max(10, this.area.w - 4));

            context.batcher.text(text, this.area.mx(font.getWidth(text)), this.area.my(font.getHeight()), Colors.WHITE);

            super.render(context);
        }
    }

    /** One button in the bar, opening its menu right under itself. */
    private class UIMenuItem extends UIElement
    {
        private BooleanSupplier visibility = () -> true;
        /** Whether the item shows the mark of something pending. */
        private BooleanSupplier badge = () -> false;
        private final IKey label;
        private final Consumer<ContextMenuManager> builder;

        /** When this item's menu last closed. See {@link #REOPEN_GRACE_MS}. */
        private long closedAt;

        public UIMenuItem(IKey label, Consumer<ContextMenuManager> builder)
        {
            this.label = label;
            this.builder = builder;
            this.tooltip(label);

            this.updateWidth();
            this.h(HEIGHT);
        }

        public UIMenuItem badge(BooleanSupplier badge)
        {
            this.badge = badge;

            return this;
        }

        public void updateWidth()
        {
            this.setVisible(this.visibility.getAsBoolean());
            this.w(this.isVisible() ? Batcher2D.getDefaultTextRenderer().getWidth(this.label.get()) + ITEM_PAD * 2 : 0);
        }

        @Override
        public void resize()
        {
            this.updateWidth();
            super.resize();
        }

        @Override
        public boolean subMouseClicked(UIContext context)
        {
            if (this.area.isInside(context))
            {
                /* The menu has already taken itself down by the time this runs, so a
                 * click on the open button leaves it closed rather than reopening it */
                if (System.currentTimeMillis() - this.closedAt > REOPEN_GRACE_MS)
                {
                    UIMenuBar.this.openMenu(this);
                }

                UIUtils.playClick();

                return true;
            }

            return super.subMouseClicked(context);
        }

        @Override
        public void render(UIContext context)
        {
            boolean hover = this.area.isInside(context);
            FontRenderer font = context.batcher.getFont();
            String text = font.limitToWidth(this.label.get(), Math.max(10, this.area.w - 4));

            if (hover)
            {
                this.area.render(context.batcher, Colors.A25);
            }

            context.batcher.text(text, this.area.mx(font.getWidth(text)), this.area.my(font.getHeight()),
                hover ? Colors.WHITE : Colors.setA(Colors.WHITE, 0.75F));

            if (this.badge.getAsBoolean())
            {
                dot(context, this.area.mx() + font.getWidth(text) / 2 + 5, this.area.my() - font.getHeight() / 2 + 1);
            }

            super.render(context);
        }
    }
}
