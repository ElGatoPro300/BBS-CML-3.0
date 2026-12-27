package mchorse.bbs_mod.ui.film.controller;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.CameraOrientation;
import mchorse.bbs_mod.camera.CameraUtils;
import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.camera.clips.modifiers.TrackerClip;
import mchorse.bbs_mod.camera.clips.overwrite.IdleClip;
import mchorse.bbs_mod.camera.clips.overwrite.KeyframeClip;
import mchorse.bbs_mod.camera.clips.overwrite.PathClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.render.LevelRenderContexts;
import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.graphics.window.SceneContext;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.ClipTimelineActions;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.effects.CameraFocus;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.film.views.FreeCameraMarker;
import mchorse.bbs_mod.ui.film.views.UIFreeCameraPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.joml.Matrices;

import net.fabricmc.fabric.api.client.rendering.v1.level.AbstractLevelRenderContext;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix3f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector3i;
import org.joml.Vector4f;

import com.mojang.blaze3d.vertex.PoseStack;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;

/**
 * The camera of the film as an object of its scene: where it is, and how a new place for it ends up in the
 * camera clips. The clips stay the only owners of the camera, this never stores a position of its own.
 */
public final class FilmCameraRig
{
    private static final int COLOR = 0xffffcc66;
    private static final int SELECTED_COLOR = 0xffff8833;
    private static final int FOCUS_COLOR = 0xff7ab8f5;

    /** Closer than this, in blocks, the view is at the camera, so there is nothing to click or drag. */
    private static final float NEAREST = 0.5F;
    /** Half of the size of the camera, in blocks, and the least of it on the screen, in pixels. */
    private static final float BODY = 0.25F;
    private static final float MIN_RADIUS = 8F;

    private static final Gizmo.HandleMask MASK = Gizmo.HandleMask.of(
        EnumSet.of(Gizmo.Op.MOVE, Gizmo.Op.SCREEN, Gizmo.Op.ROTATE, Gizmo.Op.VIEW, Gizmo.Op.TRACKBALL), EnumSet.allOf(Axis.class));

    private final UIFilmPanel panel;

    /** What was edited when the camera was selected, or null: picking anything else deselects the camera. */
    private Selection selection;

    public FilmCameraRig(UIFilmPanel panel)
    {
        this.panel = panel;
    }

    /** Where the camera of the film is, whichever view is on the screen. */
    public Position getPose()
    {
        Position pose = new Position();

        if (this.getMode() == UIFilmController.CAMERA_MODE_CAMERA)
        {
            pose.set(this.panel.getWorldCamera());
        }
        else
        {
            pose.copy(this.panel.getRunner().getPosition());
        }

        return pose;
    }

    /** Where the camera clips put the camera right at the cursor. */
    Position evaluatePose()
    {
        this.panel.getRunner().evaluate();

        return this.panel.getRunner().getPosition().copy();
    }

    private int getMode()
    {
        return this.panel.getController().getPovMode();
    }

    /* Clips */

    /** The clip a new place of the camera goes to: the selected one, or else the top one at the cursor. */
    public Clip findClip()
    {
        if (this.panel.getData() == null || !BbsOpClientState.canEditPanel(this.panel))
        {
            return null;
        }

        Clip selected = this.panel.cameraEditor.getClip();

        if (this.takesPlace(selected))
        {
            return selected;
        }

        List<Clip> clips = this.panel.getData().camera.getClips(this.panel.getCursor());

        for (int i = clips.size() - 1; i >= 0; i--)
        {
            if (this.takesPlace(clips.get(i)))
            {
                return clips.get(i);
            }
        }

        return null;
    }

    private boolean takesPlace(Clip clip)
    {
        return (clip instanceof IdleClip || clip instanceof PathClip || clip instanceof KeyframeClip || clip instanceof TrackerClip)
            && clip.enabled.get() && !clip.locked.get()
            && (clip.isInside(this.panel.getCursor()) || clip.isGlobal());
    }

