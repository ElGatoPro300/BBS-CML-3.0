import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ByteArrayType;
import mchorse.bbs_mod.data.types.ByteType;
import mchorse.bbs_mod.data.types.DoubleType;
import mchorse.bbs_mod.data.types.FloatType;
import mchorse.bbs_mod.data.types.IntArrayType;
import mchorse.bbs_mod.data.types.IntType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.LongType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.data.types.ShortArrayType;
import mchorse.bbs_mod.data.types.ShortType;
import mchorse.bbs_mod.data.types.StringType;
import mchorse.bbs_mod.film.capture.nbt.FlatNbt;
import mchorse.bbs_mod.film.capture.nbt.FlatNbtDiff;
import mchorse.bbs_mod.film.capture.nbt.MobTrackValues;
import mchorse.bbs_mod.film.capture.nbt.NbtKeyRules;
import mchorse.bbs_mod.film.capture.nbt.NbtKeyRules.Kind;
import mchorse.bbs_mod.film.capture.nbt.NbtKeyRules.Verdict;
import mchorse.bbs_mod.film.capture.nbt.NbtPaste;
import mchorse.bbs_mod.film.capture.nbt.NbtTrackId;
import mchorse.bbs_mod.film.capture.nbt.NbtValueKind;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Checks the flat NBT, the diff, the value kinds and the key rules of the mob NBT tracks. */
public final class NbtTracksDomainCheck
{
    private static int failures;

    public static void main(String[] args)
    {
        flatten();
        sizeRule();
        roundTrip();
        overlay();
        diff();
        valueKinds();
        rules();
        trackIds();
        trackValues();
        paste();

        if (failures > 0)
        {
            throw new IllegalStateException(failures + " check(s) failed");
        }

        System.out.println("NbtTracksDomainCheck passed");
    }

    private static MapType leaves(int count)
    {
        MapType map = new MapType();

        for (int i = 0; i < count; i++)
        {
            map.putInt("k" + i, i);
        }

        return map;
    }

    private static void flatten()
    {
        MapType root = new MapType();
        MapType data = new MapType();

        data.putString("profession", "minecraft:farmer");
        data.putInt("level", 2);
        root.put("VillagerData", data);
        root.putByte("Sheared", (byte) 1);
        root.putShort("Fire", (short) -1);
        root.putLong("LastRestock", 7L);
        root.putFloat("Health", 20.5F);
        root.putDouble("Scale", 1.5D);
        root.put("UUID", new IntArrayType(new int[] {1, 2, 3, 4}));

        Map<String, BaseType> flat = FlatNbt.flatten(root);

        expect("a small compound becomes one key per value", flat.containsKey("VillagerData/profession") && flat.containsKey("VillagerData/level") && !flat.containsKey("VillagerData"));
        expect("the paths of the keys are sorted", new ArrayList<>(flat.keySet()).equals(sorted(flat.keySet())));
        expect("an array stays one value", flat.get("UUID") instanceof IntArrayType);
        expect("numeric types are kept", flat.get("Sheared") instanceof ByteType && flat.get("Fire") instanceof ShortType && flat.get("LastRestock") instanceof LongType && flat.get("Health") instanceof FloatType && flat.get("Scale") instanceof DoubleType && flat.get("VillagerData/level") instanceof IntType);
        expect("a string is kept", flat.get("VillagerData/profession") instanceof StringType);

        ((IntArrayType) flat.get("UUID")).value[0] = 99;

        expect("the values are copies", ((IntArrayType) root.get("UUID")).value[0] == 1);

        MapType withSlash = new MapType();

        withSlash.putInt("a/b", 1);
        withSlash.putInt("fine", 2);

        Map<String, BaseType> skipped = FlatNbt.flatten(withSlash);

        expect("a top-level key with the separator is left out", skipped.size() == 1 && skipped.containsKey("fine"));
        expect("null gives nothing", FlatNbt.flatten(null).isEmpty());
    }

