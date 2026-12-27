package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.controller.FilmCameraRig;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Timer;
import mchorse.bbs_mod.utils.clips.Clip;

/**
 * Ties a view of the scene to the camera of the film: the view goes where the camera goes, and moving the
 * view moves the camera.
 */
final class ViewCameraLock
{
    private final UIFilmPanel film;
    private final Position last = new Position();
    private final Timer timer = new Timer(50);
    private boolean enabled;
    private boolean moving;
    /** Whether the view moved since the camera was last written. */
    private boolean pending;
    private Clip clip;

    ViewCameraLock(UIFilmPanel film)
    {
        this.film = film;
    }

    UIIcon createButton()
    {
        UIIcon button = new UIIcon(() -> this.enabled ? Icons.LOCKED : Icons.UNLOCKED, (b) -> this.enabled = !this.enabled)
        {
            @Override
            public void render(UIContext context)
            {
                this.active(ViewCameraLock.this.enabled);
                super.render(context);
            }
        };

        button.tooltip(UIKeys.FILM_CAMERA_LOCK);

        return button;
    }

    boolean isEnabled()
    {
        return this.enabled;
    }

    void unlock()
    {
        this.enabled = false;
    }

    /**
     * Called every frame before the view moves.
     *
     * @return where the view has to be, or null when it keeps its own place
     */
    Position follow(boolean moving)
    {
        boolean moves = this.enabled && moving && !this.film.isRunning();

        if (moves != this.moving)
        {
            this.moving = moves;

            if (moves)
            {
                this.begin();
            }
            else
            {
                this.end();

                /* The camera takes the last move in the next frame, until then the view waits where it is */
                return null;
            }
        }

        return this.enabled && !moves ? this.film.getCameraRig().getPose() : null;
    }

    private void begin()
    {
        FilmCameraRig rig = this.film.getCameraRig();

        if (this.film.isFlying())
        {
            this.film.setFlight(false);
        }

        rig.separateUndo();
        this.clip = rig.findClip();
        this.pending = false;
        this.last.copy(rig.getPose());

        if (this.clip == null)
        {
            this.film.getContext().notifyError(UIKeys.FILM_CAMERA_NO_CLIP);
        }
    }

    /** Called after the view moved. */
    void move(Position place)
    {
        if (!this.moving || this.clip == null || place.equals(this.last))
        {
            return;
        }

        this.last.copy(place);
        this.pending = true;

        if (this.timer.isTime())
        {
            this.write();
        }
    }

    private void write()
    {
        this.pending = false;
        this.timer.mark();
        this.film.getCameraRig().write(this.clip, this.last);
    }

    /** Forgets a move that was going on, for when the view closes. */
    void release()
    {
        this.moving = false;
        this.pending = false;
        this.clip = null;
    }

    private void end()
    {
        if (this.pending && this.clip != null)
        {
            this.write();
        }

        this.clip = null;
        this.film.getCameraRig().separateUndo();
    }
}
