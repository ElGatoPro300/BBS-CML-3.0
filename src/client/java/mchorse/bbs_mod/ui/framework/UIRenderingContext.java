package mchorse.bbs_mod.ui.framework;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.graphics.texture.TextureManager;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

public class UIRenderingContext
{
    public Batcher2D batcher;

    private List<Runnable> runnables = new ArrayList<>();

    public UIRenderingContext(GuiGraphicsExtractor context)
    {
        this.batcher = new Batcher2D(context);
    }

    public void setContext(GuiGraphicsExtractor context)
    {
        this.batcher.setContext(context);
    }

    /* Rendering context implementations */

    public TextureManager getTextures()
    {
        return BBSModClient.getTextures();
    }

    public void postRunnable(Runnable runnable)
    {
        this.runnables.add(runnable);
    }

    public void executeRunnables()
    {
        /* One of them can ask for another, which goes after the next frame */
        List<Runnable> runnables = this.runnables;

        this.runnables = new ArrayList<>();

        for (Runnable runnable : runnables)
        {
            runnable.run();
        }
    }
}