    private static void sizeRule()
    {
        MapType root = new MapType();

        root.put("Eight", leaves(FlatNbt.LEAF_LIMIT));
        root.put("Nine", leaves(FlatNbt.LEAF_LIMIT + 1));
        root.put("Empty", new MapType());

        MapType withList = new MapType();
        ListType list = new ListType();

        list.add(new IntType(1));
        withList.putInt("a", 1);
        withList.put("list", list);
        root.put("WithList", withList);

        MapType slashInside = new MapType();

        slashInside.putInt("minecraft:home/x", 1);
        root.put("Slash", slashInside);

        MapType nested = new MapType();
        MapType inner = new MapType();

        inner.put("deep", leaves(FlatNbt.LEAF_LIMIT - 1));
        inner.putInt("extra", 1);
        nested.put("inner", inner);
        root.put("Nested", nested);

        Map<String, BaseType> flat = FlatNbt.flatten(root);

        expect("a compound with the limit of values is flattened", flat.containsKey("Eight/k0") && flat.containsKey("Eight/k7") && !flat.containsKey("Eight"));
        expect("a compound with one value more stays whole", flat.get("Nine") instanceof MapType && !flat.containsKey("Nine/k0"));
        expect("an empty compound stays whole", flat.get("Empty") instanceof MapType);
        expect("a compound with a list inside stays whole", flat.get("WithList") instanceof MapType && !flat.containsKey("WithList/a"));
        expect("a compound with a key that has the separator stays whole", flat.get("Slash") instanceof MapType);
        expect("the count goes through nested compounds", flat.containsKey("Nested/inner/deep/k0") && flat.containsKey("Nested/inner/extra"));
        expect("a list is one value", !FlatNbt.isFlattenable(withList) && FlatNbt.isFlattenable(leaves(1)));
    }

    private static void roundTrip()
    {
        MapType root = new MapType();
        MapType data = new MapType();
        ListType items = new ListType();
        MapType item = new MapType();

        data.putString("profession", "minecraft:farmer");
        data.putInt("level", 2);
        root.put("VillagerData", data);
        root.putByte("Sheared", (byte) 0);
        root.put("Big", leaves(12));
        root.put("Empty", new MapType());
        item.putString("id", "minecraft:chest");
        item.putByte("Slot", (byte) 3);
        items.add(item);
        root.put("Items", items);
        root.put("UUID", new IntArrayType(new int[] {5, 6, 7, 8}));

        MapType back = FlatNbt.unflatten(FlatNbt.flatten(root));

        expect("flatten then unflatten gives the same compound", back.equals(root));
        expect("the byte of a flattened key stays a byte", back.get("Sheared") instanceof ByteType && ((MapType) back.get("VillagerData")).get("level") instanceof IntType);
    }

    private static void overlay()
    {
        MapType base = new MapType();
        MapType data = new MapType();

        data.putString("profession", "minecraft:farmer");
        data.putInt("level", 2);
        base.put("VillagerData", data);
        base.putByte("Sheared", (byte) 0);

        Map<String, BaseType> values = new LinkedHashMap<>();

        values.put("VillagerData/level", new IntType(5));
        values.put("Sheared", new ByteType((byte) 1));
        values.put("CustomKey", new FloatType(0.5F));

        MapType result = FlatNbt.overlay(base, values);
        MapType resultData = (MapType) result.get("VillagerData");

        expect("an overlay changes only the keys it names", resultData.getInt("level") == 5 && resultData.getString("profession").equals("minecraft:farmer"));
        expect("an overlay adds a key the base does not have", result.get("CustomKey") instanceof FloatType && result.getByte("Sheared") == 1);
        expect("the base is not changed", ((MapType) base.get("VillagerData")).getInt("level") == 2 && base.getByte("Sheared") == 0 && !base.has("CustomKey"));
        expect("a null base is an empty compound", FlatNbt.overlay(null, values).has("CustomKey") && FlatNbt.overlay(base, null).equals(base));

        Map<String, BaseType> deeper = new LinkedHashMap<>();

        deeper.put("Sheared/inner", new IntType(1));

        expect("a longer path replaces a value that is not a compound", FlatNbt.overlay(base, deeper).get("Sheared") instanceof MapType);
    }

