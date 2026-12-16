package mchorse.bbs_mod.graphics.texture;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.thumbnails.FilmThumbnailLibrary;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.forms.renderers.model.ModelPreviewCache;
import mchorse.bbs_mod.graphics.texture.tween.TextureTweenManager;
import mchorse.bbs_mod.resources.AssetProvider;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.resources.MultiLink;
import mchorse.bbs_mod.utils.resources.MultiLinkThread;
import mchorse.bbs_mod.utils.resources.Pixels;
import mchorse.bbs_mod.utils.watchdog.IWatchDogListener;
import mchorse.bbs_mod.utils.watchdog.WatchDogEvent;

import org.lwjgl.opengl.GL11;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

public class TextureManager implements IWatchDogListener
{
    private static final int MAX_VARIANTS_PER_LINK = 16;

    public final Map<Link, Texture> textures = new HashMap<>();
    public final Map<Link, AnimatedTexture> animatedTextures = new HashMap<>();
    public AssetProvider provider;

    private final Map<Link, LinkedHashMap<String, Texture>> variants = new HashMap<>();

    private Texture error;
    private TextureExtruder extruder = new TextureExtruder();
    private int tick;
    /* Ticks added to the clock of the animated textures while a form that a Step holds is drawn */
    private int tickOffset;
    private final FilmThumbnailLibrary filmThumbnails = new FilmThumbnailLibrary();
    private final ModelPreviewCache modelPreviews = new ModelPreviewCache();
    private final AsyncTextureQueue asyncQueue = new AsyncTextureQueue();

    public ModelPreviewCache getModelPreviews()
    {
        return this.modelPreviews;
    }

    public TextureManager(AssetProvider provider)
    {
        this.provider = provider;
    }

    public TextureExtruder getExtruder()
    {
        return this.extruder;
    }

    public FilmThumbnailLibrary getFilmThumbnails()
    {
        return this.filmThumbnails;
    }

