package mchorse.bbs_mod.ui.morphing;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.UIModelRenderer;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.MinecraftClient;

/** World viewport using the shared model viewer's orbit, pan and zoom controls. */
public class UIMorphPreviewCard extends UIModelRenderer
{
    @Override
    public void reset()
    {
        super.reset();

        this.dragging = 0;
        this.setPosition(0F, 0.9F, 0F);
        this.setDistance(15);
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        this.updateCamera();
        super.subMouseClicked(context);

        return this.area.isInside(context);
    }

    @Override
    public boolean subMouseScrolled(UIContext context)
    {
        super.subMouseScrolled(context);

        /* Keep a nonzero orbit radius so panning has a valid intersection plane. */
        this.distance.setX(Math.max(3, this.distance.getX()));

        return this.area.isInside(context);
    }

    @Override
    public void render(UIContext context)
    {
        this.processInputs(context);
        this.camera.rotation.x = MathUtils.clamp(this.camera.rotation.x, MathUtils.toRad(-89F), MathUtils.toRad(89F));
        this.updateCamera();

        context.batcher.dropShadow(this.area.x, this.area.y, this.area.ex(), this.area.ey(), 16, Colors.A50, 0);
        this.area.render(context.batcher, BBSSettings.surfaceDark() | Colors.A100);

        if (MinecraftClient.getInstance().world != null && BBSRendering.isCustomSize())
        {
            Texture texture = BBSRendering.getTexture();

            context.batcher.texturedBox(texture.id, Colors.WHITE, this.area.x, this.area.y, this.area.w, this.area.h,
                0, texture.height, texture.width, 0, texture.width, texture.height);
        }

        context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), BBSSettings.primaryColor(Colors.A100));
    }

    private void updateCamera()
    {
        this.setupPosition();
        this.camera.updatePerspectiveProjection(Math.max(1, this.area.w), Math.max(1, this.area.h));
        this.camera.updateView();
    }

    @Override
    protected void renderUserModel(UIContext context)
    {
        /* The player is rendered by the world pipeline, including Iris passes. */
    }
}
