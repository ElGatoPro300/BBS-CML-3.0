package mchorse.bbs_mod.text.render;

import net.minecraft.client.font.FontStorage;
import net.minecraft.client.font.GlyphRenderer;

import java.util.HashMap;
import java.util.Map;

/** The strokes and the shadows of the letters of every font. The ones that are not drawn for a while are let go, since an animated width needs many. */
public final class GlyphEffects
{
    /** Widths this close (one over it, in pixels of the font) share their letters. */
    private static final float STEPS = 16F;
    private static final long KEPT_MS = 5000L;

    private final Map<Key, GlyphEffectAtlas> atlases = new HashMap<>();
    private long cleaned;
    private int count;

    private record Key(FontStorage font, int grow, int blur)
    {}

    GlyphRenderer get(FontStorage font, int codePoint, float grow, float blur)
    {
        long now = System.currentTimeMillis();
        Key key = new Key(font, Math.round(grow * STEPS), Math.round(blur * STEPS));
        GlyphEffectAtlas atlas = this.atlases.computeIfAbsent(key, (k) -> new GlyphEffectAtlas(font, k.grow() / STEPS, k.blur() / STEPS, String.valueOf(this.count++)));

        atlas.used = now;

        if (now - this.cleaned > KEPT_MS)
        {
            this.cleaned = now;
            this.atlases.values().removeIf((other) ->
            {
                boolean old = now - other.used > KEPT_MS;

                if (old)
                {
                    other.close();
                }

                return old;
            });
        }

        return atlas.get(codePoint);
    }

    public void clear()
    {
        this.atlases.values().forEach(GlyphEffectAtlas::close);
        this.atlases.clear();
    }
}
