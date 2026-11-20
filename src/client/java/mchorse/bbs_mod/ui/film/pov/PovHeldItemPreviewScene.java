package mchorse.bbs_mod.ui.film.pov;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ItemForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.ItemFormRenderer;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.ui.forms.editors.utils.IFormPreviewScene;
import mchorse.bbs_mod.ui.forms.editors.utils.UIPickableFormRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.utils.MatrixStackUtils;

import net.minecraft.world.item.ItemDisplayContext;

import org.joml.Matrix4f;

import com.mojang.renderpearl.backend.opengl.GlStateManager;

/** Camera-space item placement shared by native mesh picking and form gizmo origins. */
public final class PovHeldItemPreviewScene implements IFormPreviewScene
{
    private final PovHandPreviewScene arms = new PovHandPreviewScene();
    private final Form reference;
    private final ItemForm other;
    private final boolean left;

    public PovHeldItemPreviewScene(Form reference, ItemForm other, boolean left)
    {
        this.reference = reference;
        this.other = other;
        this.left = left;
    }

    public static Matrix4f placement(ItemForm item, boolean left)
    {
        return item.transform.get().createMatrix().translate(left ? -0.56F : 0.56F, -0.52F, -0.72F);
    }

    @Override
    public boolean supports(Form form)
    {
        return form instanceof ItemForm;
    }

    @Override
    public void setupCamera(UIPickableFormRenderer renderer)
    {
        this.arms.setupCamera(renderer);
    }

    @Override
    public void render(Form form, FormRenderingContext context)
    {
        BBSRendering.renderOffscreen(() ->
        {
            StencilMap stencil = context.stencilMap;
            try (RenderPassState state = new RenderPassState())
            {
                context.stencilMap = null;
                if (stencil != null) mchorse.bbs_mod.client.BBSRendering.colorMask(false, false, false, false);
                if (this.reference instanceof ModelForm) this.arms.render(this.reference, context);
                this.draw(this.other, !this.left, context);
            }
            finally
            {
                context.stencilMap = stencil;
            }
            this.draw((ItemForm) form, this.left, context);
            if (stencil != null) stencil.addPicking(form);
        });
    }

    private void draw(ItemForm item, boolean left, FormRenderingContext context)
    {
        ItemDisplayContext previous = item.modelTransform.getRuntimeValue();
        context.stack.pushPose();
        try
        {
            MatrixStackUtils.multiply(context.stack, placement(item, left));
            item.modelTransform.setRuntimeValue(left ? ItemDisplayContext.FIRST_PERSON_LEFT_HAND : ItemDisplayContext.FIRST_PERSON_RIGHT_HAND);
            ((ItemFormRenderer) FormUtilsClient.getRenderer(item)).renderHeldItem(context, left);
        }
        finally
        {
            item.modelTransform.setRuntimeValue(previous);
            context.stack.popPose();
        }
    }

    @Override
    public MatrixCache collectMatrices(Form form, IEntity entity, float transition)
    {
        Matrix4f matrix = placement((ItemForm) form, this.left);
        MatrixCache matrices = new MatrixCache();
        matrices.put("", matrix, new Matrix4f().translation(matrix.m30(), matrix.m31(), matrix.m32()));
        return matrices;
    }
}
