package mchorse.bbs_mod.modifiers.motion;

import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;

import java.util.ArrayList;
import java.util.List;

/**
 * Since when something moves enough, and how far it came since then. A change of direction, or a short stop, does not start it again: only a rest does. It is
 * read from the way and never counted, so a frame is the same however it was reached. Zero-UI.
 */
public final class MotionSpells
{
    /** Ticks: a stop shorter than the first one is not a rest, and one longer than the second one is a whole one. */
    private static final float SHORT = 1F;
    private static final float WHOLE = 3F;

    /** A time it moved without a stop. */
    private static final class Spell
    {
        /** How long it stood still between this one and the one after it. */
        private final float rest;
        /** How long it is, and how far it went in the window, in blocks. */
        private float ticks;
        private float seen;

        private Spell(float rest)
        {
            this.rest = rest;
        }
    }

    private final MotionPath path;
    private final float window;
    /** From the last one back. */
    private final List<Spell> spells = new ArrayList<>();
    /** The spell each step is in, or the one after it for a step it stood still in. */
    private final int[] indices;
    /** How long ago the motion of each step ended and started: one it starts in is still for the rest of it. */
    private final float[] ended;
    private final float[] started;

    private static float memory(float rest)
    {
        return 1F - MotionTolerance.smooth((rest - SHORT) / (WHOLE - SHORT));
    }

    /**
     * @param path   the way, further back than the window
     * @param pace   how fast the parts go on it
     * @param window how far back what follows it looks, in ticks
     */
    public MotionSpells(MotionPath path, MotionPace pace, List<GeometryPiece.Part> parts, float window)
    {
        this.path = path;
        this.window = window;
        this.indices = new int[path.end() + 1];
        this.ended = new float[path.end() + 1];
        this.started = new float[path.end() + 1];

        float[] shares = shares(path, pace, parts);
        float rest = 0F;
        Spell spell = null;

        for (int step = 1; step < shares.length; step++)
        {
            float time = path.age(step) - path.age(step - 1);
            float share = shares[step];
            boolean ends = share < 1F && shares[step - 1] > 0F && step > 1;

            rest += ends ? 0F : time * (1F - share);

            if (share > 0F && !ends && (spell == null || rest > 0F))
            {
                /* It may have stopped just now: that is no rest before anything */
                spell = new Spell(spell == null ? 0F : rest);
                rest = 0F;
                this.spells.add(spell);
            }

            this.ended[step] = ends ? path.age(step - 1) : path.age(step) - time * share;
            this.started[step] = this.ended[step] + time * share;

            if (share > 0F)
            {
                spell.ticks += time * share;
                spell.seen += pace.speed(parts, step) / share * Math.max(0F, Math.min(this.started[step], window) - this.ended[step]);
            }

            rest += ends ? time * (1F - share) : 0F;
            this.indices[step] = Math.max(0, this.spells.size() - 1);
        }
    }

    /** How much of each step it moved, 0 to 1. The one where it starts is slower than the next one by as much as it stood still in it. */
    private static float[] shares(MotionPath path, MotionPace pace, List<GeometryPiece.Part> parts)
    {
        float[] shares = new float[path.end() + 1];
        boolean[] moves = new boolean[shares.length + 1];

        for (int step = 1; step < shares.length; step++)
        {
            moves[step] = pace.factor(parts, step - 1, step) > 0F;
        }

        for (int step = 1; step < shares.length; step++)
        {
            boolean inside = moves[step] && (step == 1 || moves[step - 1]) && (step == shares.length - 1 || moves[step + 1]);
            float speed = pace.speed(parts, step);
            float next = Math.max(moves[step - 1] ? pace.speed(parts, step - 1) : 0F, moves[step + 1] ? pace.speed(parts, step + 1) : 0F);

            if (inside)
            {
                shares[step] = 1F;
            }
            else if (moves[step] || next > 0F)
            {
                shares[step] = next > speed ? speed / next : 1F;
            }
        }

        return shares;
    }

    /** @return how much of what follows the motion in the window is there, 0 to 1: each spell of it brings its own */
    public float grown(MotionEntry entry)
    {
        float moving = 0F;
        float all = 0F;
        float grown = 0F;

        for (int i = this.spells.size() - 1; i >= 0; i--)
        {
            Spell spell = this.spells.get(i);

            moving += spell.ticks;
            grown += entry.share(moving) * spell.seen;
            all += spell.seen;
            moving = (moving + spell.rest) * memory(spell.rest);
        }

        return all > 0F ? grown / all : 0F;
    }

    /**
     * How far it came before the window, in blocks, up to where that motion started or to the last sharp change of direction.
     *
     * @param legs what the piece did on this way
     */
    public float before(List<PieceMotion.Leg> legs)
    {
        float blocks = 0F;

        for (PieceMotion.Leg leg : legs)
        {
            if (this.path.age(leg.from()) > this.window || this.path.age(leg.to()) <= this.window)
            {
                continue;
            }

            float[] clock = leg.motion().clock();
            float memory = 1F;

            for (int step = leg.from() + 1; step <= leg.to(); step++)
            {
                float time = this.started[step] - this.ended[step];
                float outside = this.started[step] - Math.max(this.ended[step], this.window);

                if (!(this.path.age(step) > this.window))
                {
                    continue;
                }

                for (int i = this.indices[step - 1] + 1; i <= this.indices[step]; i++)
                {
                    memory *= memory(this.spells.get(i).rest);
                }

                int at = step - leg.from();

                if (time > 0F && outside > 0F)
                {
                    blocks += (clock[at] - clock[at - 1]) * leg.motion().longest() * memory * outside / time;
                }
            }
        }

        return blocks;
    }
}