    private static void diff()
    {
        Map<String, BaseType> before = new LinkedHashMap<>();
        Map<String, BaseType> after = new LinkedHashMap<>();

        before.put("Sheared", new ByteType((byte) 0));
        before.put("Age", new IntType(10));
        before.put("Gone", new StringType("x"));
        after.put("Sheared", new ByteType((byte) 1));
        after.put("Age", new IntType(10));
        after.put("New", new IntType(1));

        FlatNbtDiff diff = FlatNbtDiff.compare(before, after);

        expect("the diff has the changed and the new keys", diff.changed().size() == 2 && diff.changed().containsKey("Sheared") && diff.changed().containsKey("New"));
        expect("the diff leaves the equal keys out", !diff.changed().containsKey("Age"));
        expect("the diff has the keys that are gone", diff.removed().size() == 1 && diff.removed().get(0).equals("Gone"));
        expect("equal readings are an empty diff", FlatNbtDiff.compare(before, before).isEmpty());

        Map<String, BaseType> retyped = new LinkedHashMap<>();

        retyped.put("Age", new ByteType((byte) 10));

        Map<String, BaseType> original = new LinkedHashMap<>();

        original.put("Age", new IntType(10));

        expect("another NBT type with the same number is a change", FlatNbtDiff.compare(original, retyped).changed().containsKey("Age"));
        expect("a null reading counts as empty", FlatNbtDiff.compare(null, after).changed().size() == 3 && FlatNbtDiff.compare(before, null).removed().size() == 3 && FlatNbtDiff.compare(null, null).isEmpty());
    }

    private static void valueKinds()
    {
        BaseType[] values = {new ByteType((byte) 3), new ShortType((short) 300), new IntType(70000), new LongType(5000000000L), new FloatType(1.25F), new DoubleType(2.5D), new StringType("hello")};
        NbtValueKind[] kinds = {NbtValueKind.BYTE, NbtValueKind.SHORT, NbtValueKind.INT, NbtValueKind.LONG, NbtValueKind.FLOAT, NbtValueKind.DOUBLE, NbtValueKind.STRING};

        for (int i = 0; i < values.length; i++)
        {
            expect("kind of " + values[i], NbtValueKind.of(values[i]) == kinds[i]);
            expect("round trip of " + values[i], kinds[i].toType(NbtValueKind.toValue(values[i])).equals(values[i]));
        }

        expect("byte, short and int are one Java value", NbtValueKind.toValue(values[0]) instanceof Integer && NbtValueKind.toValue(values[1]) instanceof Integer && NbtValueKind.toValue(values[2]) instanceof Integer);
        expect("the kind decides the NBT type", NbtValueKind.BYTE.toType(1) instanceof ByteType && NbtValueKind.INT.toType(1) instanceof IntType && NbtValueKind.DOUBLE.toType(1) instanceof DoubleType);

        ListType list = new ListType();
        MapType map = new MapType();

        list.add(new IntType(1));
        list.add(new IntType(2));
        map.putString("id", "minecraft:chest");
        map.put("list", list);
        map.put("Array", new IntArrayType(new int[] {1, 2}));

        expect("a compound is complex", NbtValueKind.of(map) == NbtValueKind.COMPLEX && NbtValueKind.of(list) == NbtValueKind.COMPLEX && NbtValueKind.of(new IntArrayType(new int[0])) == NbtValueKind.COMPLEX);
        expect("a complex value is held as a string", NbtValueKind.toValue(map) instanceof String);
        expect("a complex value round trips through the string", NbtValueKind.COMPLEX.toType(NbtValueKind.toValue(map)).equals(map));
        MapType arrays = new MapType();

        arrays.put("ints", new IntArrayType(new int[] {-5, 0, 7}));
        arrays.put("bytes", new ByteArrayType(new byte[] {1, -2}));
        arrays.put("shorts", new ShortArrayType(new short[] {300, -300}));
        arrays.put("empty", new IntArrayType(new int[0]));

        expect("the arrays of a compound round trip through the string", NbtValueKind.COMPLEX.toType(NbtValueKind.toValue(arrays)).equals(arrays));
        expect("an array alone round trips through the string", NbtValueKind.COMPLEX.toType(NbtValueKind.toValue(new IntArrayType(new int[] {1, 2}))).equals(new IntArrayType(new int[] {1, 2})));
        expect("a list of strings that look like an array is still a list", DataToString.fromString("[\"i;1\"]") instanceof ListType);
        expect("nothing and a bad number give nothing", NbtValueKind.INT.toType(null) == null && NbtValueKind.INT.toType("x") == null);
    }

