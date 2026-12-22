package mchorse.bbs_mod.ui.windows;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.settings.values.ui.DetachedWindowPlacement;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.utils.UIOrbitCamera;
import mchorse.bbs_mod.ui.dock.DockLayoutHost;
import mchorse.bbs_mod.ui.dock.DockStackCollector;
import mchorse.bbs_mod.ui.dock.FilmDockLayout;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.views.UIFreeCameraPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIMessageOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Native windows and scoped input/render context. All operations run on the client thread.
 */
public final class DetachedWindowManager
{
    private static final Logger LOGGER = LoggerFactory.getLogger("BBS windows");

    private final List<DockDetachSession> sessions = new ArrayList<>();
    /** Panels whose window failed: they stay docked until the user detaches them again. */
    private final Set<String> failed = new HashSet<>();
    private DetachedWindow active;
    private boolean rendering;

    public DetachedWindow getActive()
    {
        return this.active;
    }

    public DetachedWindow getInputWindow()
    {
        if (this.active != null)
        {
            return this.active;
        }

        for (DockDetachSession session : this.sessions)
        {
            DetachedPanelMenu menu = session.window.getMenu();

            if (session.window.isFocused() && (menu.isPreview() || menu.getPanel() instanceof UIFreeCameraPanel))
            {
                return session.window;
            }
        }

        return null;
    }

    public boolean isRendering()
    {
        return this.rendering;
    }

    public int size()
    {
        return this.sessions.size();
    }

    public boolean hasPreview()
    {
        return this.sessions.stream().anyMatch(session -> session.window.getMenu().isPreview());
    }

    public boolean isDetached(DockLayoutHost host, String id)
    {
        return this.sessions.stream().anyMatch(session -> session.host == host && session.panelId.equals(id));
    }

    public DetachedWindow getPreview(UIFilmPanel film)
    {
        for (DockDetachSession session : this.sessions)
        {
            if (session.host == film && session.window.getMenu().isPreview())
            {
                return session.window;
            }
        }

        return null;
    }

    public DetachedWindow getFlightWindow(UIOrbitCamera camera)
    {
        for (DockDetachSession session : this.sessions)
        {
            UIFilmPanel film = (UIFilmPanel) session.host;

            if (film.dashboard.orbitUI == camera && film.isFlying() && session.window.getMenu().isPreview())
            {
                return session.window;
            }
        }

        return null;
    }

    public Map<String, UIElement> dockPanels(DockLayoutHost host, Map<String, UIElement> original)
    {
        Map<String, UIElement> result = new LinkedHashMap<>(original);

        for (DockDetachSession session : this.sessions)
        {
            if (session.host == host)
            {
                result.remove(session.panelId);
            }
        }

        return result;
    }

    public EditorLayoutNode dockTree(DockLayoutHost host, EditorLayoutNode root)
    {
        for (DockDetachSession session : this.sessions)
        {
            if (session.host == host)
            {
                root = EditorLayoutNode.copyWithRemovedPanel(root, session.panelId);
            }
        }

        return root;
    }

    public DetachedWindow detach(FilmDockLayout layout, String id)
    {
        if (layout.getHost().isLayoutLocked())
        {
            return null;
        }

        this.failed.remove(id);

        return this.open(layout, id, true);
    }

    /**
     * Opens the window of a panel in the last place it had.
     *
     * @param focus whether the window takes the keyboard; one that comes back by itself doesn't
     */
    private DetachedWindow open(FilmDockLayout layout, String id, boolean focus)
    {
        DockLayoutHost host = layout.getHost();
        UIElement panel = host.getDockPanels().get(id);

        if (!host.isDockLayoutInteractionEnabled() || !(host instanceof UIFilmPanel film)
            || this.isDetached(host, id) || panel == null || panel.getParent() == null || panel.getContext() == null)
        {
            return null;
        }

        DetachedWindow window = null;
        DockDetachSession session = null;

        try
        {
            String label = host.getDockPanelLabel(id) == null ? id : host.getDockPanelLabel(id).get();

            window = new DetachedWindow(this, UIKeys.WINDOWS_TITLE.get() + " - " + label,
                BBSSettings.editorLayoutSettings.getWindow(id));
            session = new DockDetachSession(layout, id, panel, window);
            session.ownerMenu.context.unfocus();
            window.installPanel(panel, film, id);
            session.mountContent();
            window.getMenu().resize(window.getViewport().width(), window.getViewport().height());
            this.sessions.add(session);
            layout.clearPanelDragState();
            layout.setup(true);
            window.show(focus);
            BBSSettings.editorLayoutSettings.setWindow(id, window.getPlacement());

            return window;
        }
        catch (RuntimeException failure)
        {
            LOGGER.error("Unable to detach BBS panel {}", id, failure);
            this.failed.add(id);

            try
            {
                if (session != null)
                {
                    this.sessions.remove(session);
                    session.attach();
                }
            }
            finally
            {
                if (window != null)
                {
                    window.destroy();
                }
            }

            UIOverlay.addOverlay(host.getDockContext(), new UIMessageOverlayPanel(UIKeys.WINDOWS_TITLE, UIKeys.WINDOWS_FAILED));

            return null;
        }
    }

    /** Puts back the panel of a film whose content goes away or moves elsewhere. */
    public void release(DockLayoutHost host, String id, boolean reopen)
    {
        for (DockDetachSession session : List.copyOf(this.sessions))
        {
            if (session.host == host && session.panelId.equals(id))
            {
                this.redock(session.window, reopen);
            }
        }
    }

