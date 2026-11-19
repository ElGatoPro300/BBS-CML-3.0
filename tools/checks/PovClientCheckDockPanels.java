import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.settings.values.ui.PanelPlacement;
import mchorse.bbs_mod.settings.values.ui.ValueEditorLayout;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dock.DockStackTabs;
import mchorse.bbs_mod.ui.dock.FilmDockLayout;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.context.UISimpleContextMenu;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Set;

/** Real tab-context visibility, optional defaults, persistence, resource release and layout undo. */
public final class PovClientCheckDockPanels
{
    private static final class DashboardHost extends UIDashboard
    {
        @Override
        protected void registerPanels()
        {}

        @Override
        public void openWelcomeWizard()
        {}
    }

    private static final class FilmHost extends UIFilmPanel
    {
        FilmHost()
        {
            super(new DashboardHost());
        }

        @Override
        public void fill(Film film)
        {
            this.data = film;
        }

        @Override
        public void onDockLayoutApplied()
        {}
    }

    public static void verify() throws Exception
    {
        ValueEditorLayout original = BBSSettings.editorLayoutSettings;
        Boolean animations = BBSSettings.uiAnimations.getRuntimeValue();
        FilmHost film = null;
        try
        {
            BBSSettings.editorLayoutSettings = new ValueEditorLayout("dock-visibility-check");
            BBSSettings.uiAnimations.setRuntimeValue(false);
            ValueEditorLayout settings = BBSSettings.editorLayoutSettings;
            UIBaseMenu menu = new UIBaseMenu() {};
            MinecraftClient client = MinecraftClient.getInstance();
            menu.context.setup(new UIRenderingContext(new DrawContext(client, client.getBufferBuilders().getEntityVertexConsumers())));
            film = new FilmHost();
            film.fill(new Film());
            film.full(menu.main);
            menu.main.add(film);
            menu.resize(1200, 800);
            settings.setDockUnlocked(ValueEditorLayout.FILM, true);
            settings.setFilmLayoutRoot(film.ensureRequiredPanels(settings.getFilmLayoutRoot()));
            Field dockField = UIFilmPanel.class.getDeclaredField("dock");
            dockField.setAccessible(true);
            FilmDockLayout dock = (FilmDockLayout) dockField.get(film);
            dock.setup(false);
            require(!has(film, "free_camera"), "A new Film unexpectedly mounted the free camera");
            require(!BBSModClient.getWindows().isDetached(film, "free_camera"), "Adding a panel created a native window");
            addThroughMenu(film, menu, "preview", "free_camera");
            require(has(film, "free_camera"), "The actual Add submenu did not restore the optional camera");
            PanelPlacement placement = PanelPlacement.describe(film.getLayoutRoot(), "free_camera");
            film.freeCamera.setActive(true);
            require(film.freeCamera.getView() != null, "The test camera did not allocate a scene lease");
            removeThroughTab(film, menu, "free_camera");
            require(!has(film, "free_camera") && film.getHiddenDockPanels().contains("free_camera"), "Tab removal did not persist hidden state");
            require(film.freeCamera.getView() == null, "Hiding the free camera retained rendering resources");
            BaseType saved = settings.toData();
            ValueEditorLayout reloaded = new ValueEditorLayout("dock-visibility-check");
            reloaded.fromData(saved);
            require(!PanelPlacement.leafIds(reloaded.getFilmLayoutRoot()).contains("free_camera")
                && reloaded.getHiddenPanels(ValueEditorLayout.FILM).contains("free_camera"), "Reloading the layout lost hidden camera state");
            require(dock.undoLayout() && has(film, "free_camera"), "Layout undo did not restore the removed camera");
            removeThroughTab(film, menu, "free_camera");
            addThroughMenu(film, menu, "preview", "free_camera");
            require(placement.equals(PanelPlacement.describe(film.getLayoutRoot(), "free_camera")), "Restoring the camera forgot its placement");
            require(!BBSModClient.getWindows().isDetached(film, "free_camera"), "Restoring the camera unexpectedly opened an OS window");
            settings.setDockUnlocked(ValueEditorLayout.FILM, false);
            ContextMenuManager locked = new ContextMenuManager();
            film.fillDockPanelMenu(locked, "preview");
            require(locked.actions.stream().anyMatch(action -> action.label == UIKeys.GENERAL_REMOVE), "Layout locking disabled the panel visibility commands");
            settings.setHiddenPanels(ValueEditorLayout.FILM, Set.of("main", "editArea", "replaysList", "replayProps", "replayTimeline", "actionTimeline", "free_camera"));
            settings.setFilmLayoutRoot(new EditorLayoutNode.PanelNode("preview"));
            ContextMenuManager last = new ContextMenuManager();
            film.fillDockPanelMenu(last, "preview");
            require(last.actions.stream().noneMatch(action -> action.label == UIKeys.GENERAL_REMOVE), "The last local panel could be removed");
            require(last.actions.stream().anyMatch(action -> action.label == UIKeys.GENERAL_ADD), "The last panel could not restore other panels");
            System.out.println("PASS: actual dock tab Remove/Add submenu, optional camera defaults, persisted hidden state, scene cleanup, placement restore and layout undo");
        }
        finally
        {
            if (film != null) film.freeCamera.close();
            BBSSettings.editorLayoutSettings = original;
            BBSSettings.uiAnimations.setRuntimeValue(animations);
        }
    }

    private static void removeThroughTab(FilmHost film, UIBaseMenu menu, String id)
    {
        DockStackTabs tabs = film.getChildren(DockStackTabs.class).stream()
            .filter(tab -> id.equals(tab.getAnchorPanelId())).findFirst().orElseThrow();
        menu.context.mouseX = tabs.area.x + 5;
        menu.context.mouseY = tabs.area.y + 5;
        menu.context.mouseButton = 1;
        tabs.mouseClicked(menu.context);
        UISimpleContextMenu context = (UISimpleContextMenu) menu.context.contextMenu;
        context.actions.getList().stream().filter(action -> action.label == UIKeys.GENERAL_REMOVE).findFirst().orElseThrow().runnable.run();
        menu.context.closeContextMenu();
    }

    private static void addThroughMenu(FilmHost film, UIBaseMenu menu, String anchor, String id)
    {
        ContextMenuManager manager = new ContextMenuManager();
        film.fillDockPanelMenu(manager, anchor);
        UISimpleContextMenu root = manager.create();
        menu.context.replaceContextMenu(root);
        root.actions.getList().stream().filter(action -> action.label == UIKeys.GENERAL_ADD).findFirst().orElseThrow().runnable.run();
        List<UISimpleContextMenu> menus = menu.overlay.getChildren(UISimpleContextMenu.class);
        UISimpleContextMenu child = menus.stream().filter(item -> item != root).findFirst().orElseThrow();
        child.actions.getList().stream().filter(action -> action.label == film.getDockPanelLabel(id)).findFirst().orElseThrow().runnable.run();
        menu.context.closeContextMenu();
    }

    private static boolean has(UIFilmPanel film, String id)
    {
        return PanelPlacement.leafIds(film.getLayoutRoot()).contains(id);
    }

    private static void require(boolean condition, String message)
    {
        if (!condition) throw new AssertionError(message);
    }
}