    private static void rules()
    {
        Set<String> defaults = NbtKeyRules.defaultExcluded();

        expect("the default list is a copy", defaults != NbtKeyRules.defaultExcluded() && defaults.contains("Health") && defaults.contains("Brain"));
        expect("the UUID is not excluded by default", !defaults.contains("UUID"));

        for (String key : defaults)
        {
            expect("a default key is neither hard nor an alias: " + key, !NbtKeyRules.isHard(key) && NbtKeyRules.aliasOf("minecraft:sheep", key) == null && NbtKeyRules.aliasOf("minecraft:wolf", key) == null && NbtKeyRules.aliasOf("minecraft:zombie", key) == null);
        }

        expect("the position is hard", kind("minecraft:cow", "Pos", defaults) == Kind.HARD && kind("minecraft:cow", "Pos", Set.of()) == Kind.HARD);
        expect("the equipment is hard", kind("minecraft:zombie", "HandItems", defaults) == Kind.HARD && kind("minecraft:zombie", "ArmorItems", defaults) == Kind.HARD);
        expect("the UUID and the custom name are tracks", kind("minecraft:cow", "UUID", defaults) == Kind.TRACK && kind("minecraft:cow", "CustomName", defaults) == Kind.TRACK);

        expect("sheared, sitting and the baby of a zombie are tracks: their property needs the manual animation", kind("minecraft:sheep", "Sheared", defaults) == Kind.TRACK && kind("minecraft:wolf", "Sitting", defaults) == Kind.TRACK && kind("minecraft:zombie", "IsBaby", defaults) == Kind.TRACK);
        expect("the frozen ticks and the hurt time are properties that the capture does not write yet", NbtKeyRules.classify("minecraft:cow", "TicksFrozen", defaults).property().equals("mob_frozen") && !NbtKeyRules.classify("minecraft:cow", "TicksFrozen", defaults).recordedElsewhere() && NbtKeyRules.aliasOf("minecraft:cow", "HurtTime").equals("mob_hurt"));
        expect("color is the dye of a sheep only", NbtKeyRules.aliasOf("minecraft:sheep", "Color").equals("mob_dye_color") && NbtKeyRules.aliasOf("minecraft:shulker", "Color") == null && NbtKeyRules.aliasOf("minecraft:wolf", "CollarColor").equals("mob_dye_color"));

        Verdict fire = NbtKeyRules.classify("minecraft:cow", "Fire", defaults);

        expect("fire and death time are written by the capture already", fire.kind() == Kind.ALIAS && fire.recordedElsewhere() && NbtKeyRules.classify("minecraft:cow", "DeathTime", defaults).recordedElsewhere());
        expect("a charged creeper is a property and another mob is not", kind("minecraft:creeper", "powered", defaults) == Kind.ALIAS && kind("minecraft:cow", "powered", defaults) == Kind.TRACK);

        expect("a key is excluded by the list and tracked without it", kind("minecraft:cow", "Health", defaults) == Kind.EXCLUDED && kind("minecraft:cow", "Health", Set.of()) == Kind.TRACK);
        expect("flying with an elytra and the bed of a sleeper are tracks", kind("minecraft:villager", "FallFlying", defaults) == Kind.TRACK && kind("minecraft:villager", "SleepingX", defaults) == Kind.TRACK && kind("minecraft:villager", "SleepingZ", defaults) == Kind.TRACK);
                expect("the age is a track: a baby that grows up changes it once", kind("minecraft:cow", "Age", defaults) == Kind.TRACK && kind("minecraft:cow", "ForcedAge", defaults) == Kind.EXCLUDED);
        expect("a key above the path is on the list", kind("minecraft:villager", "Brain/memories", defaults) == Kind.EXCLUDED && NbtKeyRules.isExcluded("a/b/c", Set.of("a/b")) && !NbtKeyRules.isExcluded("a/bc", Set.of("a/b")));
        expect("the user list takes any key", kind("minecraft:cow", "MyKey", Set.of("MyKey")) == Kind.EXCLUDED && kind("minecraft:cow", "MyKey", Set.of()) == Kind.TRACK);
        expect("a null list excludes nothing", !NbtKeyRules.isExcluded("Health", null));
        expect("a typed key is trimmed and a hard or empty one is refused", "Age".equals(NbtKeyRules.listKey("  Age ")) && NbtKeyRules.listKey("   ") == null && NbtKeyRules.listKey(null) == null && NbtKeyRules.listKey("Pos") == null && NbtKeyRules.listKey("ArmorItems/x") == null && "mob_data/HAS_TIER_1_CHEST".equals(NbtKeyRules.listKey("mob_data/HAS_TIER_1_CHEST")));
        expect("the heavy keys are Brain and attributes", NbtKeyRules.isHeavy("Brain") && NbtKeyRules.isHeavy("Brain/memories") && NbtKeyRules.isHeavy("attributes") && !NbtKeyRules.isHeavy("Sheared"));
    }

