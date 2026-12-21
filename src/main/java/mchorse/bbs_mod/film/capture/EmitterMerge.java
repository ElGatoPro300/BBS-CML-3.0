package mchorse.bbs_mod.film.capture;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * The test and the join of two emitters of a Particle group that already exists (EM0): A is the first part of a trail and B the rest of it,
 * each with a stretch of ticks the author chose. It looks only at keys, never at packets, and it refuses when keys would be ambiguous. Pure Java.
 *
 * <p>The tracks other than {@code enabled} must not interleave: every key of A lies at or before every key of B, and at the same tick only
 * when the two keys are equal (one is then kept). A hole between them, of any size, is fine as long as it holds no key. {@code enabled} is
 * left out of that test: in a cut trail one goes off where the other comes on, so its off key at the end of A and its on key at the start of B
 * are dropped when they are within {@link #RELAY_GAP} ticks, and the merged emitter stays on; further apart they are kept, so the hole stays off. Keys outside a stretch are never lost: if there are some, the merge is refused. Whether the
 * two emitters are of the same particle kind is for whoever asks, since the fixed values are not tracks.</p>
 */
public final class EmitterMerge
{
    /** The id of the track that tells whether an emitter gives particles off. */
    public static final String ENABLED = "enabled";
    /** The most ticks between the off key that ends A and the on key that starts B for the two to be one relay, and so to be dropped. */
    public static final float RELAY_GAP = 1F;

    private EmitterMerge()
    {}

    /** Why a merge was refused. */
    public enum Reason
    {
        NONE,
        /** The stretches are the wrong way round, or B starts before A ends. */
        OVERLAP,
        /** The stretches overlap and both emitters are on in the overlap: two sources, not a cut trail. */
        BOTH_ON,
        /** A track has keys of A after a key of B. */
        INTERLEAVED,
        /** Two keys at the same tick that are not equal. */
        DIFFERENT_AT_JOINT,
        /** A key lies outside the stretch of its emitter, so the merge would delete it. */
        TRIMMED_KEYS,
        /** An emitter with no keys in a track would take a value that its own base value does not give. */
        BASE_DIFFERS
    }

    /**
     * One key of a track.
     *
     * @param tick the tick of the key
     * @param source what the caller gets back for this key (the keyframe itself)
     * @param value the value only, to compare with a base value
     * @param signature the value and all that shapes the curve (interpolation, handles), so two keys with the same signature are one
     */
    public record Key(float tick, Object source, Object value, Object signature)
    {}

    /**
     * One emitter, as its tracks.
     *
     * @param tracks the keys of each track by track id, in the order of the ticks
     * @param bases the value an emitter has in each track where it has no keys
     * @param defaultOn whether the emitter is on where the {@code enabled} track has no key before
     */
    public record Emitter(Map<String, List<Key>> tracks, Map<String, Object> bases, boolean defaultOn)
    {}

    /**
     * The answer.
     *
     * @param reason {@link Reason#NONE} when the merge can be done
     * @param track the track that made it fail, or an empty text
     * @param tick the tick of that failure, or -1
     * @param merged for each track, the keys of the merged emitter in the order of the ticks; empty when refused
     * @param equal how many pairs of equal keys were taken as one
     */
    public record Verdict(Reason reason, String track, float tick, Map<String, List<Key>> merged, int equal)
    {
        public boolean ok()
        {
            return this.reason == Reason.NONE;
        }
    }

    /**
     * @param a the first emitter, and the stretch {@code [aFrom, aTo]} of it that stays
     * @param b the second emitter, and the stretch {@code [bFrom, bTo]} of it that stays
     */
    public static Verdict test(Emitter a, float aFrom, float aTo, Emitter b, float bFrom, float bTo)
    {
        if (aFrom > aTo || bFrom > bTo)
        {
            return refuse(Reason.OVERLAP, "", aFrom);
        }

        Verdict trimmed = trimmed(a, aFrom, aTo, b, bFrom, bTo);

        if (trimmed != null)
        {
            return trimmed;
        }

        if (aTo > bFrom)
        {
            boolean both = bothOn(a, aFrom, aTo, b, bFrom, bTo);

            return refuse(both ? Reason.BOTH_ON : Reason.OVERLAP, ENABLED, bFrom);
        }

        /* A that is still on where B starts is a second source, whatever the stretches say */
        if (on(a, bFrom) && on(b, bFrom))
        {
            return refuse(Reason.BOTH_ON, ENABLED, bFrom);
        }

        Set<String> ids = new LinkedHashSet<>(a.tracks.keySet());

        ids.addAll(b.tracks.keySet());

        Map<String, List<Key>> merged = new LinkedHashMap<>();
        int[] equal = {0};

        for (String id : ids)
        {
            List<Key> list = new ArrayList<>();
            Verdict failed = id.equals(ENABLED) ? joinEnabled(a, b, list) : joinTrack(id, a, b, list, equal);

            if (failed != null)
            {
                return failed;
            }

            merged.put(id, list);
        }

        return new Verdict(Reason.NONE, "", -1F, merged, equal[0]);
    }

    private static Verdict refuse(Reason reason, String track, float tick)
    {
        return new Verdict(reason, track, tick, Map.of(), 0);
    }

    /** The keys outside the stretches: refused, since the merge would delete them. */
    private static Verdict trimmed(Emitter a, float aFrom, float aTo, Emitter b, float bFrom, float bTo)
    {
        Verdict out = outside(a, aFrom, aTo);

        return out != null ? out : outside(b, bFrom, bTo);
    }

    private static Verdict outside(Emitter emitter, float from, float to)
    {
        for (Map.Entry<String, List<Key>> entry : emitter.tracks.entrySet())
        {
            for (Key key : entry.getValue())
            {
                if (key.tick < from || key.tick > to)
                {
                    return refuse(Reason.TRIMMED_KEYS, entry.getKey(), key.tick);
                }
            }
        }

        return null;
    }

    /** Whether both are on somewhere in the ticks where the stretches overlap. */
    private static boolean bothOn(Emitter a, float aFrom, float aTo, Emitter b, float bFrom, float bTo)
    {
        float from = Math.max(aFrom, bFrom);
        float to = Math.min(aTo, bTo);
        Set<Float> points = new LinkedHashSet<>();

        points.add(from);

        for (Emitter emitter : new Emitter[] {a, b})
        {
            for (Key key : emitter.tracks.getOrDefault(ENABLED, List.of()))
            {
                if (key.tick > from && key.tick <= to)
                {
                    points.add(key.tick);
                }
            }
        }

        for (float tick : points)
        {
            if (on(a, tick) && on(b, tick))
            {
                return true;
            }
        }

        return false;
    }

    /** The state of {@code enabled} at a tick: the last key at or before it, or the default before the first one. */
    private static boolean on(Emitter emitter, float tick)
    {
        boolean state = emitter.defaultOn;

        for (Key key : emitter.tracks.getOrDefault(ENABLED, List.of()))
        {
            if (key.tick > tick)
            {
                break;
            }

            state = Boolean.TRUE.equals(key.value);
        }

        return state;
    }

    /** Joins a track that is not {@code enabled}. */
    private static Verdict joinTrack(String id, Emitter a, Emitter b, List<Key> out, int[] equal)
    {
        List<Key> ka = a.tracks.getOrDefault(id, List.of());
        List<Key> kb = b.tracks.getOrDefault(id, List.of());

        if (!ka.isEmpty() && !kb.isEmpty())
        {
            Key lastA = ka.get(ka.size() - 1);
            Key firstB = kb.get(0);

            if (lastA.tick > firstB.tick)
            {
                return refuse(Reason.INTERLEAVED, id, firstB.tick);
            }

            out.addAll(ka);

            if (lastA.tick == firstB.tick)
            {
                if (!Objects.equals(lastA.signature, firstB.signature))
                {
                    return refuse(Reason.DIFFERENT_AT_JOINT, id, lastA.tick);
                }

                equal[0]++;
                out.addAll(kb.subList(1, kb.size()));
            }
            else
            {
                out.addAll(kb);
            }

            return null;
        }

        if (ka.isEmpty() && kb.isEmpty())
        {
            /* No keys at all: what the merged emitter holds is the value of A, so B must hold the same or its value is lost */
            Object baseA = a.bases.get(id);
            Object baseB = b.bases.get(id);

            return baseA != null && baseB != null && !baseA.equals(baseB) ? refuse(Reason.BASE_DIFFERS, id, -1F) : null;
        }

        /* One side has keys: the other would hold the nearest key of it, so its own base value has to be that one */
        boolean keyedA = !ka.isEmpty();
        List<Key> keys = keyedA ? ka : kb;
        Emitter bare = keyedA ? b : a;
        Object edge = (keyedA ? keys.get(keys.size() - 1) : keys.get(0)).value;
        Object base = bare.bases.get(id);

        if (base != null && !Objects.equals(base, edge))
        {
            return refuse(Reason.BASE_DIFFERS, id, -1F);
        }

        out.addAll(keys);

        return null;
    }

    /** Joins {@code enabled}: the off key that ends A and the on key that starts B are dropped, so the merged emitter does not flicker. */
    private static Verdict joinEnabled(Emitter a, Emitter b, List<Key> out)
    {
        List<Key> ka = new ArrayList<>(a.tracks.getOrDefault(ENABLED, List.of()));
        List<Key> kb = new ArrayList<>(b.tracks.getOrDefault(ENABLED, List.of()));

        if (!ka.isEmpty() && !kb.isEmpty() && Boolean.FALSE.equals(ka.get(ka.size() - 1).value) && Boolean.TRUE.equals(kb.get(0).value)
            && kb.get(0).tick - ka.get(ka.size() - 1).tick <= RELAY_GAP)
        {
            ka.remove(ka.size() - 1);
            kb.remove(0);
        }

        out.addAll(ka);
        out.addAll(kb);

        return null;
    }
}