    /** @param reopen whether the window comes back by itself the next time its panel is available */
    private void redock(DetachedWindow window, boolean reopen)
    {
        DockDetachSession session = this.sessions.stream().filter(item -> item.window == window).findFirst().orElse(null);

        if (session == null)
        {
            return;
        }

        this.sessions.remove(session);

        try
        {
            BBSSettings.editorLayoutSettings.setWindow(session.panelId, window.getPlacement().withOpen(reopen));

            try (Scope scope = this.scope(window, false))
            {
                window.releaseInput();

                if (window.getMenu().isPreview() && window.getMenu().getFilm().getController().isControlling())
                {
                    window.getMenu().getFilm().getController().toggleControl();
                }

                window.getMenu().context.runDeferred();
                window.getMenu().context.unfocus();
            }

            session.attach();
        }
        finally
        {
            window.destroy();
        }
    }

    public void closeAll()
    {
        for (DockDetachSession session : List.copyOf(this.sessions))
        {
            try
            {
                this.redock(session.window, !session.window.shouldClose());
            }
            catch (RuntimeException failure)
            {
                LOGGER.error("Unable to restore BBS panel {} during shutdown", session.panelId, failure);
            }
        }
    }

    public void tick()
    {
        for (DockDetachSession session : List.copyOf(this.sessions))
        {
            UIFilmPanel film = (UIFilmPanel) session.host;

            /* Hiding the interface (F1) keeps the windows; only an export needs the panels back */
            if (UIScreen.getCurrentMenu() != session.ownerMenu || film.recorder.isExporting()
                || !film.isVisible() || film.getData() == null || session.window.shouldClose())
            {
                this.redock(session.window, !session.window.shouldClose());

                continue;
            }

            try (Scope scope = this.scope(session.window, false))
            {
                session.window.getMenu().update();
            }
        }

        this.reopen();
    }

    /** Brings back, one per tick, the windows that were open when the editor was left. */
    private void reopen()
    {
        if (!(UIScreen.getCurrentMenu() instanceof UIDashboard dashboard) || !dashboard.main.isVisible()
            || !(dashboard.getPanels().panel instanceof UIFilmPanel film) || !film.isVisible() || film.getData() == null
            || film.recorder.isExporting() || BBSModClient.getVideoRecorder().isFinalizing())
        {
            return;
        }

        Set<String> docked = null;

        for (Map.Entry<String, DetachedWindowPlacement> entry : BBSSettings.editorLayoutSettings.getWindows().entrySet())
        {
            String id = entry.getKey();

            if (!entry.getValue().open() || this.failed.contains(id) || this.isDetached(film, id))
            {
                continue;
            }

            if (docked == null)
            {
                docked = DockStackCollector.panelIds(film.getLayoutRoot());
                docked.removeAll(film.getHiddenDockPanels());
            }

            if (docked.contains(id) && this.open(film.getDock(), id, false) != null)
            {
                return;
            }
        }
    }

    public void renderAll()
    {
        for (DockDetachSession session : List.copyOf(this.sessions))
        {
            DetachedWindow window = session.window;

            if (window.shouldClose())
            {
                this.redock(window, false);

                continue;
            }

            try
            {
                window.render();
            }
            catch (RuntimeException failure)
            {
                LOGGER.error("Detached BBS window failed; restoring panel {}", session.panelId, failure);
                this.failed.add(session.panelId);
                this.redock(window, true);
            }
        }
    }

    public long inputHandle()
    {
        if (this.active != null)
        {
            return this.active.getHandle();
        }

        for (DockDetachSession session : this.sessions)
        {
            if (session.window.isFocused())
            {
                return session.window.getHandle();
            }
        }

        return 0L;
    }

    public UIContext contextFor(UIElement element)
    {
        DetachedWindow window = this.active;
        boolean scoped = window != null;

        if (window == null)
        {
            for (DockDetachSession session : this.sessions)
            {
                if (session.window.getMenu().isPreview() && session.window.isFocused())
                {
                    window = session.window;

                    break;
                }
            }
        }

        if (window == null || window.getMenu() == null)
        {
            return null;
        }

        UIFilmPanel film = window.getMenu().getFilm();

        for (UIElement current = element; current != null; current = current.getParent())
        {
            if (current == film.getController() || (current == film && (scoped || element == film)))
            {
                return window.getMenu().context;
            }
        }

        return null;
    }

    public Scope scope(DetachedWindow window, boolean rendering)
    {
        return new Scope(window, rendering);
    }

    public final class Scope implements AutoCloseable
    {
        private final DetachedWindow previous = DetachedWindowManager.this.active;
        private final boolean previousRendering = DetachedWindowManager.this.rendering;

        private Scope(DetachedWindow window, boolean rendering)
        {
            DetachedWindowManager.this.active = window;
            DetachedWindowManager.this.rendering = rendering;
        }

        @Override
        public void close()
        {
            DetachedWindowManager.this.active = this.previous;
            DetachedWindowManager.this.rendering = this.previousRendering;
        }
    }

    public boolean dispatchNativeEvent(long handle, Object event)
    {
        for (DockDetachSession session : this.sessions)
        {
            if (session.window.getHandle() == handle)
            {
                session.window.getSurface().dispatch(event);

                return true;
            }
        }

        return false;
    }
}