    /** Adds a keyframe clip at the cursor, over the clips that already place the camera there. */
    private Clip createClip()
    {
        ClipTimelineActions actions = this.panel.cameraEditor.clips.getActions();
        int cursor = this.panel.getCursor();
        int layer = 0;

        for (Clip clip : this.panel.getData().camera.getClips(cursor))
        {
            if (clip instanceof IdleClip || clip instanceof PathClip || clip instanceof KeyframeClip)
            {
                layer = Math.max(layer, clip.layer.get() + 1);
            }
        }

        Vector3i place = actions.fit(cursor, layer, BBSSettings.getDefaultDuration());

        while (place == null || place.x != cursor)
        {
            layer += 1;
            place = actions.fit(cursor, layer, BBSSettings.getDefaultDuration());
        }

        actions.add(Link.bbs("keyframe"), place);

        return this.panel.cameraEditor.getClip();
    }

    /** Puts the camera in the given place through the clip, which becomes the selected one. */
    public void write(Clip clip, Position pose)
    {
        if (this.panel.cameraEditor.getClip() != clip)
        {
            this.select(clip);
        }

        this.panel.cameraEditor.editClip(pose);
    }

    /** Selects the clip, or refreshes its fields when it already is. */
    void select(Clip clip)
    {
        this.panel.cameraEditor.pickClip(clip);
    }

    /** Separates the edits before this from the ones after it, so each one is undone on its own. */
    public void separateUndo()
    {
        if (this.panel.getUndoHandler() != null)
        {
            this.panel.getUndoHandler().submitUndo();
            this.panel.getUndoHandler().getUndoManager().markLastUndoNoMerging();
        }
    }

    /* Align to view */

    /** Moves the camera to the view under the mouse, or to the one that doesn't look through the camera. */
    public void alignToView()
    {
        if (this.panel.getData() == null || this.panel.isRunning())
        {
            return;
        }

        boolean outside = this.getMode() != UIFilmController.CAMERA_MODE_CAMERA;

        UIFreeCameraPanel view = this.panel.getFreeViews().getHovered();

        if (view == null && !outside)
        {
            view = this.panel.getFreeViews().getActive();
        }

        if (view != null)
        {
            this.alignTo(view.getPosition().copy());
        }
        else if (outside)
        {
            this.alignTo(new Position(this.panel.getWorldCamera()));
        }
        else
        {
            this.panel.getContext().notifyError(UIKeys.FILM_CAMERA_ALIGN_ERROR);
        }
    }

    /** Moves the camera to the view, keeping its lens. */
    public void alignTo(Position view)
    {
        if (!BbsOpClientState.canEditPanel(this.panel))
        {
            return;
        }

        boolean flying = this.panel.isFlying();

        if (flying)
        {
            this.panel.setFlight(false);
        }

        /* The clips over the edited one are compensated by what they did at the last evaluation */
        Position pose = this.evaluatePose();

        pose.point.set(view.point);
        CameraOrientation.follow(pose.angle, view.angle.yaw, view.angle.pitch, view.angle.roll);

        this.separateUndo();

        Clip clip = this.findClip();

        this.write(clip == null ? this.createClip() : clip, pose);
        this.separateUndo();
        UIUtils.playClick();

        if (flying && this.getMode() == UIFilmController.CAMERA_MODE_FREE)
        {
            this.panel.setFlight(true);
        }
    }

    /* Selection */

    private Selection getEdited()
    {
        Pair<String, TransformSpace> bone = this.panel.getController().findBone();

        return new Selection(this.panel.replayEditor.getReplay(), this.panel.replayEditor.getCategory(), bone == null ? null : bone.a);
    }

    /** Whether the gizmo is on the camera instead of on what the replay editor has selected. */
    public boolean isSelected()
    {
        if (this.selection == null)
        {
            return false;
        }

        if (!this.selection.equals(this.getEdited()))
        {
            this.selection = null;
        }

        return this.selection != null && (this.isShown(true) || this.panel.getFreeViews().getActive() != null);
    }

