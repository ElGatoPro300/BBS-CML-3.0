package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.platform.MobData;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * The entries of the data tracker that the capture records as data tracks: the ones that the class of a mob
 * declares itself (a mob of a mod), of a type that has keyframes. The name of a track is the name of the field that
 * holds the entry, which a class of a mod keeps in the running game; the entries of the game itself are not here, as
 * their names are not kept and the NBT of the mob already says what they hold.
 */
public final class MobDataEntries
{
    private static final Map<Class<?>, List<Entry>> CACHE = new HashMap<>();

    /** The kind of value of an entry; a byte is held as an integer. */
    public enum Kind
    {
        BOOLEAN, BYTE, INT, LONG, FLOAT, STRING, ITEM
    }

    /** An entry of the tracker with the name of its track. */
    public record Entry(EntityDataAccessor<?> data, String name, Kind kind)
    {
        /** The value of the entry in the tracker as a keyframe holds it, or {@code null} when the tracker has none. */
        public Object read(SynchedEntityData tracker)
        {
            try
            {
                Object raw = tracker.get(this.data);

                if (this.kind == Kind.BYTE)
                {
                    return ((Number) raw).intValue();
                }

                return this.kind == Kind.ITEM ? ((ItemStack) raw).copy() : raw;
            }
            catch (RuntimeException exception)
            {
                return null;
            }
        }

        /** Sets the entry of the tracker to the value of a track, as the type of the entry holds it. */
        @SuppressWarnings({"rawtypes", "unchecked"})
        public void write(SynchedEntityData tracker, Object value)
        {
            try
            {
                Object converted;

                switch (this.kind)
                {
                    case BYTE:
                        converted = ((Number) value).byteValue();
                        break;
                    case INT:
                        converted = ((Number) value).intValue();
                        break;
                    case LONG:
                        converted = ((Number) value).longValue();
                        break;
                    case FLOAT:
                        converted = ((Number) value).floatValue();
                        break;
                    case ITEM:
                        converted = ((ItemStack) value).copy();
                        break;
                    case STRING:
                        converted = value.toString();
                        break;
                    default:
                        converted = value;
                }

                tracker.set((EntityDataAccessor) this.data, converted);
            }
            catch (RuntimeException exception)
            {}
        }

        public IKeyframeFactory<?> factory()
        {
            switch (this.kind)
            {
                case BOOLEAN:
                    return KeyframeFactories.BOOLEAN;
                case BYTE:
                case INT:
                    return KeyframeFactories.INTEGER;
                case LONG:
                    return KeyframeFactories.LONG;
                case FLOAT:
                    return KeyframeFactories.FLOAT;
                case ITEM:
                    return KeyframeFactories.ITEM_STACK;
                default:
                    return KeyframeFactories.STRING;
            }
        }
    }

    private MobDataEntries()
    {}

    /** The entries to record of the mob, in the order of its classes; empty for a mob of the game. */
    public static List<Entry> of(Entity entity)
    {
        return CACHE.computeIfAbsent(entity.getClass(), MobDataEntries::discover);
    }

    /** Whether two values of a track are the same value. */
    public static boolean same(Object a, Object b)
    {
        if (a instanceof ItemStack first && b instanceof ItemStack second)
        {
            return ItemStack.matches(first, second);
        }

        return Objects.equals(a, b);
    }

    private static List<Entry> discover(Class<?> type)
    {
        List<Entry> entries = new ArrayList<>();
        Set<String> names = new HashSet<>();

        for (Class<?> current = type; current != null && !current.getName().startsWith("net.minecraft."); current = current.getSuperclass())
        {
            for (Field field : current.getDeclaredFields())
            {
                Entry entry = entryOf(field, names);

                if (entry != null)
                {
                    entries.add(entry);
                }
            }
        }

        return entries;
    }

    private static Entry entryOf(Field field, Set<String> names)
    {
        if (!Modifier.isStatic(field.getModifiers()) || !EntityDataAccessor.class.isAssignableFrom(field.getType()))
        {
            return null;
        }

        try
        {
            field.setAccessible(true);

            EntityDataAccessor<?> data = (EntityDataAccessor<?>) field.get(null);
            Kind kind = data == null ? null : kindOf(MobData.serializer(data));

            if (kind == null)
            {
                return null;
            }

            String name = field.getName();

            /* Two classes of a chain can have a field of the same name */
            if (!names.add(name))
            {
                name = name + "_" + MobData.id(data);
                names.add(name);
            }

            return new Entry(data, name, kind);
        }
        catch (ReflectiveOperationException | RuntimeException | LinkageError exception)
        {
            return null;
        }
    }

    private static Kind kindOf(EntityDataSerializer<?> handler)
    {
        if (handler == EntityDataSerializers.BOOLEAN)
        {
            return Kind.BOOLEAN;
        }
        else if (handler == EntityDataSerializers.BYTE)
        {
            return Kind.BYTE;
        }
        else if (handler == EntityDataSerializers.INT)
        {
            return Kind.INT;
        }
        else if (handler == EntityDataSerializers.LONG)
        {
            return Kind.LONG;
        }
        else if (handler == EntityDataSerializers.FLOAT)
        {
            return Kind.FLOAT;
        }
        else if (handler == EntityDataSerializers.STRING)
        {
            return Kind.STRING;
        }
        else if (handler == EntityDataSerializers.ITEM_STACK)
        {
            return Kind.ITEM;
        }

        return null;
    }
}
