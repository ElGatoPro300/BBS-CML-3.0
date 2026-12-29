package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryKey;
import mchorse.bbs_mod.utils.AABB;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.List;

/**
 * How much of a motion each point of what moves is left behind by: from the pivot of a turn to its tip, and from its leading side to the trailing one. Zero-UI.
 */
final class SmearSpan
{
    /** How much of its reach, next to the joint, a limb hardly bends in: without it there would be a corner there. */
    private static final float JOINT = 0.15F;
    /** How much of the smear of what carries it something has next to it. With all of it there would be nothing left to bend from there to its tip. */
    private static final float HELD = 0.5F;
    /** What goes in an instant is too short to be told apart in a key. */
    private static final float INSTANTS = 256F;

    private final SmearPull pull;
    /** Where all that moves goes, the place of its middle along that, and how much it measures. */
    private final Vector3f goes;
    private final float centre;
    private final float width;
    /** How much is left behind in the middle, and from the leading side to the trailing one. */
    private final float middle;
    private final float sides;
    /** How much all of it is left behind at least, because of who holds it. */
    private final float held;

    /** @param whole how much a ring of it goes as one, 0 to 1, instead of from its leading side to the trailing one */
    SmearSpan(SmearPull pull, float whole)
    {
        GeometryPiece piece = pull.piece();
        Vector3f goes = pull.turn().goes(piece.centre(new Vector3f()), new Vector3f()).normalize();

        this.pull = pull;
        /* What turns around its own middle goes nowhere, and it has no sides either */
        this.goes = goes.isFinite() ? goes : new Vector3f(0F, 1F, 0F);
        this.width = Math.max(piece.max(this.goes) - piece.min(this.goes), pull.minWidth());
        this.centre = piece.max(this.goes) - this.width * 0.5F;
        this.middle = (1F + whole) * 0.5F;
        this.sides = 1F - whole;
        /* In a straight line there is no pivot, and all of it goes as far */
        this.held = pull.held().isEmpty() || !(whole > 0F) ? 0F : this.heldAt(this.holdOf(piece)) * HELD * whole;
    }

    private static float bend(float reach)
    {
        reach = Math.min(1F, reach);

        return reach * reach * (1F + JOINT) / (reach + JOINT);
    }

    /** @return where it is held: the place of it that is the nearest to its origin, which is what hangs from who holds it */
    private Vector3f holdOf(GeometryPiece piece)
    {
        Vector3f hold = piece.centre(new Vector3f());
        Vector3f point = new Vector3f();
        float nearest = Float.MAX_VALUE;

        for (GeometryPiece.Part part : piece.parts())
        {
            Matrix4f back = new Matrix4f(part.matrix()).invert();

            if (!back.isFinite())
            {
                continue;
            }

            AABB box = part.box();

            back.getTranslation(point);
            point.set(
                Math.max((float) box.x, Math.min((float) (box.x + box.w), point.x)),
                Math.max((float) box.y, Math.min((float) (box.y + box.h), point.y)),
                Math.max((float) box.z, Math.min((float) (box.z + box.d), point.z))
            );
            part.matrix().transformPosition(point);

            if (point.lengthSquared() < nearest)
            {
                nearest = point.lengthSquared();
                hold.set(point);
            }
        }

        return hold;
    }

    /** @return how much the ones that hold it are left behind at that place, with each of them held by the next one */
    private float heldAt(Vector3f hold)
    {
        List<Float> times = this.pull.held();
        float reach = this.pull.turn().goes(hold, new Vector3f()).length() / this.pull.turn().fastest();
        float held = 0F;

        for (int i = times.size() - 1; i >= 0; i--)
        {
            float each = bend(reach * times.get(i));

            held = i == times.size() - 1 ? each : each + (held - each) * HELD;
        }

        return held;
    }

    /**
     * How far along the piece a point is, from the pivot of a turn to its tip. Something that is carried around does not start where it is held: there, who holds it is left behind already, and it
     * goes on from that. It is the same amount for all of it: next to who holds it that one bends a lot in very little, and following it there would twist the end that is held.
     */
    private float reach(float goes)
    {
        return this.held + (1F - this.held) * bend(goes / this.pull.turn().fastest());
    }

    Vector3f goes()
    {
        return this.goes;
    }

    float width()
    {
        return this.width;
    }

    float sides()
    {
        return this.sides;
    }

    /**
     * @param goes how far the point went in the last instant
     * @return 0 for what stays where it is, 1 for what is left behind the most
     */
    float back(Vector3f point, float goes)
    {
        float reach = this.reach(goes);

        /* What another motion took further than its sides is on that side, or it would be stretched twice */
        float side = Math.max(-0.5F, Math.min(0.5F, (point.dot(this.goes) - this.centre) / this.width));

        return reach * (this.middle - side * this.sides);
    }

    void key(GeometryKey key)
    {
        key.add(this.goes).add(this.centre).add(this.width).add(this.sides).add(this.pull.turn().fastest() * INSTANTS).add(this.held);
    }
}
