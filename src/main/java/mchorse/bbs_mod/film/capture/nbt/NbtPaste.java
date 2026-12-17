package mchorse.bbs_mod.film.capture.nbt;

import mchorse.bbs_mod.data.types.BaseType;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * What turning an NBT listing into keyframes writes: the keys that become tracks, the keys that a {@code mob_*} property
 * covers (with that property), and how many keys were left out (never tracks, excluded, or written by the capture from the
 * entity). Both NBT are flat.
 *
 * @param tracks     the keys to write in their own tracks
 * @param properties the keys that a property covers, by key, with the property
 * @param left       how many keys of the listing are not written
 */
public record NbtPaste(Map<String, BaseType> tracks, Map<String, String> properties, int left)
{
    /**
     * @param current  what the mob has at the tick
     * @param source   the listing
     * @param everyKey whether every key is written, also the ones the mob already has with that value
     */
    public static NbtPaste plan(String mobId, Map<String, BaseType> current, Map<String, BaseType> source, Set<String> excluded, boolean everyKey)
    {
        Map<String, BaseType> tracks = new LinkedHashMap<>();
        Map<String, String> properties = new LinkedHashMap<>();
        int left = 0;

        for (Map.Entry<String, BaseType> entry : source.entrySet())
        {
            NbtKeyRules.Verdict verdict = NbtKeyRules.classify(mobId, entry.getKey(), excluded);

            if (verdict.kind() == NbtKeyRules.Kind.HARD || verdict.kind() == NbtKeyRules.Kind.EXCLUDED || verdict.recordedElsewhere())
            {
                left += 1;

                continue;
            }

            BaseType before = current.get(entry.getKey());

            if (!everyKey && before != null && before.equals(entry.getValue()))
            {
                continue;
            }

            if (verdict.kind() == NbtKeyRules.Kind.ALIAS)
            {
                properties.put(entry.getKey(), verdict.property());
            }
            else
            {
                tracks.put(entry.getKey(), entry.getValue());
            }
        }

        return new NbtPaste(tracks, properties, left);
    }
}
