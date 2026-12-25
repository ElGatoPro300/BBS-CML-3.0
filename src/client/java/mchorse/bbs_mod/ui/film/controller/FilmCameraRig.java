package mchorse.bbs_mod.ui.film.controller;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.CameraOrientation;
import mchorse.bbs_mod.camera.clips.modifiers.TrackerClip;
import mchorse.bbs_mod.camera.clips.overwrite.IdleClip;
import mchorse.bbs_mod.camera.clips.overwrite.KeyframeClip;
import mchorse.bbs_mod.camera.clips.overwrite.PathClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.graphics.window.SceneContext;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.ClipTimelineActions;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.views.FreeCameraMarker;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.utils.clips.Clip;

import org.joml.Vector3i;

import java.util.List;

/**
 * The camera of the film as an object of its scene: where it is, and how a new place for it ends up in the
 * camera clips. The clips stay the only owners of the camera, this never stores a position of its own.
 */
public final class FilmCameraRig
{
    private static final int COLOR = 0xffffcc66;

    private final UIFilmPanel panel;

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
            this.panel.cameraEditor.pickClip(clip);
        }

        this.panel.cameraEditor.editClip(pose);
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

        if (this.panel.getFreeCamera().isActive() && (!outside || this.panel.getFreeCamera().isHovered()))
        {
            this.alignTo(this.panel.getFreeCamera().getPosition().copy());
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
        this.panel.getRunner().evaluate();

        Position pose = this.getPose();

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

    /* Marker */

    /** Draws the camera in a view of the scene. */
    public void renderMarker(SceneContext context)
    {
        FreeCameraMarker.render(context, this.getPose(), (float) BBSRendering.getVideoWidth() / BBSRendering.getVideoHeight(), COLOR);
    }
}
