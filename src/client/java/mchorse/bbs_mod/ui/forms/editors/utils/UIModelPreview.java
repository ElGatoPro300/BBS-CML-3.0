package mchorse.bbs_mod.ui.forms.editors.utils;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Interactive 3D model preview viewport for {@link UIModelOverlayPanel}.
 */
public final class UIModelPreview extends UIFormRenderer
{
    private static final float DEFAULT_YAW = -30F;
    private static final float DEFAULT_PITCH = 14F;

    private final ModelForm previewForm = new ModelForm();
    private String currentId = "";
    private boolean hasModel;

    public UIModelPreview()
    {
        super();

        this.form = this.previewForm;
        this.grid = true;
        this.resetCamera();
    }

    public void setModel(String id)
    {
        String target = id == null ? "" : id;

        this.currentId = target;
        this.previewForm.model.set(target);
        this.previewForm.texture.set(null);

        ModelInstance instance = target.isEmpty() ? null : BBSModClient.getModels().getModel(target);

        this.hasModel = instance != null;

        if (instance != null && instance.texture != null)
        {
            this.previewForm.texture.set(instance.texture);
        }

        this.resetCamera();
    }

    public void resetCamera()
    {
        this.setRotation(DEFAULT_YAW, DEFAULT_PITCH);
        this.setPosition(0F, 1F, 0F);
        this.setDistance(22);
    }

    @Override
    public void render(UIContext context)
    {
        this.area.render(context.batcher, 0xff0d1118);

        if (this.hasModel)
        {
            super.render(context);
        }
        else
        {
            String empty = UIKeys.OVERLAYS_MODELS_PREVIEW_EMPTY.get();
            int w = context.batcher.getFont().getWidth(empty);
            int h = context.batcher.getFont().getHeight();

            context.batcher.textShadow(empty, this.area.mx() - w / 2, this.area.my() - h / 2, Colors.LIGHTEST_GRAY);
        }

        context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), Colors.A25);
    }
}
