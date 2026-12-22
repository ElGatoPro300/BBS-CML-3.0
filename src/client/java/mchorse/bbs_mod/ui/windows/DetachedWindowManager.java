package mchorse.bbs_mod.ui.windows;

import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.utils.UIOrbitCamera;
import mchorse.bbs_mod.ui.dock.DockLayoutHost;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Native windows and scoped input/render context. All operations run on the client thread.
 */
public final class DetachedWindowManager
{
    private static final Logger LOGGER = LoggerFactory.getLogger("BBS windows");

    private final List<DockDetachSession> sessions = new ArrayList<>();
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
        DockLayoutHost host = layout.getHost();
        UIElement panel = host.getDockPanels().get(id);

        if (host.isLayoutLocked() || !host.isDockLayoutInteractionEnabled() || !(host instanceof UIFilmPanel film)
            || this.isDetached(host, id) || panel == null || panel.getParent() == null || panel.getContext() == null)
        {
            return null;
        }

        DetachedWindow window = null;
        DockDetachSession session = null;

        try
        {
            String label = host.getDockPanelLabel(id) == null ? id : host.getDockPanelLabel(id).get();

            window = new DetachedWindow(this, UIKeys.WINDOWS_TITLE.get() + " - " + label);
            session = new DockDetachSession(layout, id, panel, window);
            session.ownerMenu.context.unfocus();
            window.installPanel(panel, film, id);
            session.mountContent();
            window.getMenu().resize(window.getViewport().width(), window.getViewport().height());
            this.sessions.add(session);
            layout.clearPanelDragState();
            layout.setup(true);
            window.show();

            return window;
        }
        catch (RuntimeException failure)
        {
            LOGGER.error("Unable to detach BBS panel {}", id, failure);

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

    public void redock(DetachedWindow window)
    {
        DockDetachSession session = this.sessions.stream().filter(item -> item.window == window).findFirst().orElse(null);

        if (session == null)
        {
            return;
        }

        this.sessions.remove(session);

        try
        {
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
                this.redock(session.window);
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
                this.redock(session.window);

                continue;
            }

            try (Scope scope = this.scope(session.window, false))
            {
                session.window.getMenu().update();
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
                this.redock(window);

                continue;
            }

            try
            {
                window.render();
            }
            catch (RuntimeException failure)
            {
                LOGGER.error("Detached BBS window failed; restoring panel {}", session.panelId, failure);
                this.redock(window);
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
