package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifierFrameTables;
import mchorse.bbs_mod.modifiers.geometry.GeometryAbove;
import mchorse.bbs_mod.modifiers.geometry.GeometryChain;
import mchorse.bbs_mod.modifiers.geometry.GeometryChains;
import mchorse.bbs_mod.modifiers.geometry.GeometryContext;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.GeometrySource;
import mchorse.bbs_mod.modifiers.geometry.GeometryStream;
import mchorse.bbs_mod.modifiers.geometry.GeometryTable;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryMesh;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryQuads;
import mchorse.bbs_mod.modifiers.motion.MotionBakes;
import mchorse.bbs_mod.modifiers.motion.MotionPaths;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;

import org.joml.Matrix4f;

import java.util.Collection;
import java.util.List;

/**
 * What the geometry modifiers do to a form in the draw in course. Each renderer gives the bones of its form as they are posed and says how it takes the
 * matrices: one without bones goes whole through the stack.
 */
public class FormGeometry
{
    protected final Form form;
    private GeometryChains chains;
    private Collection<String> bones = List.of();
    private GeometrySource source;
    /** Where the form is, without what the geometry modifiers do; {@code null} when it does not turn to the camera. */
    private Matrix4f placed;
    /** What was needed to cut the faces of a form without bones. */
    private GeometryQuads quads;

    /** Something with too many faces goes as one thing, or it would take longer to draw than everything else. */
    public static boolean isTooBig(int faces)
    {
        return (long) faces * 4 > BBSSettings.modifiersGeometryMaxVertices.get();
    }

    public FormGeometry(Form form)
    {
        this.form = form;
    }

    /** Whether something changes the shape of the form in this draw. The picking sees it as it is posed. */
    public boolean isAsked(FormRenderingContext context)
    {
        return (!context.isPicking() || context.maskPass)
            && (!context.geometryAbove.apart().isEmpty() || context.geometryAbove.along() != null || ModifierFrameTables.of(this.form).get(GeometryTable.CAPABILITY) != null);
    }

    /**
     * Once the form is posed, and where it is was noted for the motion.
     *
     * @param facing whether the form always faces the camera
     */
    public void prepare(GeometrySource source, FormRenderingContext context, boolean facing)
    {
        GeometryTable table = ModifierFrameTables.of(this.form).get(GeometryTable.CAPABILITY);

        this.source = source;
        this.bones = source.bones();
        this.placed = facing ? context.posedMatrix() : null;
        this.chains = GeometryChains.of(table, source, new GeometryContext(source.hasMesh(), new MotionPaths(MotionBakes.source(this.form), facing)), context.geometryAbove);
    }

    public void clear()
    {
        this.chains = null;
        this.source = null;
        this.bones = List.of();
        this.placed = null;
    }

    /** @return what puts back what there is now, for a draw of the form in the middle of its own */
    public Runnable keep()
    {
        GeometryChains chains = this.chains;
        Collection<String> bones = this.bones;
        GeometrySource source = this.source;
        Matrix4f placed = this.placed;

        return () ->
        {
            this.chains = chains;
            this.bones = bones;
            this.source = source;
            this.placed = placed;
        };
    }

    /** @return the name the bone something hangs from has in the source; one the form does not have is {@link PieceReach#FORM} */
    protected String limbOf(String bone)
    {
        return PieceReach.FORM;
    }

    /** @return the matrix that goes before the one of a bone of the source for what cannot move its points, or {@code null} */
    public final Matrix4f bone(String bone)
    {
        return matrixOf(this.chain(bone));
    }

    /** @return everything that is done to a bone of the source, for who can do more than a matrix, or {@code null} */
    public final GeometryChain chain(String bone)
    {
        return this.chains == null ? null : this.chains.bone(bone);
    }

    /** @return the matrix that goes before the one of a bone when its points are moved too, if the form can: {@code null} when they are all there is to do */
    public final Matrix4f placed(String bone)
    {
        return this.placedBy(this.chain(bone));
    }

    private Matrix4f placedBy(GeometryChain chain)
    {
        return chain != null && chain.needsMesh() && this.source != null && this.source.hasMesh() ? chain.matrix() : matrixOf(chain);
    }

    /**
     * What is left to do to the points of a form without bones while it is drawn (see {@code CustomVertexConsumerProvider#deforming}).
     *
     * @param root the stack of the form, with {@link #whole} in it already
     * @return {@code null} for nothing
     */
    public final GeometryStream stream(Matrix4f root)
    {
        GeometryChain chain = this.source instanceof WholeGeometrySource && this.source.hasMesh() ? this.chain(PieceReach.FORM) : null;

        if (chain == null || !chain.needsMesh())
        {
            return null;
        }

        WholeGeometrySource whole = (WholeGeometrySource) this.source;
        List<GeometryPiece.Part> parts = whole.parts(PieceReach.FORM);
        BoneDeform faces = BoneDeform.of(chain, whole.drawn(), parts.isEmpty() ? null : parts.get(0));

        if (faces == null)
        {
            return null;
        }

        int mostParts = GeometryMesh.partsFor(whole.faces());

        if (this.quads == null || this.quads.mostParts() != mostParts)
        {
            this.quads = new GeometryQuads(PieceReach.FORM, mostParts);
        }

        return GeometryStream.of(this.quads, faces, new Matrix4f(root).mul(whole.drawn()));
    }

    /** @return the matrix that is the same for all of the form, or {@code null} when there is none, or some bones have another one */
    public final Matrix4f whole()
    {
        GeometryChain whole = this.chains == null ? null : this.chains.bone(PieceReach.FORM);

        if (whole != null)
        {
            for (String bone : this.bones)
            {
                if (this.chains.bone(bone) != whole)
                {
                    return null;
                }
            }
        }

        return this.placedBy(whole);
    }

    /**
     * @return the matrix that goes before the one of the bone for the body parts that go along with it, or {@code null} when there is none, or when it is not all there is to do: then each
     *         one takes it by itself ({@link #along})
     */
    public final Matrix4f bodyParts(String bone)
    {
        GeometryChain chain = this.chains == null ? null : this.chains.bodyParts(this.limbOf(bone));

        return chain == null || chain.needsMesh() ? null : chain.matrix();
    }

    /** @return what is done to the points of the body parts that go along with a bone, or {@code null} when a matrix is enough ({@link #bodyParts}) */
    public final GeometryChain along(String bone)
    {
        GeometryChain chain = this.chains == null ? null : this.chains.bodyParts(this.limbOf(bone));

        return chain == null || !chain.needsMesh() ? null : chain;
    }

    /** @return the faces of what hangs from a bone hangs from, or {@code null} when it has none */
    public final GeometryPiece.Part skinOf(String bone)
    {
        return this.source == null ? null : this.source.skin(this.limbOf(bone));
    }

    /** @return from where a form without bones left the stack for its body parts to its root: a form that turned to the camera leaves it turned */
    public final Matrix4f hold(FormRenderingContext context)
    {
        return this.placed == null ? new Matrix4f() : new Matrix4f(this.placed).invert().mul(context.posedMatrix());
    }

    /** @return what a body part that hangs from a bone has to know, or {@code null} when nothing changes the shape of this form */
    public final GeometryAbove above(String bone)
    {
        return this.chains == null ? null : this.chains.above(this.limbOf(bone));
    }

    private static Matrix4f matrixOf(GeometryChain chain)
    {
        return chain == null ? null : chain.nearest();
    }
}
