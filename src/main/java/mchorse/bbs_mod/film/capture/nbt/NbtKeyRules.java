package mchorse.bbs_mod.film.capture.nbt;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * What the capture does with each key of the NBT of a mob, by the names the game uses in 1.21.1:
 * keys that never become tracks ({@link Kind#HARD}), keys that already are a {@code mob_*} property of the
 * mob form ({@link Kind#ALIAS}), keys left out of the tracks by the list the user can edit
 * ({@link Kind#EXCLUDED}) and the rest ({@link Kind#TRACK}).
 *
 * <p>Only the tracks follow these rules. The base look of the form ({@code mobNbt}) is made by
 * {@code EntityFormCapture}, which keeps keys such as {@code Age} that a baby needs to look like one.</p>
 */
public final class NbtKeyRules
{
    /** Never tracks, never editable: where the mob is, what carries it, and the equipment, which has its own tracks. */
    private static final Set<String> HARD = Set.of(
        "id", "Pos", "Motion", "Rotation", "Passengers",
        "ArmorItems", "HandItems", "body_armor_item", "SaddleItem"
    );

    /**
     * Left out of the tracks unless the user takes them off the list: counters, bookkeeping and trades. {@code Age} is
     * not here: in the client the age of an animal is only -1 (a baby) or 1 (an adult), so it changes once, when the
     * baby grows up, and that is what the form has to show.
     */
    private static final List<String> DEFAULT_EXCLUDED = List.of(
        "Health", "HurtByTimestamp", "AbsorptionAmount", "FallDistance", "Air", "OnGround", "PortalCooldown",
        "Invulnerable", "attributes", "active_effects", "Brain",
        "ForcedAge", "InLove", "LoveCause", "Temper", "Owner", "Bred", "Items",
        "DeathLootTable", "DeathLootTableSeed", "PersistenceRequired", "CanPickUpLoot",
        "ArmorDropChances", "HandDropChances", "body_armor_drop_chance",
        "InWaterTime", "DrownedConversionTime",
        "FoodLevel", "Gossips", "Xp", "LastRestock", "LastGossipDecay", "RestocksToday", "Offers",
        "AssignProfessionWhenSpawned"
    );

    /** Keys that can be very large or carry a real meaning, so the list editor warns about them. */
    private static final Set<String> HEAVY = Set.of("Brain", "attributes", "Offers", "Gossips");

    /**
     * The keys that a {@code mob_*} property of the mob form covers and that play without the manual animation of the
     * form. {@code Sheared}, {@code Sitting} and {@code IsBaby} are not here: their properties only play when
     * {@code mob_animation_enabled} is on, which also takes over the walk of the mob, so those keys are ordinary tracks.
     */
    private static final List<Alias> ALIASES = List.of(
        new Alias("Color", "mob_dye_color", Set.of("minecraft:sheep"), false),
        new Alias("CollarColor", "mob_dye_color", Set.of("minecraft:wolf", "minecraft:cat"), false),
        new Alias("powered", "mob_charged", Set.of("minecraft:creeper"), false),
        new Alias("Fire", "mob_on_fire", Set.of(), true),
        new Alias("TicksFrozen", "mob_frozen", Set.of(), false),
        new Alias("HurtTime", "mob_hurt", Set.of(), false),
        new Alias("DeathTime", "mob_death_time", Set.of(), true)
    );

    public enum Kind
    {
        HARD, ALIAS, EXCLUDED, TRACK
    }

    /**
     * The decision for one key.
     *
     * @param property          for an alias, the {@code mob_*} property that covers the key; otherwise empty
     * @param recordedElsewhere for an alias, whether the capture already writes that property from the entity
     *                          (fire, death time), so the key must not be written a second time
     */
    public record Verdict(Kind kind, String property, boolean recordedElsewhere)
    {
        static Verdict of(Kind kind)
        {
            return new Verdict(kind, "", false);
        }
    }

    /** A key that is covered by a {@code mob_*} property; {@code mobs} is empty for every mob. */
    private record Alias(String key, String property, Set<String> mobs, boolean recorded)
    {
        boolean covers(String mobId)
        {
            return this.mobs.isEmpty() || this.mobs.contains(mobId);
        }
    }

    private NbtKeyRules()
    {}

    /** A copy of the keys that are left out of the tracks by default, in a stable order. */
    public static Set<String> defaultExcluded()
    {
        return new LinkedHashSet<>(DEFAULT_EXCLUDED);
    }

    /** Whether the key is one that can never be a track (and cannot be taken off a list). */
    public static boolean isHard(String key)
    {
        return HARD.contains(topKey(key));
    }

    /** Whether the key is large or meaningful enough for the list editor to show a warning. */
    public static boolean isHeavy(String key)
    {
        return HEAVY.contains(topKey(key));
    }

    /**
     * What a user typed as a key of an excluded list, without the spaces around it, or {@code null} when it cannot be on one:
     * it is empty, or it is one of the keys that are never tracks anyway.
     */
    public static String listKey(String typed)
    {
        String key = typed == null ? "" : typed.trim();

        return key.isEmpty() || isHard(key) ? null : key;
    }

    /** The {@code mob_*} property that covers the top-level key for that mob, or {@code null}. */
    public static String aliasOf(String mobId, String key)
    {
        Alias alias = findAlias(mobId, key);

        return alias == null ? null : alias.property();
    }

    /**
     * Whether the flat key is on the list: the list has the key or any key above it, so excluding
     * {@code Brain} also leaves out {@code Brain/memories}.
     */
    public static boolean isExcluded(String flatKey, Set<String> excluded)
    {
        if (excluded == null || excluded.isEmpty())
        {
            return false;
        }

        String path = flatKey;

        while (true)
        {
            if (excluded.contains(path))
            {
                return true;
            }

            int slash = path.lastIndexOf(FlatNbt.SEPARATOR);

            if (slash < 0)
            {
                return false;
            }

            path = path.substring(0, slash);
        }
    }

    /**
     * What to do with a flat key of a mob.
     *
     * @param mobId    the id of the type of the mob, for the keys that only some mobs cover
     * @param excluded the keys the user left out of the tracks (the list of the replay or of the take)
     */
    public static Verdict classify(String mobId, String flatKey, Set<String> excluded)
    {
        if (HARD.contains(topKey(flatKey)))
        {
            return Verdict.of(Kind.HARD);
        }

        Alias alias = findAlias(mobId, flatKey);

        if (alias != null)
        {
            return new Verdict(Kind.ALIAS, alias.property(), alias.recorded());
        }

        return Verdict.of(isExcluded(flatKey, excluded) ? Kind.EXCLUDED : Kind.TRACK);
    }

    private static Alias findAlias(String mobId, String key)
    {
        for (Alias alias : ALIASES)
        {
            if (alias.key().equals(key) && alias.covers(mobId))
            {
                return alias;
            }
        }

        return null;
    }

    private static String topKey(String key)
    {
        int slash = key.indexOf(FlatNbt.SEPARATOR);

        return slash < 0 ? key : key.substring(0, slash);
    }
}
