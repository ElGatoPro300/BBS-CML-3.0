package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.FormGeometry;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.utils.MatrixStackUtils;

import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import java.util.List;
import java.util.function.BiConsumer;

/**
 * What the geometry modifiers do to a model in the draw in course. The faces take it from their limb ({@code ModelGroup.shape}, {@code BOBJBone.shape}),
 * which goes with the pose to the draws that wait in a queue; what is placed with a bone (armor, items, body parts) asks for it here.
 */
public final class ModelFormGeometry extends FormGeometry
{
    private ModelInstance model;

    ModelFormGeometry(ModelForm form)
    {
        super(form);
    }

    /** Once the model has its final pose, and where it is was noted for the motion. */
    void prepare(ModelInstance model, FormRenderingContext context, BiConsumer<String, List<GeometryPiece.Part>> equipment, BiConsumer<String, List<GeometryPiece.Part>> bodyParts)
    {
        LimbGeometrySource source = model.model instanceof BOBJModel skinned
            ? new SkinnedGeometrySource(model, skinned, equipment, bodyParts)
            : new ModelGeometrySource(model, (Model) model.model, equipment, bodyParts);

        this.model = model;
        this.prepare(source, context, false);
        source.shape(this);
    }

    @Override
    public void clear()
    {
        super.clear();

        this.model = null;
    }

    /** @return the limb of the model of this draw a bone is, or an empty text when it does not have it */
    @Override
    public String limbOf(String bone)
    {
        return LimbGeometrySource.limbOf(this.model, bone);
    }

    @Override
    public Runnable keep()
    {
        Runnable chains = super.keep();
        ModelInstance model = this.model;

        return () ->
        {
            chains.run();
            this.model = model;
        };
    }

    /** Before the matrix of a bone: what is worn or held there is shaped with it. */
    void shape(MatrixStack stack, String bone)
    {
        Matrix4f matrix = this.model == null ? null : this.bone(this.limbOf(bone));

        if (matrix != null)
        {
            MatrixStackUtils.deform(stack, matrix);
        }
    }
}
