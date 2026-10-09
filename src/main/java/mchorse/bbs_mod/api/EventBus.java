package mchorse.bbs_mod.api;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/** Deterministic addon event dispatch with snapshot semantics and identity-based registration. */
public class EventBus
{
    private static final Logger LOGGER = LoggerFactory.getLogger(EventBus.class);

    private final Map<Class<?>, CopyOnWriteArrayList<Subscription>> subscribers = new ConcurrentHashMap<>();
    private final Set<Object> registered = Collections.newSetFromMap(new IdentityHashMap<>());
    private final AddonCatalog addons = new AddonCatalog();

    public AddonCatalog getAddons()
    {
        return this.addons;
    }

    /** Registers once by identity. Invalid annotated methods reject the registration atomically. */
    public synchronized void register(Object subscriber)
    {
        Objects.requireNonNull(subscriber, "Subscriber");

        if (this.registered.contains(subscriber))
        {
            return;
        }

        List<Subscription> pending = new ArrayList<>();
        this.collectMethods(subscriber, subscriber.getClass(), new HashSet<>(), new HashSet<>(), pending);

        for (Subscription subscription : pending)
        {
            CopyOnWriteArrayList<Subscription> list = this.subscribers.computeIfAbsent(
                subscription.method.getParameterTypes()[0], type -> new CopyOnWriteArrayList<>());
            list.add(subscription);
            list.sort(Comparator.comparingInt((Subscription item) -> item.method.getAnnotation(Subscribe.class).priority()).reversed());
        }

        this.registered.add(subscriber);
    }

    /** Removes all subscriptions of this exact instance. An in-flight dispatch keeps its snapshot. */
    public synchronized void unregister(Object subscriber)
    {
        this.registered.remove(subscriber);
        this.subscribers.values().forEach(list -> list.removeIf(item -> item.target == subscriber));
    }

    private void collectMethods(Object subscriber, Class<?> type, Set<String> signatures,
        Set<Class<?>> visited, List<Subscription> pending)
    {
        if (type == null || type == Object.class || !visited.add(type))
        {
            return;
        }

        Method[] methods = type.getDeclaredMethods();
        Arrays.sort(methods, Comparator.comparing(this::getSignature));

        for (Method method : methods)
        {
            if (method.isBridge() || method.isSynthetic() || !signatures.add(this.getSignature(method)))
            {
                continue;
            }

            if (method.isAnnotationPresent(Subscribe.class))
            {
                if (method.getParameterCount() != 1 || method.getParameterTypes()[0].isPrimitive())
                {
                    throw new IllegalArgumentException("@Subscribe requires one reference-type parameter: " + method);
                }

                if (!method.trySetAccessible())
                {
                    throw new IllegalArgumentException("Cannot access addon subscriber: " + method);
                }

                pending.add(new Subscription(subscriber, method));
            }
        }

        this.collectMethods(subscriber, type.getSuperclass(), signatures, visited, pending);

        for (Class<?> contract : type.getInterfaces())
        {
            this.collectMethods(subscriber, contract, signatures, visited, pending);
        }
    }

    private String getSignature(Method method)
    {
        return method.getName() + Arrays.toString(method.getParameterTypes());
    }

    /** Exact class first, then superclasses, then interfaces; each type is dispatched once. */
    public void post(Object event)
    {
        Objects.requireNonNull(event, "Event");
        Set<Class<?>> visited = new HashSet<>();

        for (Class<?> type = event.getClass(); type != null && type != Object.class; type = type.getSuperclass())
        {
            this.dispatch(event, type, visited);
        }

        this.dispatchInterfaces(event, event.getClass(), visited);
    }

    private void dispatchInterfaces(Object event, Class<?> type, Set<Class<?>> visited)
    {
        if (type == null)
        {
            return;
        }

        for (Class<?> contract : type.getInterfaces())
        {
            if (!visited.contains(contract))
            {
                this.dispatch(event, contract, visited);
                this.dispatchInterfaces(event, contract, visited);
            }
        }

        this.dispatchInterfaces(event, type.getSuperclass(), visited);
    }

    private void dispatch(Object event, Class<?> type, Set<Class<?>> visited)
    {
        if (!visited.add(type))
        {
            return;
        }

        List<Subscription> list = this.subscribers.get(type);

        if (list == null)
        {
            return;
        }

        for (Subscription subscription : list)
        {
            try
            {
                subscription.method.invoke(subscription.target, event);
            }
            catch (ReflectiveOperationException | RuntimeException e)
            {
                Throwable cause = e instanceof InvocationTargetException && e.getCause() != null ? e.getCause() : e;

                AddonFailures.rethrowFatal(cause);

                LOGGER.error("Subscriber {}.{}() failed to handle {}!", subscription.target.getClass().getName(),
                    subscription.method.getName(), event.getClass().getSimpleName(), cause);
            }
        }
    }
}
