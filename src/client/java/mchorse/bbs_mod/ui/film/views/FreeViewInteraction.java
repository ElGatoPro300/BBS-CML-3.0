package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.graphics.RenderBackend;
import mchorse.bbs_mod.graphics.window.SceneContext;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.pov.PovHandEditScene;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.Pair;

/**
 * A viewport adapter over the existing film editor; it never advances the film.
 */
public final class FreeViewInteraction implements AutoCloseable
{
    private final UIFilmPanel film;
    private final Area area;
    private final Camera camera = new Camera();
    private ViewPickingController picker;
    private SceneViewContext frame;
    private UIContext lastUi;
    private PovHandEditScene handScene;
    GizmoViewState gizmoState;

    FreeViewInteraction(UIFilmPanel film, Area area)
    {
        this.film = film;
        this.area = area;
    }

    void capture(SceneContext context, Position pose, int width, int height)
    {
        this.frame = SceneViewContext.capture(context, pose);
        this.camera.position.set(pose.point.x, pose.point.y, pose.point.z);
        this.camera.rotation.set((float) Math.toRadians(pose.angle.pitch), (float) Math.toRadians(pose.angle.yaw),
            (float) Math.toRadians(pose.angle.roll));
        this.camera.fov = (float) Math.toRadians(pose.angle.fov);
        this.camera.view.set(this.frame.positionMatrix());
        this.camera.projection.set(this.frame.projectionMatrix());

        if (this.picker == null)
        {
            this.picker = new ViewPickingController(this.film, this.area, this.camera.projection);
        }

        this.picker.setSize(width, height);
        this.handScene = this.film.getController().handEditor.secondaryScene();
        this.picker.captureHands(this.handScene);
        FilmSceneAdapter.pickingContext(this.picker, this.frame);
    }

    void drawHands()
    {
        this.film.getController().handEditor.drawSecondary(this.handScene, this.camera);
    }

    void render(UIContext context)
    {
        if (this.frame == null || this.picker == null
            || (Gizmo.INSTANCE.getTrackedGesture() != null && !SecondarySceneRenderer.get().ownsEditing(this)))
        {
            return;
        }

        this.lastUi = context;

        try (SceneInteractionScope scope = new SceneInteractionScope(this, this.film, this.area, this.camera, context))
        {
            if (SecondarySceneRenderer.get().ownsEditing(this) && Gizmo.INSTANCE.getTrackedGesture() != null)
            {
                Gizmo.INSTANCE.getTrackedGesture().pump(context);
            }

            this.picker.renderChromeHud(context, this.area);
            this.picker.renderPickingPreview(context, this.area);
        }
    }

    boolean mouseClicked(UIContext context)
    {
        if (this.frame == null || context.mouseButton != 0 || !this.area.isInside(context))
        {
            return false;
        }

        this.lastUi = context;
        context.batcher.flush();

        try (SceneInteractionScope scope = new SceneInteractionScope(this, this.film, this.area, this.camera, context))
        {
            this.undoBoundary();
            this.picker.updatePicking(context, this.area);

            if (this.picker.mouseClicked(context))
            {
                SecondarySceneRenderer.get().setEditing(this);

                return true;
            }

            Pair<Form, String> picked = this.picker.getStencil().getPicked();

            if (!this.film.getController().isReplayGizmoActive() && this.picker.getStencil().hasPicked()
                && picked != null && picked.a != null)
            {
                this.picker.pickGizmoForm(context, picked.a, picked.b);
                this.picker.grab(context, picked);
                SecondarySceneRenderer.get().setEditing(this);

                return true;
            }

            this.frame.matrixStack().pushPose();

            try
            {
                this.frame.matrixStack().setIdentity();
                MatrixStackUtils.multiply(this.frame.matrixStack(), this.camera.view);
                RenderBackend.projection(this.camera.projection, true);
                FilmSceneAdapter.renderPicking(this.picker, this.frame, context, true);
            }
            finally
            {
                this.frame.matrixStack().popPose();
            }

            int index = this.picker.getStencil().getIndex() - StencilMap.OBJECT_OFFSET;
            IEntity entity = this.film.getController().getEntities().get(index);

            if (entity != null && this.picker.getStencil().hasPicked())
            {
                this.picker.pickEntity(entity);
            }

            return true;
        }
    }

    void mouseReleased(UIContext context)
    {
        if (this.picker != null && context.mouseButton == 0)
        {
            try (SceneInteractionScope scope = new SceneInteractionScope(this, this.film, this.area, this.camera, context))
            {
                this.picker.mouseReleased(context);
            }

            if (SecondarySceneRenderer.get().ownsEditing(this))
            {
                this.undoBoundary();
                SecondarySceneRenderer.get().setEditing(null);
            }
        }
    }

    private void undoBoundary()
    {
        if (this.film.getUndoHandler() != null)
        {
            /* A gesture must not merge with earlier inspector edits or the next view's edit. */
            this.film.getUndoHandler().submitUndo();
            this.film.getUndoHandler().getUndoManager().markLastUndoNoMerging();
        }
    }

    boolean keyPressed(UIContext context)
    {
        if (SecondarySceneRenderer.get().ownsEditing(this) && Gizmo.INSTANCE.getTrackedGesture() != null)
        {
            try (SceneInteractionScope scope = new SceneInteractionScope(this, this.film, this.area, this.camera, context))
            {
                boolean handled = Gizmo.INSTANCE.getTrackedGesture().keyPressed(context);

                if (Gizmo.INSTANCE.getTrackedGesture() == null)
                {
                    int button = context.mouseButton;

                    context.mouseButton = 0;
                    this.mouseReleased(context);
                    context.mouseButton = button;
                }

                return handled;
            }
        }

        return false;
    }

    boolean mouseScrolled(UIContext context)
    {
        if (SecondarySceneRenderer.get().ownsEditing(this) && Gizmo.INSTANCE.getTrackedGesture() != null)
        {
            try (SceneInteractionScope scope = new SceneInteractionScope(this, this.film, this.area, this.camera, context))
            {
                return Gizmo.INSTANCE.getTrackedGesture().scroll(context);
            }
        }

        return false;
    }

    @Override
    public void close()
    {
        if (SecondarySceneRenderer.get().ownsEditing(this))
        {
            if (Gizmo.INSTANCE.getTrackedGesture() != null)
            {
                Gizmo.INSTANCE.getTrackedGesture().reject();
            }

            if (this.lastUi != null)
            {
                int button = this.lastUi.mouseButton;

                this.lastUi.mouseButton = 0;
                this.mouseReleased(this.lastUi);
                this.lastUi.mouseButton = button;
            }

            SecondarySceneRenderer.get().setEditing(null);
        }

        if (this.picker != null)
        {
            this.picker.close();
            this.picker = null;
        }

        this.frame = null;
        this.handScene = null;
        this.gizmoState = null;
    }
}
