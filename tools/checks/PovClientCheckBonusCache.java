import mchorse.bbs_mod.BBSModClient;
import java.lang.reflect.Method;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenStyle;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTransition;
import mchorse.bbs_mod.utils.keyframes.texture.TextureSurface;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.tween.TextureTweenManager;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenMode;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenPbr;
import mchorse.bbs_mod.utils.resources.Pixels;

import java.lang.reflect.Field;
import java.util.Map;

/** Read GPU results after subsequent actors/views request different tween progress. */
public final class PovClientCheckBonusCache
{
    public static void verify() throws Exception
    {
        TextureTweenManager manager = TextureTweenManager.get();
        manager.invalidateAll();
        Link a = new Link("fixture", "tween-a.png");
        Link b = new Link("fixture", "tween-b.png");
        Object sources = field(manager, "sourceCache");
        @SuppressWarnings("unchecked") Map<Link, Pixels> pixels = (Map<Link, Pixels>) field(sources, "loadedPixels");
        pixels.put(a, solid(new Color(1F, 0F, 0F, 1F)));
        pixels.put(b, solid(new Color(0F, 0F, 1F, 1F)));
        pixels.put(TextureTweenPbr.companionLink(a, "_n"), solid(new Color(0.5F, 0.5F, 1F, 1F)));
        pixels.put(TextureTweenPbr.companionLink(b, "_n"), solid(new Color(0.5F, 1F, 0.5F, 1F)));
        pixels.put(TextureTweenPbr.companionLink(a, "_s"), solid(new Color(0.25F, 0F, 0F, 1F)));
        try (RenderPassState state = new RenderPassState())
        {
            manager.beginFrame();
            Link first = tween(manager, a, b, 0.25F, 0.5F);
            int firstPixel = pixel(first);
            Link normal = TextureTweenPbr.companionLink(first, "_n");
            int firstNormal = pixel(normal);
            Link specular = TextureTweenPbr.companionLink(first, "_s");
            int firstSpecular = pixel(specular);
            Link second = tween(manager, a, b, 0.75F, 0.5F);
            require(!first.equals(second) && firstPixel != pixel(second), "Different actor progress aliased one GPU texture");
            require(firstPixel == pixel(first) && firstNormal == pixel(normal) && firstSpecular == pixel(specular),
                "A later tween changed a pending actor's albedo/PBR textures");
            for (int i = 1; i < 240; i++) tween(manager, a, b, i / 240F, 0.5F);
            require(firstPixel == pixel(first), "Working-set overflow evicted a texture still used by this frame");
            require(runtimeMap(manager, "slots").size() > 64, "The overflow case did not exceed the ordinary cache target");
            manager.beginFrame();
            require(runtimeMap(manager, "slots").size() <= 64, "Unpinned frame textures were not reclaimed");
            require(manager.recoverPersistentSource(first, a, b).equals(a), "Recent eviction lost source recovery");
            for (int frame = 0; frame < 5; frame++)
            {
                manager.beginFrame();
                for (int i = 1; i < 240; i++) tween(manager, a, b, i / 240F, frame / 10F);
            }
            Map<?, ?> slots = runtimeMap(manager, "slots");
            require(runtimeMap(manager, "byLink").size() == slots.size() * 3,
                "Active provenance retained disposed runtime links");
            require(runtimeMap(manager, "retiredSources").size() <= 384, "Retired runtime provenance grew without a bound");
            require(manager.recoverPersistentSource(first, a, b).equals(a), "Old eviction did not use its persistent fallback");
            manager.invalidateLink(a);
            require(runtimeMap(manager, "slots").isEmpty(), "Source invalidation retained tween textures");
        }
        finally
        {
            manager.invalidateAll();
        }
        require(runtimeMap(manager, "retiredSources").isEmpty(), "Full reload retained retired provenance");
        System.out.println("PASS: immutable per-progress GPU tweens, albedo/PBR isolation, frame pinning beyond 64 results, bounded eviction provenance");
    }

    /** The texture of one step of a color blend that writes PBR glow, as the manager makes it for a transition. */
    private static Link tween(TextureTweenManager manager, Link a, Link b, float progress, float originX) throws Exception
    {
        Method generate = TextureTweenManager.class.getDeclaredMethod("generate", Link.class, Link.class, int.class, TextureTweenStyle.class, TextureSurface.class);
        TextureTweenStyle style = new TextureTweenStyle(TextureTweenMode.COLOR_BLEND, false, 1, false, 0, true, 1F, 1F, 1F, false, originX, 0.5F, 0.5F, 0F, 0F, 1F, null, null);
        generate.setAccessible(true);
        return (Link) generate.invoke(manager, a, b, TextureTransition.stepOf(progress), style, null);
    }

    /** The maps of the manager's runtime texture slots. */
    private static Map<?, ?> runtimeMap(TextureTweenManager manager, String name) throws Exception
    {
        return (Map<?, ?>) field(field(manager, "slots"), name);
    }

    private static Object field(Object owner, String name) throws Exception
    {
        Field field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(owner);
    }

    private static Pixels solid(Color color)
    {
        Pixels pixels = Pixels.fromSize(2, 2);
        for (int i = 0; i < 4; i++) pixels.setColor(i, color);
        return pixels;
    }

    private static int pixel(Link link)
    {
        Texture texture = BBSModClient.getTextures().textures.get(link);
        require(texture != null && texture.isValid(), "A pending tween texture was destroyed: " + link);
        Pixels pixels = Texture.pixelsFromTexture(texture);
        try { return pixels.getRgba(0, 0); }
        finally { pixels.delete(); }
    }

    private static void require(boolean condition, String message)
    {
        if (!condition) throw new AssertionError(message);
    }
}
