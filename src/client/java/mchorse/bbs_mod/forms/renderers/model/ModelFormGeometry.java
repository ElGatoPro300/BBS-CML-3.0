package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.modifiers.ModifierFrameTables;
import mchorse.bbs_mod.modifiers.geometry.GeometryAbove;
import mchorse.bbs_mod.modifiers.geometry.GeometryChain;
import mchorse.bbs_mod.modifiers.geometry.GeometryChains;
import mchorse.bbs_mod.modifiers.geometry.GeometryContext;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.GeometryTable;
import mchorse.bbs_mod.modifiers.motion.MotionBakes;
import mchorse.bbs_mod.modifiers.motion.MotionPaths;
import mchorse.bbs_mod.utils.MatrixStackUtils;

import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import java.util.List;
import java.util.function.BiConsumer;

/**
 * What the geometry modifiers do to a cubic model in the draw in course. The faces take it from their limb ({@code ModelGroup.shape}), which goes with
 * the pose to the draws that wait in a queue; what is placed with a bone (armor, items, body parts) asks for it here.
 */
public final class ModelFormGeometry
{
    private final ModelForm form;
    private GeometryChains chains;
    private ModelInstance model;

    ModelFormGeometry(ModelForm form)
    {
        this.form = form;
    }

    /** Whether something changes the shape of the form in this draw. The picking sees it as it is posed. */
    boolean isAsked(ModelInstance model, FormRenderingContext context)
    {
        return model.model instanceof Model && (!context.isPicking() || context.maskPass)
            && (!context.geometryAbove.apart().isEmpty() || ModifierFrameTables.of(this.form).get(GeometryTable.CAPABILITY) != null);
    }

    /** Once the model has its final pose, and where it is was noted for the motion. */
    void prepare(ModelInstance model, FormRenderingContext context, BiConsumer<String, List<GeometryPiece.Part>> equipment, BiConsumer<String, List<GeometryPiece.Part>> bodyParts)
    {
        ModelGeometrySource source = new ModelGeometrySource(model, (Model) model.model, equipment, bodyParts);
        GeometryTable table = ModifierFrameTables.of(this.form).get(GeometryTable.CAPABILITY);

        this.model = model;
        this.chains = GeometryChains.of(table, source, new GeometryContext(false, new MotionPaths(MotionBakes.source(this.form))), context.geometryAbove);

        if (this.chains != null)
        {
            source.shape(this.chains);
        }
    }

    public void clear()
    {
        this.chains = null;
        this.model = null;
    }

    /** @return the limb of the model of this draw a bone is, or an empty text when it does not have it */
    public String limbOf(String bone)
    {
        return ModelGeometrySource.limbOf(this.model, bone);
    }

    /** @return what puts back what there is now, for a draw of the form in the middle of its own */
    public Runnable keep()
    {
        GeometryChains chains = this.chains;
        ModelInstance model = this.model;

        return () ->
        {
            this.chains = chains;
            this.model = model;
        };
    }

    /** Before the matrix of a bone: what is worn or held there is shaped with it. */
    void shape(MatrixStack stack, String bone)
    {
        Matrix4f matrix = this.chains == null ? null : matrixOf(this.chains.bone(this.limbOf(bone)));

        if (matrix != null)
        {
            MatrixStackUtils.deform(stack, matrix);
        }
    }

    /** @return the matrix that goes before the one of the bone for the body parts that go along with it, or {@code null} */
    public Matrix4f bodyParts(String bone)
    {
        return this.chains == null ? null : matrixOf(this.chains.bodyParts(this.limbOf(bone)));
    }

    /** @return what a body part that hangs from a bone has to know, or {@code null} when nothing changes the shape of this form */
    public GeometryAbove above(String bone)
    {
        return this.chains == null ? null : this.chains.above(this.limbOf(bone));
    }

    private static Matrix4f matrixOf(GeometryChain chain)
    {
        return chain == null ? null : chain.matrix();
    }
}
