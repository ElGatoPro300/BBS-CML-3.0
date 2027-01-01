package mchorse.bbs_mod.particles.preset;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The codecs of {@link ParticlePreset}, in the way the game reads and writes its own data: records of named fields, with defaults for the
 * ones that can be left out and a message for each one that is wrong, which says where. Used with any {@code DynamicOps}; the files use
 * the one of Gson. Pure Java (the codec library is not the game).
 */
public final class ParticlePresetCodecs
{
    /** The values of an emitter that may change in time: the ones that are numbers, or switches as 0 and 1. */
    public static final Set<String> TRACKS = Set.of("enabled", "count", "frequency", "chance", "shape", "radius", "area_x", "area_y", "area_z",
        "offset_x", "offset_y", "offset_z", "velocity_x", "velocity_y", "velocity_z", "scatter");

    private static final int MAX_TICK = 1_000_000;
    private static final int MAX_COUNT = 512;
    private static final int MAX_FREQUENCY = 200;
    private static final float MAX_SIZE = 64F;
    private static final float MAX_SCATTER = 4F;
    private static final float MAX_VALUE = 1_000_000F;
    private static final Pattern PARTICLE = Pattern.compile("([a-z0-9_.-]+:)?[a-z0-9_./-]+");

    /** A particle, with the namespace of the game when it has none. */
    private static final Codec<String> PARTICLE_ID = validate(Codec.STRING, (id) ->
        PARTICLE.matcher(id).matches() ? DataResult.success(id) : DataResult.error(() -> "Not the id of a particle: " + id));

    private static final Codec<ParticlePreset.Shape> SHAPE = Codec.STRING.comapFlatMap((id) ->
    {
        for (ParticlePreset.Shape shape : ParticlePreset.Shape.values())
        {
            if (shape.id.equals(id))
            {
                return DataResult.success(shape);
            }
        }

        return DataResult.error(() -> "Not a shape: " + id + " (point, box, sphere, ring or cone)");
    }, (shape) -> shape.id);

    /** Three numbers, as {@code [x, y, z]}. */
    private static final Codec<ParticlePreset.Vec> VEC = Codec.floatRange(-MAX_VALUE, MAX_VALUE).listOf().comapFlatMap((list) ->
        list.size() == 3 ? DataResult.success(new ParticlePreset.Vec(list.get(0), list.get(1), list.get(2))) : DataResult.error(() -> "Expected 3 numbers, got " + list.size()),
        (vec) -> List.of(vec.x(), vec.y(), vec.z()));

    private static final Codec<ParticlePreset.Vec> SIZE = Codec.floatRange(0F, MAX_SIZE).listOf().comapFlatMap((list) ->
        list.size() == 3 ? DataResult.success(new ParticlePreset.Vec(list.get(0), list.get(1), list.get(2))) : DataResult.error(() -> "Expected 3 numbers, got " + list.size()),
        (vec) -> List.of(vec.x(), vec.y(), vec.z()));

    private static final Codec<ParticlePreset.Key> KEY = RecordCodecBuilder.create((instance) -> instance.group(
        Codec.intRange(0, MAX_TICK).fieldOf("tick").forGetter(ParticlePreset.Key::tick),
        Codec.DOUBLE.fieldOf("value").forGetter(ParticlePreset.Key::value)
    ).apply(instance, ParticlePreset.Key::new));

    /** The keys of each track, in the order of their ticks, of a track that an emitter has. */
    private static final Codec<Map<String, List<ParticlePreset.Key>>> TRACK_MAP = Codec.unboundedMap(validate(Codec.STRING, (name) ->
        TRACKS.contains(name) ? DataResult.success(name) : DataResult.error(() -> "Not a value that can change in time: " + name)), validate(KEY.listOf(), (keys) ->
    {
        for (int i = 1; i < keys.size(); i++)
        {
            if (keys.get(i).tick() < keys.get(i - 1).tick())
            {
                return DataResult.error(() -> "The keys are not in the order of their ticks");
            }
        }

        return DataResult.success(keys);
    }));

