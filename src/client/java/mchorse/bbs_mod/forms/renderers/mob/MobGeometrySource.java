package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.geometry.DrawnParts;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.GeometrySource;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;

import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;

/** The bones of a mob as they were measured for a draw. A boat or a cart has none, and is one thing. */
public final class MobGeometrySource implements GeometrySource
{
    private final MobSkeleton skeleton;
    private final MobMeasure measure;
    private final ColorBounds body;
    private final Supplier<List<GeometryPiece.Part>> bodyParts;

    /**
     * @param skeleton  {@code null} for an entity without bones
     * @param body      the box of the entity, for one the game draws without cubes
     * @param bodyParts what hangs from the form
     */
    public MobGeometrySource(MobSkeleton skeleton, MobMeasure measure, ColorBounds body, Supplier<List<GeometryPiece.Part>> bodyParts)
    {
        this.skeleton = skeleton;
        this.measure = measure;
        this.body = body;
        this.bodyParts = bodyParts;
    }

    @Override
    public Collection<String> bones()
    {
        return this.skeleton == null ? List.of() : this.skeleton.getParts().keySet();
    }

    /** @return the bones, and the name of what is drawn with none of them */
    public Collection<String> places()
    {
        List<String> places = new ArrayList<>(this.bones());

        places.add(PieceReach.FORM);

        return places;
    }

    @Override
    public String parent(String bone)
    {
        return this.skeleton.getParent(bone);
    }

    @Override
    public List<GeometryPiece.Part> parts(String bone)
    {
        List<GeometryPiece.Part> parts = new ArrayList<>(this.measure.partsOf(bone));

        if (bone.equals(PieceReach.FORM) && this.measure.isEmpty())
        {
            DrawnParts.add(parts, bone, this.body, new Matrix4f());
        }

        return parts;
    }

    @Override
    public List<GeometryPiece.Part> bodyParts(String bone)
    {
        return bone.equals(PieceReach.FORM) ? this.bodyParts.get() : List.of();
    }
}
