package mchorse.bbs_mod.client.render;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.renderer.item.GunItemRenderer;
import mchorse.bbs_mod.client.renderer.item.ModelBlockItemRenderer;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.ExtrudedForm;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.StructureFormRenderer;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemDisplayContext;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Supplies per-item geometry bounds to vanilla's oversized GUI item renderer. */
public final class FormItemBounds
{
    public static Vector3fc[] collect(Object data, ItemDisplayContext mode)
    {
        if (data instanceof ModelBlockItemRenderer.Item item)
        {
            return collect(item.entity.getProperties().getForm(mode), item.formEntity, item.entity.getProperties().getTransform(mode));
        }
        if (data instanceof GunItemRenderer.Item item)
        {
            return collect(item.properties.getForm(mode), item.formEntity, item.properties.getTransform(mode));
        }
        return null;
    }

    private static Vector3fc[] collect(Form form, IEntity entity, Transform transform)
    {
        List<Vector3fc> points = new ArrayList<>();
        if (form != null)
        {
            float transition = MinecraftClient.getInstance().getRenderTickCounter().getTickProgress(false);
            prepare(form, transition);
            MatrixStack stack = new MatrixStack();
            stack.translate(0.5F, 0F, 0.5F);
            MatrixStackUtils.applyTransform(stack, transform);
            MatrixCache matrices = new MatrixCache();
            FormUtilsClient.getRenderer(form).collectMatrices(entity, stack, matrices, "", transition);
            collect(form, matrices, "", points);
        }
        if (points.isEmpty())
        {
            FormRenderCommands.collectItemBounds(points::add);
        }
        return points.toArray(Vector3fc[]::new);
    }

    private static void prepare(Form form, float transition)
    {
        if (FormUtilsClient.getRenderer(form) instanceof ModelFormRenderer renderer)
        {
            renderer.ensureAnimator(transition);
        }
        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                prepare(part.getForm(), transition);
            }
        }
    }

    private static void collect(Form form, MatrixCache matrices, String path, List<Vector3fc> points)
    {
        boolean collected = false;
        if (FormUtilsClient.getRenderer(form) instanceof StructureFormRenderer structure)
        {
            Matrix4f matrix = matrices.get(path).matrix();
            if (matrix != null)
            {
                collected = structure.collectBounds(matrix, points::add);
            }
        }
        if (form instanceof ExtrudedForm extruded)
        {
            ModelVAO geometry = BBSModClient.getTextures().getExtruder().get(extruded.texture.get());
            Matrix4f matrix = matrices.get(path).matrix();
            if (geometry != null && matrix != null && !extruded.billboard.get())
            {
                geometry.collectBounds(matrix, points::add);
                collected = true;
            }
        }
        if (FormUtilsClient.getRenderer(form) instanceof ModelFormRenderer renderer)
        {
            ModelInstance model = renderer.getModel();
            if (model != null)
            {
                for (Map.Entry<ModelGroup, ModelVAO> entry : model.getVaos().entrySet())
                {
                    ModelGroup group = entry.getKey();
                    Matrix4f bone = matrices.get(StringUtils.combinePaths(path, group.id)).matrix();
                    if (bone != null)
                    {
                        /* Attachment matrices include the bone pivot and a facing correction. */
                        Matrix4f geometry = new Matrix4f(bone).rotateY(-(float) Math.PI)
                            .translate(-group.current.pivot.x / 16F, -group.current.pivot.y / 16F, -group.current.pivot.z / 16F);
                        entry.getValue().collectBounds(geometry, points::add);
                        collected = true;
                    }
                }
            }
        }
        if (!collected)
        {
            Matrix4f matrix = matrices.get(path).matrix();
            if (matrix != null)
            {
                float width = Math.max(1F, form.hitboxWidth.get());
                float height = Math.max(1F, form.hitboxHeight.get());
                for (int corner = 0; corner < 8; corner++)
                {
                    points.add(new Vector3f((corner & 1) == 0 ? -width : width,
                        (corner & 2) == 0 ? -height : height, (corner & 4) == 0 ? -width : width).mulPosition(matrix));
                }
            }
        }
        int index = 0;
        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                collect(part.getForm(), matrices, StringUtils.combinePaths(path, String.valueOf(index)), points);
            }
            index++;
        }
    }
}
