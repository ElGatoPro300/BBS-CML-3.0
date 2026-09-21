package mchorse.bbs_mod.ui.morphing.camera;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.UIModelRenderer;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.Perspective;

/** Owns world capture and camera state only while the morph viewport is visible. */
public class MorphPreviewSession
{
    private final UIModelRenderer viewport;
    private final ImmersiveMorphingCameraController controller;

    private boolean active;
    private Perspective previousPerspective;
    private boolean previousCustomSize;
    private int previousWidth;
    private int previousHeight;

    public MorphPreviewSession(UIModelRenderer viewport)
    {
        this.viewport = viewport;
        this.controller = new ImmersiveMorphingCameraController(() -> this.viewport);
    }

    public void update(boolean visible, UIContext context)
    {
        MinecraftClient client = MinecraftClient.getInstance();

        if (!visible || client.player == null || client.world == null || context == null
            || context.menu.width <= 0 || context.menu.height <= 0 || this.viewport.area.w <= 0 || this.viewport.area.h <= 0)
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

            BBSModClient.getCameraController().add(this.controller);
            client.options.setPerspective(Perspective.THIRD_PERSON_BACK);
        }

        /* Called before world rendering, when window dimensions are still real. */
        int width = Math.max(2, Math.round(this.viewport.area.w * client.getWindow().getWidth() / (float) context.menu.width));
        int height = Math.max(2, Math.round(this.viewport.area.h * client.getWindow().getHeight() / (float) context.menu.height));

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
        BBSModClient.getCameraController().remove(this.controller);
        MinecraftClient.getInstance().options.setPerspective(this.previousPerspective);
        BBSRendering.setCustomSize(this.previousCustomSize, this.previousWidth, this.previousHeight);
        this.viewport.subMouseReleased(this.viewport.getContext());
    }
}
