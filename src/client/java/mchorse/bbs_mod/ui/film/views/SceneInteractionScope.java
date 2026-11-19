package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Gizmo;

import org.joml.Matrix4f;

/**
 * Supplies the core editing routines with one viewport and restores the primary state.
 */
public final class SceneInteractionScope implements AutoCloseable
{
    public final UIFilmPanel film;
    public final Area area;
    public final Camera camera;
    public final UIContext context;
    private final Matrix4f view;
    private final Matrix4f projection;
    private final SceneViewState graphics = new SceneViewState();
    private final SceneInteractionScope previous;
    private final FreeViewInteraction owner;
    private final GizmoViewState gizmo;

    SceneInteractionScope(FreeViewInteraction owner, UIFilmPanel film, Area area, Camera camera, UIContext context)
    {
        this.owner = owner;
        this.gizmo = Gizmo.INSTANCE.captureView();

        if (owner.gizmoState != null)
        {
            Gizmo.INSTANCE.restoreView(owner.gizmoState);
        }

        this.film = film;
        this.area = area;
        this.camera = camera;
        this.context = context;
        this.view = new Matrix4f(film.lastView);
        this.projection = new Matrix4f(film.lastProjection);
        film.lastView.set(camera.view);
        film.lastProjection.set(camera.projection);
        this.previous = SecondarySceneRenderer.get().getInteraction();
        SecondarySceneRenderer.get().setInteraction(this);
    }

    @Override
    public void close()
    {
        this.owner.gizmoState = Gizmo.INSTANCE.captureView();
        Gizmo.INSTANCE.restoreView(this.gizmo);
        this.film.lastView.set(this.view);
        this.film.lastProjection.set(this.projection);
        SecondarySceneRenderer.get().setInteraction(this.previous);
        this.graphics.close();
    }
}