    private static void trackIds()
    {
        expect("an id has the prefix and the path", NbtTrackId.of("Sheared", NbtValueKind.INT).equals("mob_nbt/Sheared"));
        expect("byte, short and complex are marked", NbtTrackId.of("Sheared", NbtValueKind.BYTE).equals("mob_nbt/Sheared@b") && NbtTrackId.of("a/b", NbtValueKind.SHORT).equals("mob_nbt/a/b@s") && NbtTrackId.of("Items", NbtValueKind.COMPLEX).equals("mob_nbt/Items@c"));
        expect("the other kinds have no mark", NbtTrackId.of("k", NbtValueKind.LONG).equals("mob_nbt/k") && NbtTrackId.of("k", NbtValueKind.STRING).equals("mob_nbt/k") && NbtTrackId.of("k", NbtValueKind.DOUBLE).equals("mob_nbt/k"));
        expect("the path is read back", NbtTrackId.flatKey("mob_nbt/VillagerData/level").equals("VillagerData/level") && NbtTrackId.flatKey("mob_nbt/Sheared@b").equals("Sheared") && NbtTrackId.flatKey("mob_nbt/Items@c").equals("Items"));
        expect("the mark is read back", NbtTrackId.markedKind("mob_nbt/Sheared@b") == NbtValueKind.BYTE && NbtTrackId.markedKind("mob_nbt/x@s") == NbtValueKind.SHORT && NbtTrackId.markedKind("mob_nbt/x@c") == NbtValueKind.COMPLEX && NbtTrackId.markedKind("mob_nbt/x") == null);
        expect("an id with no mark is the prefix and the path", NbtTrackId.of("Sheared").equals("mob_nbt/Sheared") && NbtTrackId.flatKey("mob_nbt/Sheared").equals("Sheared") && NbtTrackId.markedKind("mob_nbt/Sheared") == null);
                expect("a data track has its own prefix", NbtTrackId.ofData("HAS_TIER_1_CHEST").equals("mob_data/HAS_TIER_1_CHEST") && NbtTrackId.isDataTrack("mob_data/X") && !NbtTrackId.isTrack("mob_data/X") && !NbtTrackId.isDataTrack("mob_nbt/X") && !NbtTrackId.isDataTrack("mob_data/"));
        expect("the name of a data track is read back", NbtTrackId.dataName("mob_data/HAS_TIER_1_CHEST").equals("HAS_TIER_1_CHEST") && NbtTrackId.dataName("mob_nbt/x") == null);
        expect("both kinds are tracks that no form property has", NbtTrackId.isAnyTrack("mob_nbt/x") && NbtTrackId.isAnyTrack("mob_data/x") && !NbtTrackId.isAnyTrack("mob_charged") && !NbtTrackId.isAnyTrack(null));
        expect("only ids with the prefix are tracks", NbtTrackId.isTrack("mob_nbt/x") && !NbtTrackId.isTrack("mob_sheared") && !NbtTrackId.isTrack("mob_nbtx") && NbtTrackId.flatKey("mob_sheared") == null);
    }

