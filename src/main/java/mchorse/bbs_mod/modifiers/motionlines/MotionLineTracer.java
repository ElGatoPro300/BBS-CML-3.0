package mchorse.bbs_mod.modifiers.motionlines;

import mchorse.bbs_mod.modifiers.geometry.GeometryCarrier;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.PieceMatter;
import mchorse.bbs_mod.modifiers.motion.MotionCurve;
import mchorse.bbs_mod.modifiers.motion.MotionHash;
import mchorse.bbs_mod.modifiers.motion.MotionPath;
import mchorse.bbs_mod.modifiers.motion.MotionPaths;
import mchorse.bbs_mod.modifiers.motion.PieceMotion;
import mchorse.bbs_mod.utils.AABB;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntSupplier;

/**
 * Works out the lines of a piece. Each one starts at a place of the piece chosen by the seed and follows the way of that very place, so in a swing they are arcs, longer
 * the further they are from the joint. Nothing depends on what was drawn before. Zero-UI.
 */
final class MotionLineTracer
{
    /** A shorter line (blocks) cannot be seen. */
    private static final float NOTHING = 1.0E-3F;
    /** What each number is drawn for, so the ones of a line have nothing to do with each other. */
    private static final int PART = 1;
    private static final int PLACE = 2;
    private static final int LENGTH = 5;
    private static final int PICK = 6;
    /** How many numbers a draw can give: two of them are needed to choose among many things. */
    private static final double DRAWS = 65536D;

    private final MotionLinesSettings settings;
    private final GeometryPiece piece;
    private final MotionPath path;
    private final Map<String, Float> shown;
    /** By bone, with {@code null} for the ones that do not move enough. */
    private final Map<String, MotionLineWay> ways = new HashMap<>();
    /** The bones of each part, and which one of the same bone it is: what a line chooses it by, whatever else is there. */
    private final int[] names;
    private final float[] sizes;
    /** The same for all: a way by hand. */
    private MotionLineWay byHand;
    private MotionLineSpeed speed;

    /**
     * @param which a number of the piece, so two of them do not have the same lines
     * @param shown as in {@link MotionLines#of}
     */
    static List<MotionLine> trace(MotionLinesSettings settings, GeometryPiece piece, int which, MotionPaths motion, GeometryCarrier carrier, Map<String, Float> shown)
    {
        MotionLineTracer tracer = new MotionLineTracer(settings, piece, motion.get(settings.motion()), shown);

        if (!tracer.moves())
        {
            return List.of();
        }

        float times = settings.maxLength() > 0F && settings.motion().manual() == null ? GeometryCarrier.times(settings.motion(), motion, piece.parts(), carrier) : 1F;

        return tracer.lines(which * 31 + settings.seed(), settings.maxLength() > 0F ? settings.maxLength() * times : Float.MAX_VALUE);
    }

    private MotionLineTracer(MotionLinesSettings settings, GeometryPiece piece, MotionPath path, Map<String, Float> shown)
    {
        List<GeometryPiece.Part> parts = piece.parts();
        Map<String, Integer> known = new HashMap<>();

        this.settings = settings;
        this.piece = piece;
        this.path = path;
        this.shown = shown;
        this.names = new int[parts.size()];
        this.sizes = new float[parts.size()];

        for (int i = 0; i < this.names.length; i++)
        {
            GeometryPiece.Part part = parts.get(i);

            this.names[i] = part.bone().hashCode() * 31 + known.merge(part.bone(), 1, Integer::sum);
            this.sizes[i] = part.size();
        }
    }

    /** Whether there is anything to draw, which is known before any line is made: most of the time there is not. */
    private boolean moves()
    {
        if (this.settings.motion().manual() != null)
        {
            Vector3f behind = this.settings.motion().behind(this.path);

            this.byHand = behind == null ? null : MotionLineWay.of(new MotionCurve(behind), this.settings.length());

            return this.byHand != null;
        }

        if (this.path.end() == 0)
        {
            return false;
        }

        this.speed = new MotionLineSpeed(this.piece, this.path, this.settings.motion().tolerance());

        return this.speed.isAny();
    }

    private MotionLineWay way(String bone)
    {
        if (this.byHand != null)
        {
            return this.byHand;
        }

        if (!this.ways.containsKey(bone))
        {
            this.ways.put(bone, this.wayOf(bone));
        }

        return this.ways.get(bone);
    }

    private MotionLineWay wayOf(String bone)
    {
        if (!(this.speed.factor(bone, 0, this.path.end()) > 0F))
        {
            return null;
        }

        List<GeometryPiece.Part> parts = this.piece.parts().stream().filter((part) -> part.bone().equals(bone)).toList();
        List<PieceMotion.Leg> legs = PieceMotion.legs(this.piece.limb(bone, parts), this.path);

        return legs.isEmpty() ? null : MotionLineWay.of(bone, legs, this.path, this.settings.length(), this.settings.motion().window(), (leg) -> this.speed.factor(bone, leg.from(), leg.to()));
    }