    /** Whether the camera is drawn in the main view, or in the secondary one. */
    private boolean isShown(boolean main)
    {
        int mode = this.getMode();

        if (this.panel.getData() == null || this.panel.recorder.isRecording())
        {
            return false;
        }

        return !main || BBSSettings.recordingCameraPreview.get() && !this.panel.isFlying()
            && (mode == UIFilmController.CAMERA_MODE_FREE || mode == UIFilmController.CAMERA_MODE_ORBIT);
    }

    public boolean hasGizmo(boolean main)
    {
        return this.isSelected() && this.isShown(main) && this.getDepth(new Vector4f()) > NEAREST && this.findClip() != null;
    }

    /** Selects the camera when the click is on it, and deselects it otherwise. */
    boolean click(UIContext context, Area area, boolean main)
    {
        if (context.mouseButton != 0 || Window.isAltPressed())
        {
            return false;
        }

        if (!this.isShown(main) || !this.isUnder(context, area))
        {
            this.selection = null;

            return false;
        }

        if (this.findClip() == null)
        {
            context.notifyError(UIKeys.FILM_CAMERA_NO_CLIP);
        }
        else
        {
            this.selection = this.getEdited();
        }

        return true;
    }

    private boolean isUnder(UIContext context, Area area)
    {
        Vector4f point = new Vector4f();
        float depth = this.getDepth(point);

        if (depth <= NEAREST && !CameraUtils.isParallel(this.panel.lastProjection))
        {
            return false;
        }

        float x = area.x + (point.x / point.w + 1F) * 0.5F * area.w;
        float y = area.y + (1F - point.y / point.w) * 0.5F * area.h;
        float radius = Math.max(MIN_RADIUS, BODY * this.panel.lastProjection.m11() / point.w * 0.5F * area.h);

        return Math.hypot(context.mouseX - x, context.mouseY - y) <= radius;
    }

    /** Projects the camera to the view that is being drawn or clicked, and returns how far in front of it it is. */
    private float getDepth(Vector4f point)
    {
        Vector3d eye = this.panel.getCamera().position;
        Position pose = this.getPose();

        point.set((float) (pose.point.x - eye.x), (float) (pose.point.y - eye.y), (float) (pose.point.z - eye.z), 1F);
        this.panel.lastView.transform(point);

        float depth = -point.z;

        this.panel.lastProjection.transform(point);

        return depth;
    }

    /* Gizmo */

    /** Draws the handles for picking, which also places the visible ones. */
    void renderGizmo(AbstractLevelRenderContext context, StencilMap stencil)
    {
        PoseStack stack = LevelRenderContexts.poseStack(context);
        Vec3 eye = Minecraft.getInstance().gameRenderer.mainCamera().position();
        Position pose = this.getPose();

        stack.pushPose();
        stack.translate(pose.point.x - eye.x, pose.point.y - eye.y, pose.point.z - eye.z);
        stack.rotate(CameraOrientation.rotation(pose.angle));
        Gizmo.INSTANCE.reorientForSpace(stack, TransformSpace.LOCAL, this.panel.lastView, new Matrix3f());
        Gizmo.INSTANCE.renderStencil(stack, stencil, MASK);
        stack.popPose();
    }

    /* Marker */

    /** Draws the camera in a view of the scene. */
    public void renderMarker(SceneContext context)
    {
        Position pose = this.getPose();
        float aspect = (float) BBSRendering.getVideoWidth() / BBSRendering.getVideoHeight();
        Map<String, Double> values = EffectsClip.getValues(this.panel.getRunner().getContext());

        FreeCameraMarker.render(context, pose, aspect, this.isSelected() ? SELECTED_COLOR : COLOR);

        /* With the autofocus the distance is only known once the picture of the camera is drawn */
        if (CameraFocus.isActive(values) && CameraFocus.getAutofocus(values) < 0.5D)
        {
            Vector3f look = Matrices.rotation(MathUtils.toRad(pose.angle.pitch), MathUtils.toRad(-pose.angle.yaw - 180));

            FreeCameraMarker.renderFocus(context, pose, aspect, (float) CameraFocus.getDistance(values, pose.point.x, pose.point.y, pose.point.z, look), FOCUS_COLOR);
        }
    }

    private record Selection(Replay replay, UIReplaysEditor.ReplayCategory category, String bone)
    {}
}
