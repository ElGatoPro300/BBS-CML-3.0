package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.geometry.DrawnParts;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.GeometrySource;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryGrain;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometrySurface;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;
import mchorse.bbs_mod.utils.AABB;

import org.joml.Matrix4f;
import org.joml.Vector3f;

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
    /** {@link #grain}, or 0 when nobody asked for it. */
    private float grain;
    /** What is done to it, and its parts as they were drawn, once they are. */
    private MobShape shape;
    private GeometrySurface surface;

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

    void setShape(MobShape shape)
    {
        this.shape = shape;
    }

    /** All that hangs from a mob hangs from the whole of it, whatever part it is over. */
    @Override
    public GeometrySurface surface(String bone)
    {
        if (this.surface == null || this.surface.isEmpty())
        {
            this.surface = this.shape == null ? null : this.shape.surface();
        }

        return this.surface;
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
    public boolean hasMesh()
    {
        return true;
    }

    /** Its cubes and what it holds: the faces are only known when they are drawn. */
    @Override
    public float grain()
    {
        if (this.grain <= 0F)
        {
            this.grain = GeometryGrain.ofBoxes(this.places().stream().flatMap((place) -> this.parts(place).stream()).map(GeometryPiece.Part::box).toList());
        }

        return this.grain;
    }

    /** @return what the faces of a bone are of: its own cubes, without what it wears, or all of the mob for what goes with none */
    @Override
    public GeometryPiece.Part faces(String bone)
    {
        List<GeometryPiece.Part> parts = bone.equals(PieceReach.FORM) ? List.of() : this.measure.partsOf(bone);

        if (!parts.isEmpty())
        {
            Matrix4f first = parts.get(0).matrix();

            return new GeometryPiece.Part(bone, around(parts.stream().filter((part) -> part.matrix().equals(first)).toList(), false), first);
        }

        List<GeometryPiece.Part> all = new ArrayList<>();

        this.places().forEach((place) -> all.addAll(this.parts(place)));

        return new GeometryPiece.Part(bone, around(all, true), new Matrix4f());
    }

    /** @param root whether it is measured in the space of the root of the form, and not in the one the parts share */
    private static AABB around(List<GeometryPiece.Part> parts, boolean root)
    {
        Vector3f min = new Vector3f(Float.MAX_VALUE);
        Vector3f max = new Vector3f(-Float.MAX_VALUE);
        Vector3f corner = new Vector3f();

        for (GeometryPiece.Part part : parts)
        {
            GeometryPiece.Part placed = root ? part : new GeometryPiece.Part(part.bone(), part.box(), new Matrix4f());

            for (int i = 0; i < 8; i++)
            {
                min.min(placed.corner(i, corner));
                max.max(corner);
            }
        }

        return AABB.fromTwoPoints(min.x, min.y, min.z, max.x, max.y, max.z);
    }

    @Override
    public List<GeometryPiece.Part> bodyParts(String bone)
    {
        return bone.equals(PieceReach.FORM) ? this.bodyParts.get() : List.of();
    }
}
