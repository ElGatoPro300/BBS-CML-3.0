package mchorse.bbs_mod.modifiers.geometry;

import mchorse.bbs_mod.utils.AABB;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The bones an effect treats as one thing, so an arm with an elbow does not break in two: a chosen limb with its children, one bone, or the whole form.
 * It is measured as it is posed and before any effect, whatever else is in the stack. Zero-UI.
 *
 * @param bones  every bone of the piece, also the ones with no geometry
 * @param parts  everything drawn with those bones; there is at least one
 * @param weight how much the modifier acts on this piece, above 0 and up to 1, besides the strength it has as a whole
 * @param parents the bone each bone hangs from, when it hangs from one
 */
public record GeometryPiece(List<String> bones, List<Part> parts, float weight, Map<String, String> parents)
{
    /**
     * Something drawn with a bone: its faces, an item, a body part.
     *
     * @param bone   the bone it is drawn with, whose motion it follows
     * @param box    the box around its faces at rest, in a space of its own
     * @param matrix from that space to the one of the root of the form, as it is posed
     * @param rest   where its points are when its joint does not bend it, or {@code null} for something without one
     * @param matter what there is in the box, or {@code null} when it is full, and painted as the form is
     */
    public record Part(String bone, AABB box, Matrix4f matrix, Rest rest, PieceMatter matter)
    {
        /** Takes a point, and the direction the surface faces there ({@code null} when nobody asks), back to where they are at rest, in place and in the space of the box. */
        public interface Rest
        {
            void apply(Vector3f point, Vector3f normal);

            /** Takes a point that is at rest to where its joint has it now, the same way. */
            void undo(Vector3f point);
        }

        public Part(String bone, AABB box, Matrix4f matrix)
        {
            this(bone, box, matrix, null, null);
        }

        public Part(String bone, AABB box, Matrix4f matrix, Rest rest)
        {
            this(bone, box, matrix, rest, null);
        }

        public Part of(PieceMatter matter)
        {
            return new Part(this.bone, this.box, this.matrix, this.rest, matter);
        }

        /** One of the eight corners, in the space of the root. */
        public Vector3f corner(int index, Vector3f dest)
        {
            return this.at((index & 1) == 0 ? 0D : 1D, (index & 2) == 0 ? 0D : 1D, (index & 4) == 0 ? 0D : 1D, dest);
        }

        /** The middle, in the space of the root. */
        public Vector3f centre(Vector3f dest)
        {
            return this.at(0.5D, 0.5D, 0.5D, dest);
        }

        /** How big it is next to other parts: half the surface of its box as it is posed, so a sheet counts too. */
        public float size()
        {
            Vector3f x = this.matrix.transformDirection(new Vector3f((float) this.box.w, 0F, 0F));
            Vector3f y = this.matrix.transformDirection(new Vector3f(0F, (float) this.box.h, 0F));
            Vector3f z = this.matrix.transformDirection(new Vector3f(0F, 0F, (float) this.box.d));

            return new Vector3f(x).cross(y).length() + new Vector3f(y).cross(z).length() + z.cross(x).length();
        }

        /** A place of the box, 0 to 1 along each of its sides, in the space of the root. */
        public Vector3f at(double x, double y, double z, Vector3f dest)
        {
            dest.set((float) (this.box.x + this.box.w * x), (float) (this.box.y + this.box.h * y), (float) (this.box.z + this.box.d * z));

            return this.matrix.transformPosition(dest);
        }
    }

    /** The corner of a box that is the furthest along a direction ({@code side} 1) or against it (-1), without going through the eight. */
    private static float reach(Part part, Vector3f direction, float side)
    {
        AABB box = part.box();
        Matrix4f matrix = part.matrix();
        float halfX = (float) box.w * 0.5F;
        float halfY = (float) box.h * 0.5F;
        float halfZ = (float) box.d * 0.5F;
        float x = direction.x * matrix.m00() + direction.y * matrix.m01() + direction.z * matrix.m02();
        float y = direction.x * matrix.m10() + direction.y * matrix.m11() + direction.z * matrix.m12();
        float z = direction.x * matrix.m20() + direction.y * matrix.m21() + direction.z * matrix.m22();
        float origin = direction.x * matrix.m30() + direction.y * matrix.m31() + direction.z * matrix.m32();
        float middle = origin + x * ((float) box.x + halfX) + y * ((float) box.y + halfY) + z * ((float) box.z + halfZ);

        return middle + side * (Math.abs(x * halfX) + Math.abs(y * halfY) + Math.abs(z * halfZ));
    }

    public GeometryPiece
    {
        bones = List.copyOf(bones);
        parts = List.copyOf(parts);

        if (parts.isEmpty())
        {
            throw new IllegalArgumentException("a piece needs the geometry of a bone at least");
        }
    }

    /** @return the bone every other one hangs from: the limb that was chosen, or the one of the whole form */
    public String top()
    {
        for (String bone : this.bones)
        {
            if (!this.bones.contains(this.parents.getOrDefault(bone, "")))
            {
                return bone;
            }
        }

        return this.bones.get(0);
    }

    /** @return the bones from one of them up to the top, both among them */
    public List<String> upFrom(String bone, String top)
    {
        List<String> up = new ArrayList<>();

        for (String at = bone; at != null && up.size() < this.bones.size(); at = at.equals(top) ? null : this.parents.getOrDefault(at, top))
        {
            up.add(at);
        }

        return up;
    }

    /** @return by each bone up to the top, everything that hangs from it, its own parts among them */
    public Map<String, List<Part>> hanging(String top)
    {
        Map<String, List<Part>> hanging = new HashMap<>();

        for (Part part : this.parts)
        {
            for (String bone : this.upFrom(part.bone(), top))
            {
                hanging.computeIfAbsent(bone, (key) -> new ArrayList<>()).add(part);
            }
        }

        return hanging;
    }

    /** What a limb is with everything that hangs from it, as one thing that moves as that limb does. */
    public GeometryPiece limb(String bone, List<Part> parts)
    {
        return new GeometryPiece(List.of(bone), parts.stream().map((part) -> new Part(bone, part.box(), part.matrix())).toList(), this.weight, Map.of());
    }

    /** @return how far the piece gets along a direction of the space of the root, measured from its origin */
    public float max(Vector3f direction)
    {
        float max = Float.NEGATIVE_INFINITY;

        for (Part part : this.parts)
        {
            max = Math.max(max, reach(part, direction, 1F));
        }

        return max;
    }

    /** @return where the piece starts along a direction of the space of the root, measured from its origin */
    public float min(Vector3f direction)
    {
        float min = Float.POSITIVE_INFINITY;

        for (Part part : this.parts)
        {
            min = Math.min(min, reach(part, direction, -1F));
        }

        return min;
    }

    /** The middle of the piece along each axis of the space of the root. */
    public Vector3f centre(Vector3f dest)
    {
        Vector3f x = new Vector3f(1F, 0F, 0F);
        Vector3f y = new Vector3f(0F, 1F, 0F);
        Vector3f z = new Vector3f(0F, 0F, 1F);

        return dest.set(this.min(x) + this.max(x), this.min(y) + this.max(y), this.min(z) + this.max(z)).mul(0.5F);
    }
}