    private static void trackValues()
    {
        MobTrackValues values = new MobTrackValues();
        int start = values.nbtRevision();

        values.putNbt("Sheared", new ByteType((byte) 1));

        int first = values.nbtRevision();

        values.putNbt("Sheared", new ByteType((byte) 1));

        expect("a value that does not change keeps the revision", first != start && values.nbtRevision() == first);

        values.putNbt("Sheared", new ByteType((byte) 0));

        expect("another value changes it", values.nbtRevision() != first);

        int second = values.nbtRevision();

        values.putNbt("Sheared", new IntType(0));

        expect("another NBT type changes it", values.nbtRevision() != second);

        int third = values.nbtRevision();

        values.removeNbt("Missing");

        expect("removing what is not there keeps it", values.nbtRevision() == third);

        values.removeNbt("Sheared");

        expect("removing a value changes it", values.nbtRevision() != third && values.nbt().isEmpty());

        values.putNbt("Sleeping", new IntType(5));

        int present = values.nbtRevision();

        values.putAbsent("Sleeping");

        expect("a key that goes absent changes the revision and is not a value any more", values.nbtRevision() != present && values.absent().contains("Sleeping") && !values.nbt().containsKey("Sleeping"));

        int absentRevision = values.nbtRevision();

        values.putAbsent("Sleeping");

        expect("saying it absent again keeps the revision", values.nbtRevision() == absentRevision);

        values.putNbt("Sleeping", new IntType(5));

        expect("the key coming back is a value again", values.nbtRevision() != absentRevision && values.absent().isEmpty() && values.nbt().containsKey("Sleeping"));

        values.putAbsent("Gone");
        values.removeNbt("Gone");

        expect("a track that gives nothing is neither present nor absent", !values.absent().contains("Gone"));

        values.removeNbt("Sleeping");

        values.putNbt("a", new IntType(1));
        values.putData("HAS_TIER_1_CHEST", Boolean.TRUE);

        int before = values.nbtRevision();

        values.clear();

        expect("clear empties both and changes the revision", values.nbt().isEmpty() && values.data().isEmpty() && values.nbtRevision() != before);

        int cleared = values.nbtRevision();

        values.clear();

        expect("clearing an empty one keeps the revision", values.nbtRevision() == cleared);
    }

    private static void paste()
    {
        Map<String, BaseType> current = new LinkedHashMap<>();
        Map<String, BaseType> source = new LinkedHashMap<>();

        current.put("Sheared", new ByteType((byte) 0));
        current.put("CustomName", new StringType("a"));
        current.put("Color", new ByteType((byte) 0));
        source.put("Sheared", new ByteType((byte) 1));
        source.put("CustomName", new StringType("a"));
        source.put("Color", new ByteType((byte) 14));
        source.put("Pos", new IntType(1));
        source.put("Health", new FloatType(3F));
        source.put("Fire", new ShortType((short) 5));
        source.put("MyKey", new IntType(3));

        NbtPaste plan = NbtPaste.plan("minecraft:sheep", current, source, NbtKeyRules.defaultExcluded(), false);

        expect("a paste writes the keys that differ, also new ones", plan.tracks().size() == 2 && plan.tracks().containsKey("Sheared") && plan.tracks().containsKey("MyKey"));
        expect("a key of a property goes to it", "mob_dye_color".equals(plan.properties().get("Color")) && !plan.tracks().containsKey("Color"));
        expect("a key with the same value is not written", !plan.tracks().containsKey("CustomName"));
        expect("the hard, the excluded and the ones the capture writes are left (" + plan.left() + ")", plan.left() == 3);

        NbtPaste every = NbtPaste.plan("minecraft:sheep", current, source, NbtKeyRules.defaultExcluded(), true);

        expect("writing every key takes the equal ones too", every.tracks().containsKey("CustomName") && every.tracks().size() == 3);
    }

    private static Kind kind(String mob, String key, Set<String> excluded)
    {
        return NbtKeyRules.classify(mob, key, excluded).kind();
    }

    private static List<String> sorted(Iterable<String> keys)
    {
        List<String> list = new ArrayList<>();

        for (String key : keys)
        {
            list.add(key);
        }

        list.sort(null);

        return list;
    }

    private static void expect(String name, boolean condition)
    {
        if (!condition)
        {
            failures += 1;

            System.err.println("FAILED: " + name);
        }
    }
}