    public static final Codec<ParticlePreset.Emitter> EMITTER = RecordCodecBuilder.create((instance) -> instance.group(
        PARTICLE_ID.fieldOf("particle").forGetter(ParticlePreset.Emitter::particle),
        optionalField(Codec.STRING, "arguments", "").forGetter(ParticlePreset.Emitter::arguments),
        optionalField(Codec.BOOL, "burst", false).forGetter(ParticlePreset.Emitter::burst),
        optionalField(Codec.intRange(0, MAX_COUNT), "count", 5).forGetter(ParticlePreset.Emitter::count),
        optionalField(Codec.intRange(1, MAX_FREQUENCY), "frequency", 4).forGetter(ParticlePreset.Emitter::frequency),
        optionalField(Codec.floatRange(0F, 1F), "chance", 1F).forGetter(ParticlePreset.Emitter::chance),
        optionalField(Codec.intRange(0, MAX_TICK), "start", 0).forGetter(ParticlePreset.Emitter::start),
        optionalField(Codec.BOOL, "hitbox", false).forGetter(ParticlePreset.Emitter::hitbox),
        optionalField(SHAPE, "shape", ParticlePreset.Shape.BOX).forGetter(ParticlePreset.Emitter::shape),
        optionalField(Codec.floatRange(0F, MAX_SIZE), "radius", 0.5F).forGetter(ParticlePreset.Emitter::radius),
        optionalField(SIZE, "area", new ParticlePreset.Vec(0.5F, 0.5F, 0.5F)).forGetter(ParticlePreset.Emitter::area),
        optionalField(VEC, "offset", ParticlePreset.Vec.ZERO).forGetter(ParticlePreset.Emitter::offset),
        optionalField(VEC, "velocity", ParticlePreset.Vec.ZERO).forGetter(ParticlePreset.Emitter::velocity),
        optionalField(Codec.floatRange(0F, MAX_SCATTER), "scatter", 0F).forGetter(ParticlePreset.Emitter::scatter),
        optionalField(TRACK_MAP, "tracks", Map.of()).forGetter(ParticlePreset.Emitter::tracks)
    ).apply(instance, ParticlePreset.Emitter::new));

    /** The format of a file: a version that is at most the one this reads, which the file is written with. */
    private static final Codec<Integer> FORMAT = validate(Codec.INT, (version) ->
        version >= 1 && version <= ParticlePreset.FORMAT ? DataResult.success(version) : DataResult.error(() -> "Not a format this reads: " + version));

    public static final Codec<ParticlePreset> PRESET = RecordCodecBuilder.create((instance) -> instance.group(
        FORMAT.fieldOf("format").forGetter((preset) -> ParticlePreset.FORMAT),
        optionalField(Codec.STRING, "category", "").forGetter(ParticlePreset::category),
        optionalField(Codec.STRING, "name", "").forGetter(ParticlePreset::name),
        optionalField(Codec.STRING, "translation", "").forGetter(ParticlePreset::translation),
        validate(EMITTER.listOf(), (list) -> list.isEmpty() || list.size() > ParticlePreset.MAX_EMITTERS
            ? DataResult.error(() -> "A preset holds from 1 to " + ParticlePreset.MAX_EMITTERS + " emitters, not " + list.size()) : DataResult.success(list))
            .fieldOf("emitters").forGetter(ParticlePreset::emitters)
    ).apply(instance, (format, category, name, translation, emitters) -> new ParticlePreset(category, name, translation, emitters)));

    private static <T> Codec<T> validate(Codec<T> codec, Function<T, DataResult<T>> checker)
    {
        return codec.flatXmap(checker, checker);
    }

    /** Strict optional field: absent uses the default, while a present invalid value fails instead of falling back. */
    private static <T> MapCodec<T> optionalField(Codec<T> codec, String name, T defaultValue)
    {
        return new MapCodec<>()
        {
            @Override
            public <A> DataResult<T> decode(DynamicOps<A> ops, MapLike<A> input)
            {
                A value = input.get(name);

                return value == null ? DataResult.success(defaultValue) : codec.parse(ops, value);
            }

            @Override
            public <A> RecordBuilder<A> encode(T input, DynamicOps<A> ops, RecordBuilder<A> prefix)
            {
                return Objects.equals(input, defaultValue) ? prefix : prefix.add(name, codec.encodeStart(ops, input));
            }

            @Override
            public <A> Stream<A> keys(DynamicOps<A> ops)
            {
                return Stream.of(ops.createString(name));
            }
        };
    }

    private ParticlePresetCodecs()
    {}
}
