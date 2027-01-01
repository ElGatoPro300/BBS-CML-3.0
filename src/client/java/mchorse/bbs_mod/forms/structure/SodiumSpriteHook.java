package mchorse.bbs_mod.forms.structure;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * SodiumSpriteHook
 *
 * Marks sprites active through Sodium's SpriteUtil so animated textures
 * (water, lava, portal, fire) inside baked structures continue animating.
 */
public class SodiumSpriteHook
{
    private static MethodHandle markSpriteActive;
    private static Object instance;
    private static boolean resolved;

    private static void resolve()
    {
        resolved = true;

        MethodHandles.Lookup lookup = MethodHandles.lookup();

        /* Sodium 0.5.x: me.jellysquid...SpriteUtil.markSpriteActive(Sprite) static */
        try
        {
            Class<?> util = Class.forName("me.jellysquid.mods.sodium.client.render.texture.SpriteUtil");

            markSpriteActive = lookup.findStatic(util, "markSpriteActive", MethodType.methodType(void.class, TextureAtlasSprite.class));

            return;
        }
        catch (Throwable ignored)
        {}

        /* Sodium 0.6+: net.caffeinemc...api.texture.SpriteUtil.INSTANCE.markSpriteActive(Sprite) */
        try
        {
            Class<?> util = Class.forName("net.caffeinemc.mods.sodium.api.texture.SpriteUtil");

            instance = util.getField("INSTANCE").get(null);
            markSpriteActive = lookup.findVirtual(util, "markSpriteActive", MethodType.methodType(void.class, TextureAtlasSprite.class));
        }
        catch (Throwable ignored)
        {}
    }

    public static void markActive(Iterable<TextureAtlasSprite> sprites)
    {
        if (!resolved)
        {
            resolve();
        }

        if (markSpriteActive == null)
        {
            return;
        }

        try
        {
            if (instance == null)
            {
                for (TextureAtlasSprite sprite : sprites)
                {
                    markSpriteActive.invoke(sprite);
                }
            }
            else
            {
                for (TextureAtlasSprite sprite : sprites)
                {
                    markSpriteActive.invoke(instance, sprite);
                }
            }
        }
        catch (Throwable e)
        {
            /* If API fails or is incompatible, disable hook to prevent errors */
            markSpriteActive = null;
        }
    }
}
