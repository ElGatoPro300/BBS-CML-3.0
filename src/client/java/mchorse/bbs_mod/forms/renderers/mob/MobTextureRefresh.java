package mchorse.bbs_mod.forms.renderers.mob;

import net.minecraft.world.entity.Entity;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.UUID;

/**
 * Makes Entity Texture Features pick the texture of an entity again. It keeps the variant it chose for each UUID and
 * looks at its rules only every few ticks, so an NBT that a track changes would show late. Its caches are reached by
 * reflection (there is no API for this); without the mod, or with a version that holds them otherwise, nothing happens.
 */
public final class MobTextureRefresh
{
    private static final String MANAGER = "traben.entity_texture_features.features.ETFManager";

    private static boolean available = true;
    private static Method getInstance;
    private static Field variators;
    private static Field lastSuffix;
    private static Field lastRule;

    private MobTextureRefresh()
    {}

    public static void refresh(Entity entity)
    {
        if (!available || entity == null)
        {
            return;
        }

        try
        {
            if (getInstance == null)
            {
                lookUp();
            }

            Object manager = getInstance.invoke(null);
            UUID uuid = entity.getUUID();

            forget(lastSuffix.get(manager), uuid);
            forget(lastRule.get(manager), uuid);

            for (Object variator : ((Map<?, ?>) variators.get(manager)).values())
            {
                /* Only the textures that have variants remember one per entity */
                for (Field field : variator.getClass().getDeclaredFields())
                {
                    if (field.getName().equals("entitySuffixMap"))
                    {
                        field.setAccessible(true);
                        forget(field.get(variator), uuid);
                    }
                }
            }
        }
        catch (ReflectiveOperationException | RuntimeException exception)
        {
            available = false;
        }
    }

    private static void lookUp() throws ReflectiveOperationException
    {
        Class<?> type = Class.forName(MANAGER);

        variators = type.getDeclaredField("VARIATOR_MAP");
        variators.setAccessible(true);
        lastSuffix = type.getField("LAST_SUFFIX_OF_ENTITY");
        lastRule = type.getField("LAST_RULE_INDEX_OF_ENTITY");
        getInstance = type.getMethod("getInstance");
    }

    private static void forget(Object cache, UUID uuid) throws ReflectiveOperationException
    {
        cache.getClass().getMethod("remove", Object.class).invoke(cache, uuid);
    }
}
