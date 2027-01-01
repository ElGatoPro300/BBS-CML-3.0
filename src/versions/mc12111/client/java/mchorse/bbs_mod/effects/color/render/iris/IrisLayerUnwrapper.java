package mchorse.bbs_mod.effects.color.render.iris;

import net.minecraft.client.renderer.rendertype.RenderType;

import java.lang.reflect.Field;

/**
 * Iris wraps entity render layers in {@code OuterWrappedRenderType}, which uses a dummy
 * {@link net.minecraft.client.renderer.rendertype.RenderSetup} so the texture of the layer cannot be read
 * directly from the wrapper. This unwraps back to the underlying game {@link RenderType}.
 */
public final class IrisLayerUnwrapper
{
    private static boolean resolved;
    private static Class<?> wrappedClass;
    private static Field wrappedField;

    private IrisLayerUnwrapper()
    {}

    /** @return the layer the game made, however many wrappers of Iris are around it */
    public static RenderType unwrap(RenderType layer)
    {
        ensureResolved();

        if (wrappedClass == null || wrappedField == null)
        {
            return layer;
        }

        RenderType current = layer;

        for (int depth = 0; depth < 8 && wrappedClass.isInstance(current); depth++)
        {
            try
            {
                Object inner = wrappedField.get(current);

                if (!(inner instanceof RenderType innerLayer) || innerLayer == current)
                {
                    break;
                }

                current = innerLayer;
            }
            catch (ReflectiveOperationException ignored)
            {
                break;
            }
        }

        return current;
    }

    private static void ensureResolved()
    {
        if (resolved)
        {
            return;
        }

        resolved = true;

        try
        {
            wrappedClass = Class.forName("net.irisshaders.iris.layer.OuterWrappedRenderType");
            wrappedField = wrappedClass.getDeclaredField("wrapped");
            wrappedField.setAccessible(true);
        }
        catch (ReflectiveOperationException ignored)
        {
            wrappedClass = null;
            wrappedField = null;
        }
    }
}
