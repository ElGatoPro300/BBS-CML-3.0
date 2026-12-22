package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.clips.misc.VideoClip;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.ui.dock.DockStackCollector;
import mchorse.bbs_mod.ui.dock.UIFloatingDockWindow;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.utils.clips.Clip;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Reconciles film reference clips before rendering; all tree changes occur outside child traversal. */
final class FilmVideoWindows
{
    static final String PREFIX = "videoReference.";
    private final UIFilmPanel film;
    private final Map<String, FilmVideoReferenceView> views = new LinkedHashMap<>();
    private final Map<String, UIFloatingDockWindow> windows = new LinkedHashMap<>();
    private final UIElement layer;
    private Film currentFilm;

    FilmVideoWindows(UIFilmPanel film)
    {
        this.film = film;
        this.layer = new UIElement()
        {
            @Override
            protected IUIElement childrenMouseClicked(UIContext context)
            {
                IUIElement hit = super.childrenMouseClicked(context);
                if (hit != null)
                {
                    for (int i = this.getChildren().size() - 1; i >= 0; i--)
                    {
                        IUIElement child = this.getChildren().get(i);
                        if (child instanceof UIElement window && window.area.isInside(context))
                        {
                            context.defer(() ->
                            {
                                if (window.getParent() == this)
                                {
                                    window.removeFromParent();
                                    this.add(window);
                                }
                            });
                            break;
                        }
                    }
                }
                return hit;
            }
        };
    }

    IKey label(String id)
    {
        FilmVideoReferenceView view = this.views.get(id);
        return view == null ? null : view.title();
    }

    boolean contains(String id)
    {
        return this.views.containsKey(id);
    }

    void detach(String id)
    {
        FilmVideoReferenceView view = this.views.get(id);
        if (view != null)
        {
            BaseValue.edit(view.clip.referenceDocked, value -> value.set(false));
        }
    }

    void hide(String id)
    {
        FilmVideoReferenceView view = this.views.get(id);
        if (view != null)
        {
            BaseValue.edit(view.clip.referenceHidden, value -> value.set(true));
        }
    }

    void releasePlayers()
    {
        for (FilmVideoReferenceView view : this.views.values())
        {
            view.release();
        }
    }

    /** Once a frame, with the interface shown or hidden. */
    void sync(UIContext context)
    {
        Film data = this.film.getData();
        boolean changed = false;
        if (data != this.currentFilm)
        {
            for (String id : new ArrayList<>(this.views.keySet()))
            {
                this.remove(id);
            }
            for (String id : DockStackCollector.panelIds(this.film.getLayoutRoot()))
            {
                if (id.startsWith(PREFIX))
                {
                    this.film.setLayoutRoot(EditorLayoutNode.copyWithRemovedPanel(this.film.getLayoutRoot(), id));
                    changed = true;
                }
            }
            this.currentFilm = data;
            changed = true;
        }

        Set<String> wanted = new HashSet<>();
        if (data != null)
        {
            int index = 0;
            for (Clip clip : data.camera.get())
            {
                String id = PREFIX + index++;
                if (clip instanceof VideoClip video && video.global.get() && video.enabled.get() && !video.referenceHidden.get())
                {
                    wanted.add(id);
                    FilmVideoReferenceView existing = this.views.get(id);
                    if (existing != null && existing.clip != video)
                    {
                        this.remove(id);
                    }
                    if (!this.views.containsKey(id))
                    {
                        this.create(id, video);
                        changed = true;
                    }
                    changed |= this.place(id);
                }
            }
        }
        for (String id : new ArrayList<>(this.views.keySet()))
        {
            if (!wanted.contains(id))
            {
                this.remove(id);
                changed = true;
            }
        }
        if (changed)
        {
            this.film.dock.setup(false);
            this.film.requestDockResize();
        }
        boolean visible = data != null && !this.film.recorder.isRecording() && !this.film.recorder.isPreparing();
        if (!visible && this.layer.isVisible())
        {
            this.releasePlayers();
        }
        this.layer.setVisible(visible);

        for (FilmVideoReferenceView view : this.views.values())
        {
            view.syncAudio(context);
        }
    }

    private void create(String id, VideoClip clip)
    {
        Set<String> hidden = new HashSet<>(this.film.getHiddenDockPanels());
        if (hidden.remove(id))
        {
            this.film.setHiddenDockPanels(hidden);
        }
        FilmVideoReferenceView view = new FilmVideoReferenceView(this.film, clip);
        this.views.put(id, view);
        UIFloatingDockWindow window = new UIFloatingDockWindow(view.title(), view, clip.referenceBounds::get,
            bounds -> BaseValue.edit(clip.referenceBounds, value -> value.set(bounds)), clip.referenceCollapsed::get,
            () -> BaseValue.edit(clip.referenceCollapsed, value -> value.set(!value.get())),
            () -> BaseValue.edit(clip.referenceDocked, value -> value.set(true)),
            () -> BaseValue.edit(clip.referenceHidden, value -> value.set(true)));
        this.windows.put(id, window);
        if (!this.layer.hasParent())
        {
            UIElement parent = this.film.getDockParent().getParent();
            this.layer.full(parent);
            parent.add(this.layer);
            this.layer.resize();
        }
        this.layer.add(window);
    }

    private boolean place(String id)
    {
        FilmVideoReferenceView view = this.views.get(id);
        UIFloatingDockWindow window = this.windows.get(id);
        boolean docked = this.film.panelById.containsKey(id);
        if (view.clip.referenceDocked.get() == docked)
        {
            if (docked && !DockStackCollector.panelIds(this.film.getLayoutRoot()).contains(id))
            {
                this.film.setLayoutRoot(EditorLayoutNode.copyWithInsertStackAt(this.film.getLayoutRoot(), "preview", id));
                return true;
            }
            return false;
        }

        BBSModClient.getWindows().release(this.film, id, false);
        view.removeFromParent();
        if (view.clip.referenceDocked.get())
        {
            window.removeFromParent();
            this.film.panelById.put(id, view);
            this.film.getDockParent().add(view);
            this.film.dock.getDragController().registerPanel(id);
            this.film.setLayoutRoot(EditorLayoutNode.copyWithInsertStackAt(this.film.getLayoutRoot(), "preview", id));
        }
        else
        {
            this.film.panelById.remove(id);
            this.film.dock.getDragController().unregisterPanel(id);
            this.film.setLayoutRoot(EditorLayoutNode.copyWithRemovedPanel(this.film.getLayoutRoot(), id));
            view.resetFlex().relative(window).xy(1, UIFloatingDockWindow.HEADER).w(1F, -2).h(1F, -UIFloatingDockWindow.HEADER - 1);
            window.add(view);
            this.layer.add(window);
        }
        return true;
    }

    private void remove(String id)
    {
        BBSModClient.getWindows().release(this.film, id, true);

        FilmVideoReferenceView view = this.views.remove(id);
        view.release();
        view.removeFromParent();
        this.windows.remove(id).removeFromParent();
        this.film.panelById.remove(id);
        this.film.dock.getDragController().unregisterPanel(id);
        this.film.setLayoutRoot(EditorLayoutNode.copyWithRemovedPanel(this.film.getLayoutRoot(), id));
    }
}
