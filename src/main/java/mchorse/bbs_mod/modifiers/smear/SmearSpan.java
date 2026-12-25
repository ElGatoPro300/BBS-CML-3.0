package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryKey;

import org.joml.Vector3f;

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
    }

    private static float bend(float reach)
    {
        reach = Math.min(1F, reach);

        return reach * reach * (1F + JOINT) / (reach + JOINT);
    }

    /**
     * How far along the piece a point is, from the pivot of a turn to its tip. Something that is carried around does not start where it is held: there, who holds it is left behind already, and it
     * goes on from that.
     */
    private float reach(float goes)
    {
        float reach = goes / this.pull.turn().fastest();
        float held = 0F;

        for (int i = this.pull.held().size() - 1; i >= 0; i--)
        {
            float each = bend(reach * this.pull.held().get(i));

            held = i == this.pull.held().size() - 1 ? each : each + (held - each) * HELD;
        }

        float own = bend(reach);

        /* In a straight line there is no pivot, and all of it goes as far */
        return this.pull.held().isEmpty() ? own : own + (held - own) * HELD * (1F - this.sides);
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
        key.add(this.goes).add(this.centre).add(this.width).add(this.sides).add(this.pull.turn().fastest() * INSTANTS).add(this.pull.held().size());

        this.pull.held().forEach(key::add);
    }
}
