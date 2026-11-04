package mchorse.bbs_mod.ui.forms.editors.utils;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.UIModelRenderer;

import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;

public class UIFormRenderer extends UIModelRenderer
{
    public Form form;

    protected int getPreviewLight()
    {
        return BBSRendering.resolveEntityBlockLight(this.entity, LightmapTextureManager.pack(15, 15));
    }

    protected float getPreviewTransition(UIContext context)
    {
        return context.getTransition();
    }

    protected float getPreviewTick(UIContext context)
    {
        return context.getTickTransition();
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
            .set(FormRenderType.PREVIEW, this.entity, context.batcher.getContext().getMatrices(), previewLight, OverlayTexture.DEFAULT_UV, this.getPreviewTransition(context))
            .camera(this.camera)
            .previewTick(this.getPreviewTick(context))
            .modelRenderer();

        FormUtilsClient.render(this.form, formContext);
    }
}
