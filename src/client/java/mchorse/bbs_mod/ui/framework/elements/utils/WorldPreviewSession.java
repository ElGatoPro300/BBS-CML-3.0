package mchorse.bbs_mod.ui.framework.elements.utils;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.controller.ICameraController;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.Area;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.Perspective;

/** Scoped world capture shared by editors that display Minecraft inside a viewport. */
public final class WorldPreviewSession
{
    private boolean active;
    private Perspective previousPerspective;
    private boolean previousCustomSize;
    private int previousWidth;
    private int previousHeight;
    private ICameraController controller;

    public void update(boolean visible, UIContext context, Area viewport, ICameraController controller, Perspective perspective)
    {
        MinecraftClient client = MinecraftClient.getInstance();

        if (!visible || client.player == null || client.world == null || context == null
            || context.menu.width <= 0 || context.menu.height <= 0 || viewport.w <= 0 || viewport.h <= 0)
        {
            this.close();

            return;
        }

        if (!this.active)
        {
            this.previousPerspective = client.options.getPerspective();
            this.previousCustomSize = BBSRendering.isCustomSize();
            this.previousWidth = BBSRendering.getVideoWidth();
            this.previousHeight = BBSRendering.getVideoHeight();
            this.active = true;
        }

        if (this.controller != controller)
        {
            this.releaseCamera();
            this.controller = controller;

            if (this.controller != null)
            {
                BBSModClient.getCameraController().add(this.controller);
            }
        }

        client.options.setPerspective(perspective);

        /* Invoked before the world pass, while the window still reports its real size. */
        int width = Math.max(2, Math.round(viewport.w * client.getWindow().getWidth() / (float) context.menu.width));
        int height = Math.max(2, Math.round(width * viewport.h / (float) viewport.w));

        if (!BBSRendering.isCustomSize() || width != BBSRendering.getVideoWidth() || height != BBSRendering.getVideoHeight())
        {
            BBSRendering.setCustomSize(true, width, height);
        }
    }

    public void close()
    {
        if (!this.active)
        {
            return;
        }

        this.active = false;
        this.releaseCamera();
        MinecraftClient.getInstance().options.setPerspective(this.previousPerspective);
        BBSRendering.setCustomSize(this.previousCustomSize, this.previousWidth, this.previousHeight);
    }

    private void releaseCamera()
    {
        if (this.controller != null)
        {
            BBSModClient.getCameraController().remove(this.controller);
            this.controller = null;
        }
    }
}
