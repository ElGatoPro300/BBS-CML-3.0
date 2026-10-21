package mchorse.bbs_mod.ui.dashboard.textures;

import mchorse.bbs_mod.textures.PixelRegion;
import mchorse.bbs_mod.textures.TextureHistory;
import mchorse.bbs_mod.textures.TextureProject;
import mchorse.bbs_mod.utils.resources.Pixels;

/** Client ownership boundary for one document and its render resources. */
public final class TextureEditSession
{
    public final TextureProject project;
    public final TextureHistory history;
    public final TextureCanvasSurface surface = new TextureCanvasSurface();
    public PixelRegion selection;
    public int frame;
    public boolean playing;

    public TextureEditSession(TextureProject project)
    {
        this.project = project;
        this.history = new TextureHistory(project);
        this.invalidate();
    }

    public Pixels pixels()
    {
        this.surface.update(this.project);
        return this.surface.pixels();
    }

    public void edit(Runnable operation)
    {
        this.history.begin();

        try
        {
            operation.run();
            this.history.commit();
        }
        catch (RuntimeException e)
        {
            this.history.cancel();
            throw e;
        }
        finally
        {
            this.invalidate();
        }
    }

    public void invalidate()
    {
        this.surface.invalidate(new PixelRegion(0, 0, this.project.width.get(), this.project.height.get()));
    }

    public PixelRegion region()
    {
        return this.selection == null ? new PixelRegion(0, 0, this.project.width.get(), this.project.height.get()) : this.selection;
    }

    public void close()
    {
        this.surface.close();
    }
}