    /** @param longest in blocks */
    private List<MotionLine> lines(int seed, float longest)
    {
        List<MotionLine> lines = new ArrayList<>();
        Vector3f centre = this.piece.centre(new Vector3f());
        Vector3f start = new Vector3f();
        MotionLineExit exit = this.settings.gap() > 0F ? new MotionLineExit(this.piece.parts()) : null;
        float strength = this.settings.strength() * this.piece.weight();

        for (int line = 0; line < this.settings.count(); line++)
        {
            GeometryPiece.Part part = this.partOf(line, seed);
            float seen = part == null ? 0F : this.shown == null ? 1F : this.shown.getOrDefault(part.bone(), 0F);
            MotionLineWay way = seen > 0F ? this.way(part.bone()) : null;

            if (way == null)
            {
                continue;
            }

            Vector3f place = this.placeOf(part, line, seed);

            if (place == null)
            {
                continue;
            }

            PieceMatter matter = part.matter();

            part.matrix().transformPosition(place, start);
            start.sub(centre).mul(this.settings.spread()).add(centre);

            float share = 1F - this.settings.lengthRandom() * MotionHash.at(line, LENGTH, 0, seed);
            MotionLine made = this.line(way, part.bone(), start, exit, longest, share, strength * seen * way.opacity(), matter == null ? null : () -> matter.color(place));

            if (made != null)
            {
                lines.add(made);
            }
        }

        return lines;
    }

    /** @return where a line starts, in the space of the box of the part, or {@code null} when there is nothing in it */
    private Vector3f placeOf(GeometryPiece.Part part, int line, int seed)
    {
        float x = MotionHash.at(line, PLACE, 0, seed);
        float y = MotionHash.at(line, PLACE, 1, seed);
        float z = MotionHash.at(line, PLACE, 2, seed);
        Vector3f place = new Vector3f();

        if (part.matter() == null)
        {
            AABB box = part.box();

            return place.set((float) (box.x + box.w * x), (float) (box.y + box.h * y), (float) (box.z + box.d * z));
        }

        double pick = (Math.floor(MotionHash.at(line, PICK, 0, seed) * (DRAWS - 1D)) + MotionHash.at(line, PICK, 1, seed)) / DRAWS;

        return part.matter().place(part.box(), pick, x, y, z, place) ? place : null;
    }

    /**
     * The part a line starts in, the big ones more often. Each part has a draw of its own, so one that comes or goes (an armor, an item) only takes its lines and
     * leaves the rest where they are.
     */
    private GeometryPiece.Part partOf(int line, int seed)
    {
        GeometryPiece.Part chosen = null;
        double least = Double.MAX_VALUE;

        for (int i = 0; i < this.sizes.length; i++)
        {
            double draw = this.sizes[i] > 0F ? -Math.log(Math.max(1.0E-6D, MotionHash.at(line, PART, this.names[i], seed))) / this.sizes[i] : Double.MAX_VALUE;

            if (draw < least)
            {
                least = draw;
                chosen = this.piece.parts().get(i);
            }
        }

        return chosen;
    }

    private MotionLine line(MotionLineWay way, String bone, Vector3f start, MotionLineExit exit, float longest, float share, float opacity, IntSupplier color)
    {
        Vector3f[] places = way.places(start);
        float[] lengths = new float[places.length];
        Vector3f move = new Vector3f();

        for (int i = 1; i < places.length; i++)
        {
            lengths[i] = lengths[i - 1] + this.path.blocks(move.set(places[i]).sub(places[i - 1]));
        }

        float from = exit == null ? 0F : exit.leaves(places, lengths) + this.settings.gap();
        float room = Math.min(lengths[lengths.length - 1] * Math.min(1F, this.settings.length()) - from, longest);

        return room * share > NOTHING && opacity > 0F ? cut(places, lengths, from, from + room * share, bone, opacity, color) : null;
    }

    /** The part of a way between two lengths of it. */
    private static MotionLine cut(Vector3f[] places, float[] lengths, float from, float to, String bone, float opacity, IntSupplier color)
    {
        List<Vector3f> kept = new ArrayList<>();
        List<Float> along = new ArrayList<>();

        for (int i = 1; i < places.length; i++)
        {
            float before = lengths[i - 1];
            float after = lengths[i];

            /* It stood still there, or it is not a part of the line */
            if (!(after > before) || after <= from || before >= to)
            {
                continue;
            }

            if (kept.isEmpty())
            {
                kept.add(new Vector3f(places[i - 1]).lerp(places[i], Math.max(0F, from - before) / (after - before)));
                along.add(0F);
            }

            float end = Math.min(after, to);

            kept.add(new Vector3f(places[i - 1]).lerp(places[i], (end - before) / (after - before)));
            along.add((end - from) / (to - from));
        }

        if (kept.size() < 2)
        {
            return null;
        }

        float[] points = new float[kept.size() * 3];
        float[] parts = new float[kept.size()];

        for (int i = 0; i < parts.length; i++)
        {
            Vector3f point = kept.get(i);

            if (!point.isFinite())
            {
                return null;
            }

            points[i * 3] = point.x;
            points[i * 3 + 1] = point.y;
            points[i * 3 + 2] = point.z;
            parts[i] = along.get(i);
        }

        return new MotionLine(points, parts, bone, Math.min(1F, opacity), color);
    }
}
