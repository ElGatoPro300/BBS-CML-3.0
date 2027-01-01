package mchorse.bbs_mod.ui.forms.editors.utils;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.client.rendering.soft.SoftTransparency;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.modifiers.motion.LiveMotion;
import mchorse.bbs_mod.modifiers.motion.MotionBakes;
import mchorse.bbs_mod.modifiers.trail.CopyPreviewRenderer;
import mchorse.bbs_mod.platform.GuiMatrices;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.UIModelRenderer;
import mchorse.bbs_mod.utils.PreviewTickClock;

import net.minecraft.client.renderer.texture.OverlayTexture;

public class UIFormRenderer extends UIModelRenderer
{
    protected final PreviewTickClock clock = new PreviewTickClock();
    public Form form;

    @Override
    protected void updateLogic(UIContext context)
    {
        int ticks = this.clock.advance(System.nanoTime());
        for (int i = 0; i < ticks; i++) this.update();
    }

    @Override
    protected void update()
    {
        this.entity.update();
        super.update();
    }

    protected int getPreviewLight()
    {
        return BBSRendering.resolveEntityBlockLight(this.entity, LightTexture.pack(15, 15));
    }

    public float getPreviewTransition(UIContext context)
    {
        return this.clock.getTransition();
    }

    public float getPreviewTick(UIContext context)
    {
        return this.timer + this.getPreviewTransition(context);
    }

    @Override
    protected void renderUserModel(UIContext context)
    {
        if (this.form == null)
        {
            return;
        }

        int previewLight = this.getPreviewLight();

        FormRenderingContext formContext = new FormRenderingContext()
            .set(FormRenderType.PREVIEW, this.entity, GuiMatrices.space(context.batcher.getContext()), previewLight, OverlayTexture.NO_OVERLAY, this.getPreviewTransition(context))
            .camera(this.camera)
            .previewTick(this.getPreviewTick(context))
            .modelRenderer()
            .equipment(BBSSettings.previewEquipment.get());

        /* Translucent parts are drawn back to front over the rest, as in the world */
        try (SoftTransparency.PreviewScope scope = BBSModClient.getSoftTransparency().openPreview())
        {
            CopyPreviewRenderer.renderCopies(this.form, formContext);
            LiveMotion.beginPreview(this.form);
            FormUtilsClient.render(this.form, formContext);
        }
        finally
        {
            MotionBakes.end(this.form);
        }
    }
}
