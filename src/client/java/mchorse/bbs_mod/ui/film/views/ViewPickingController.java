package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.controller.FilmPickingController;
import mchorse.bbs_mod.ui.film.pov.PovHandEditScene;
import mchorse.bbs_mod.ui.utils.Area;

import org.joml.Matrix4f;

import java.util.UUID;

/**
 * Owns picking pixels while reusing the core's actor, limb and transform editing.
 */
public final class ViewPickingController extends FilmPickingController implements AutoCloseable
{
    private final Link target = Link.bbs("free_view/stencil/" + UUID.randomUUID());
    private final Area area;
    private final Matrix4f projection;
    private int width;
    private int height;
    private PovHandEditScene handScene;

    ViewPickingController(UIFilmPanel film, Area area, Matrix4f projection)
    {
        super(film.getController().picking.getHost());

        this.area = area;
        this.projection = projection;
    }

    @Override
    public Area getGizmoArea()
    {
        return this.area;
    }

    @Override
    public Matrix4f getGizmoProjection()
    {
        return this.projection;
    }

    void setSize(int width, int height)
    {
        this.width = width;
        this.height = height;
    }

    void captureHands(PovHandEditScene scene)
    {
        this.handScene = scene;
    }

    @Override
    protected PovHandEditScene handScene()
    {
        return this.handScene;
    }

    @Override
    protected void ensureStencilFramebuffer()
    {
        this.prepareStencil();
    }

    public void prepareStencil()
    {
        this.getStencil().setup(this.target);

        if (this.getStencil().getFramebuffer().getMainTexture().width != this.width
            || this.getStencil().getFramebuffer().getMainTexture().height != this.height)
        {
            this.getStencil().resize(this.width, this.height);
        }
    }

    @Override
    public void close()
    {
        Framebuffer framebuffer = BBSModClient.getFramebuffers().framebuffers.remove(this.target);

        if (framebuffer != null)
        {
            framebuffer.delete();
        }
    }
}