    public Texture getError()
    {
        if (this.error == null)
        {
            try
            {
                Pixels pixels = Pixels.fromSize(16, 16);
                Color a = new Color().set(0xff009fe0);
                Color b = new Color().set(0xffe00073);

                for (int x = 0; x < pixels.width; x++)
                {
                    for (int y = 0; y < pixels.height; y++)
                    {
                        Color color = a;

                        if ((x / 4) % 2 == 0 ^ (y / 4) % 2 == 0)
                        {
                            color = b;
                        }

                        pixels.setColor(x, y, color);
                    }
                }

                pixels.rewindBuffer();

                Texture texture = new Texture();
                texture.setFilter(GL11.GL_NEAREST);
                texture.uploadTexture(pixels);
                texture.unbind();

                this.error = texture;
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }

        return this.error;
    }

    public void bindTexture(Link texture)
    {
        this.bindTexture(texture, 0);
    }

    public void bindTexture(Link texture, int unit)
    {
        Texture bound = this.getTexture(texture);

        this.bindTexture(bound, unit);

        /* A framebuffer form being filled keeps the specular texture of what its models bind (see FramebufferEmission) */
        if (unit == 0 && FramebufferEmission.filling())
        {
            FramebufferEmission.note(texture, bound);
        }
    }

    public void bindTexture(Texture texture)
    {
        this.bindTexture(texture, 0);
    }

    public void bindTexture(Texture texture, int unit)
    {
        BBSRendering.trackTexture(texture);

        texture.bind(unit);

        if (unit == 0)
        {
            BBSRendering.syncIrisAlbedo(texture.id);
        }
    }

    public void bind(Link texture)
    {
        this.getTexture(texture).bind();
    }

    public void bind(Link texture, int unit)
    {
        this.getTexture(texture).bind(unit);
    }

    public boolean has(Link link)
    {
        return this.getTexture(link) != this.getError();
    }

    public void delete(Link link)
    {
        Texture texture = this.textures.remove(link);

        if (texture != null)
        {
            BBSRendering.untrackTexture(texture);
            texture.delete();
        }

        this.asyncQueue.invalidate(link);

        AnimatedTexture animatedTexture = this.animatedTextures.remove(link);

        if (animatedTexture != null)
        {
            for (Texture frame : animatedTexture.textures)
            {
                BBSRendering.untrackTexture(frame);
            }

            animatedTexture.delete();
        }

        this.deleteVariants(link);
    }

    /**
     * Returns an independent GL copy of {@code link} keyed by {@code key} (used by procedural PBR
     * modifiers so separate forms/materials get distinct Iris PBR holders). Uses an access-ordered
     * LRU cache per link so animated or closed forms cannot leak VRAM.
     */
    public Texture getVariant(Link link, String key)
    {
        if (link == null || key == null)
        {
            return this.getError();
        }

        LinkedHashMap<String, Texture> byKey = this.variants.computeIfAbsent(link, (l) -> new LinkedHashMap<>(8, 0.75F, true));
        Texture texture = byKey.get(key);

        if (texture != null)
        {
            return texture;
        }

        Pixels pixels;

        try
        {
            pixels = this.getPixels(link);
        }
        catch (Exception e)
        {
            pixels = null;
        }

        if (pixels == null)
        {
            return this.getError();
        }

        texture = Texture.textureFromPixels(pixels, GL11.GL_NEAREST);
        byKey.put(key, texture);

        Iterator<Texture> iterator = byKey.values().iterator();

        while (byKey.size() > MAX_VARIANTS_PER_LINK && iterator.hasNext())
        {
            Texture evicted = iterator.next();

            iterator.remove();
            BBSRendering.untrackTexture(evicted);
            evicted.delete();
        }

        return texture;
    }

    private void deleteVariants(Link link)
    {
        LinkedHashMap<String, Texture> byKey = this.variants.remove(link);

        if (byKey != null)
        {
            for (Texture variant : byKey.values())
            {
                BBSRendering.untrackTexture(variant);
                variant.delete();
            }
        }
    }

    private void deleteAllVariants()
    {
        for (LinkedHashMap<String, Texture> byKey : this.variants.values())
        {
            for (Texture variant : byKey.values())
            {
                BBSRendering.untrackTexture(variant);
                variant.delete();
            }
        }

        this.variants.clear();
    }

    public Texture createTexture(Link link)
    {
        return this.createTexture(link, GL11.GL_NEAREST);
    }

    public Texture createTexture(Link link, int filter)
    {
        Texture texture = this.textures.get(link);

        if (texture == null || texture == this.getError())
        {
            texture = new Texture();
            texture.setFilter(filter);

            this.textures.put(link, texture);
        }

        return texture;
    }

    public Pixels getPixels(Link link) throws Exception
    {
        Pixels pixels;

        if (TextureTweenManager.isRuntimeLink(link))
        {
            pixels = TextureTweenManager.get().copyPixels(link);
        }
        else if (link instanceof MultiLink)
        {
            pixels = MultiLinkThread.getStreamForMultiLink((MultiLink) link);
        }
        else
        {
            try (InputStream asset = this.provider.getAsset(link))
            {
                pixels = Pixels.fromPNGStream(asset);
            }
        }

        return pixels;
    }

    public Texture getTextureAsync(Link link)
    {
        return this.getTextureAsync(link, GL11.GL_NEAREST);
    }

    /**
     * Non-blocking texture lookup for UI banners and remote images.
     * Returns {@code null} while decoding off-thread or waiting for a frame upload slot.
     */
    public Texture getTextureAsync(Link link, int filter)
    {
        if (link == null)
        {
            return null;
        }

        Texture texture = this.get(link);

        if (texture != null)
        {
            return texture == this.error ? null : texture;
        }

        if (TextureTweenManager.isRuntimeLink(link))
        {
            return null;
        }

        return this.asyncQueue.pollOrRequest(link, filter, this);
    }

    public boolean isTextureLoading(Link link)
    {
        return link != null && this.asyncQueue.isPending(link);
    }

    public boolean isLoaded(Link link)
    {
        return link != null && (this.textures.containsKey(link) || this.animatedTextures.containsKey(link));
    }

    public boolean isFailed(Link link)
    {
        return link != null && (this.textures.get(link) == this.error || this.asyncQueue.isFailed(link));
    }

    /**
     * Schedules background decoding of local textures and MultiLinks used by saved forms.
     * Remote http(s) URLs and runtime tween links are skipped to avoid unsolicited network I/O.
     */
    public void prewarmAsync(Collection<Link> links)
    {
        if (links == null || links.isEmpty())
        {
            return;
        }

        for (Link link : links)
        {
            if (link == null || this.isLoaded(link) || TextureTweenManager.isRuntimeLink(link))
            {
                continue;
            }

            if (link.source != null && link.source.startsWith("http"))
            {
                continue;
            }

            this.asyncQueue.prewarm(link, this);
        }
    }

    public int getAsyncLoadingCount()
    {
        return this.asyncQueue.getPendingCount();
    }

    public Texture getTexture(Link link)
    {
        return this.getTexture(link, GL11.GL_NEAREST);
    }

    public Texture getTexture(Link link, int filter)
    {
        return this.getTexture(link, filter, false);
    }

    public Texture getTexture(Link link, int filter, boolean silent)
    {
        Texture texture = this.get(link);

        if (texture == null && TextureTweenManager.isRuntimeLink(link))
        {
            return this.getError();
        }

        if (texture == null)
        {
            try
            {
                Pixels pixels = this.getPixels(link);

                if (pixels != null)
                {
                    if (!link.source.startsWith("http"))
                    {
                        try (InputStream stream = this.provider.getAsset(new Link(link.source, link.path + ".mcmeta")))
                        {
                            AnimatedTexture animatedTexture = AnimatedTexture.load(stream, pixels);

                            texture = animatedTexture.getTexture(this.tick + this.tickOffset);

                            System.out.println("Animated texture \"" + link + "\" was loaded!");

                            this.animatedTextures.put(link, animatedTexture);

                            return texture;
                        }
                        catch (Exception e)
                        {}
                    }

                    texture = Texture.textureFromPixels(pixels, filter);

                    System.out.println("Texture \"" + link + "\" was loaded!");

                    this.textures.put(link, texture);
                }
                else
                {
                    this.textures.put(link, this.getError());

                    return this.getError();
                }
            }
            catch (Exception e)
            {
                if (!silent)
                {
                    System.err.println("Failed to load texture \"" + link + "\": " + e.getMessage());
                }

                texture = this.getError();

                this.textures.put(link, texture);
            }
        }

        return texture;
    }

    private Texture get(Link link)
    {
        if (this.animatedTextures.containsKey(link))
        {
            Texture texture = this.animatedTextures.get(link).getTexture(this.tick + this.tickOffset);

            return texture == null ? this.error : texture;
        }

        return this.textures.get(link);
    }

    public void delete()
    {
        TextureTweenManager.get().invalidateAll();

        this.modelPreviews.clear();
        this.filmThumbnails.clear();
        this.asyncQueue.clear();
        for (Texture texture : new ArrayList<>(this.textures.values()))
        {
            texture.delete();
        }

        for (AnimatedTexture animatedTexture : this.animatedTextures.values())
        {
            animatedTexture.delete();
        }

        this.deleteAllVariants();
        this.textures.clear();
        this.animatedTextures.clear();
        BBSRendering.clearTrackedTextures();
        this.extruder.deleteAll();
    }

    /** The tick the animated textures show their frame of. */
    public int getAnimationTick()
    {
        return this.tick + this.tickOffset;
    }

    public int getTickOffset()
    {
        return this.tickOffset;
    }

    /** Shifts the frame of the animated textures for a draw; put the previous value back after it. */
    public void setTickOffset(int offset)
    {
        this.tickOffset = offset;
    }

    public void update()
    {
        this.tick += 1;

        if (BBSModClient.getVideoRecorder() == null || !BBSModClient.getVideoRecorder().isRecording())
        {
            this.asyncQueue.uploadOneReady(this);
        }
    }

    /**
     * Watch dog listener implementation. This method should reload any texture
     * from "assets" source (which is in game's assets folder).
     */
    @Override
    public void accept(Path path, WatchDogEvent event)
    {
        this.modelPreviews.clear();
        Link link = BBSMod.getProvider().getLink(path.toFile());

        if (link == null)
        {
            return;
        }

        if (link.path.endsWith(".mcmeta"))
        {
            link = new Link(link.source, StringUtils.removeExtension(link.path));
        }

        Texture texture = this.textures.remove(link);

        if (texture != null)
        {
            BBSRendering.untrackTexture(texture);
            texture.delete();
        }

        this.asyncQueue.invalidate(link);

        AnimatedTexture remove = this.animatedTextures.remove(link);

        if (remove != null)
        {
            for (Texture frame : remove.textures)
            {
                BBSRendering.untrackTexture(frame);
            }

            remove.delete();
        }

        this.deleteVariants(link);
        this.extruder.delete(link);
        TextureTweenManager.get().invalidateLink(link);
    }
}
