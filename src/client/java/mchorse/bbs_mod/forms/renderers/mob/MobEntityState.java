package mchorse.bbs_mod.forms.renderers.mob;

import net.minecraft.world.entity.Entity;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Carries over what the mods that animate a model keep in an entity when the form makes its entity again, so the
 * animation goes on instead of starting from its first frame. The game state that the form copies every frame
 * ({@link MobMotionSync}) is not here. Each carrier looks for its own methods by reflection and does nothing when the
 * mod is not there, so the repository depends on none of them.
 *
 * <p>Entity Model Features keeps the {@code var.*} and {@code varb.*} variables of the animations of a model (the
 * smoothing and the accumulated phases that Fresh Animations uses) in a map of the entity.</p>
 */
public final class MobEntityState
{
    private static final String EMF_VARIABLES = "emf$getVariableMap";
    private static final Map<Class<?>, Optional<Method>> EMF_METHODS = new HashMap<>();

    private MobEntityState()
    {}

    /** Copies the state of {@code old} into {@code next}; only between entities of the same type, and never fails. */
    public static void carry(Entity old, Entity next)
    {
        if (old == null || next == null || old == next || old.getType() != next.getType())
        {
            return;
        }

        carryEmfVariables(old, next);
    }

    private static void carryEmfVariables(Entity old, Entity next)
    {
        try
        {
            Method method = EMF_METHODS.computeIfAbsent(old.getClass(), MobEntityState::findEmfMethod).orElse(null);

            if (method == null)
            {
                return;
            }

            Object from = method.invoke(old);
            Object to = method.invoke(next);

            if (from instanceof Map<?, ?> source && to instanceof Map<?, ?> target && source != target)
            {
                putAll(source, target);
            }
        }
        catch (ReflectiveOperationException | RuntimeException exception)
        {}
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void putAll(Map<?, ?> source, Map<?, ?> target)
    {
        ((Map) target).putAll(source);
    }

    private static Optional<Method> findEmfMethod(Class<?> type)
    {
        try
        {
            return Optional.of(type.getMethod(EMF_VARIABLES));
        }
        catch (NoSuchMethodException | RuntimeException exception)
        {
            return Optional.empty();
        }
    }
}
