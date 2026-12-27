package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.FormGeometry;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.modifiers.geometry.GeometryChain;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.GeometryStream;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryQuads;
import mchorse.bbs_mod.utils.MatrixStackUtils;

import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * What the geometry modifiers do to a model in the draw in course. The faces take it from their limb ({@code ModelGroup.shape}, {@code BOBJBone.shape}),
 * which goes with the pose to the draws that wait in a queue; what is placed with a bone (armor, items, body parts) asks for it here.
 */
public final class ModelFormGeometry extends FormGeometry
{
    private ModelInstance model;
    private LimbGeometrySource source;
    /** What was needed to cut the quads that go with each limb. */
    private final Map<String, GeometryQuads> quads = new HashMap<>();

    ModelFormGeometry(ModelForm form)
    {
        super(form);
    }

    /**
     * Once the model has its final pose, and where it is was noted for the motion.
     *
     * @param skins      what each limb is going to be drawn with
     * @param holesApart whether the draw can leave out by itself what a dissolve takes from the limbs
     */
    void prepare(ModelInstance model, FormRenderingContext context, LimbSkins skins, BiConsumer<String, List<GeometryPiece.Part>> equipment, BiConsumer<String, List<GeometryPiece.Part>> bodyParts, boolean holesApart)
    {
        LimbGeometrySource source = model.model instanceof BOBJModel skinned
            ? new SkinnedGeometrySource(model, skinned, skins, equipment, bodyParts, holesApart)
            : new ModelGeometrySource(model, (Model) model.model, skins, equipment, bodyParts, holesApart);

        this.model = model;
        this.source = source;
        this.prepare(source, context, false);
        source.shape(this);
    }

    @Override
    public void clear()
    {
        super.clear();

        this.model = null;
        this.source = null;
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
        LimbGeometrySource source = this.source;

        return () ->
        {
            chains.run();
            this.model = model;
            this.source = source;
        };
    }

    private GeometryPiece.Part bodyOf(String limb, Consumer<List<GeometryPiece.Part>> body)
    {
        List<GeometryPiece.Part> parts = new ArrayList<>();

        if (body != null)
        {
            body.accept(parts);
        }

        return parts.isEmpty() ? this.source.faces(limb) : parts.get(0);
    }

    /**
     * Before the matrix of a bone: what is worn or held there is shaped with it.
     *
     * @param placed the matrix of the bone, that comes next
     * @param body   measures what is going to be drawn when it has sides of its own (a sword), or {@code null} for what only covers the limb
     * @return what is left to do to its points while it is drawn (see {@code CustomVertexConsumerProvider#deforming}), or {@code null} for nothing
     */
    GeometryStream shape(MatrixStack stack, String bone, Matrix4f placed, Consumer<List<GeometryPiece.Part>> body)
    {
        String limb = this.model == null ? null : this.limbOf(bone);
        GeometryChain chain = limb == null ? null : this.chain(limb);

        if (chain == null)
        {
            return null;
        }

        BoneDeform faces = chain.needsMesh() ? BoneDeform.of(chain, placed, this.bodyOf(limb, body)) : null;
        Matrix4f matrix = faces == null || !faces.moves() ? this.bone(limb) : null;

        if (matrix != null)
        {
            MatrixStackUtils.deform(stack, matrix);
        }

        return faces == null ? null : GeometryStream.of(this.quads.computeIfAbsent(limb, GeometryQuads::new), faces, new Matrix4f(stack.peek().getPositionMatrix()).mul(placed), Holes.canBeApart(this.form));
    }
}
