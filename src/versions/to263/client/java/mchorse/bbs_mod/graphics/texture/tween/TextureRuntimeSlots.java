package mchorse.bbs_mod.graphics.texture.tween;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;
import mchorse.bbs_mod.graphics.texture.TextureManager;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.keyframes.texture.TextureComposition;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenBridge;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenPbr;
import mchorse.bbs_mod.utils.resources.Pixels;
import mchorse.bbs_mod.utils.resources.TextureOpacity;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The textures made at run time (the tweens and the mixed layers). Each is a slot with a color texture and its {@code _n} and
 * {@code _s}, found by the key of what it was made from. A slot lives while it is drawn and for a while after, and there is a
 * bounded number of them; one that goes takes its textures with it.
 * Adapted from BBSPPP, Copyright (c) 2026 Gbeic, MIT; see licenses/BBSPPP.md.
 */
final class TextureRuntimeSlots
{
    private static final int MAX_ENTRIES = 64;
    private static final int MAX_RETIRED_LINKS = MAX_ENTRIES * 6;
    private static final long TTL_NANOS = 15_000_000_000L;
    private static final long CLEANUP_NANOS = 2_000_000_000L;

    private final Map<Object, Slot> slots = new LinkedHashMap<>();
    private final Map<Link, Slot> byLink = new HashMap<>();
    private final Map<Link, TextureTweenManager.SourcePair> retiredSources = new LinkedHashMap<>(16, 0.75F, true);
    private long nextSlotId = 1L;
    private long lastCleanupNanos;
    private long frame;

    static final class Slot
    {
        final Link albedoLink;
        final Link normalLink;
        final Link specularLink;
        Pixels albedoScratch;
        Pixels normalScratch;
        Pixels specularScratch;
        /** Whether the pixels were made and uploaded. */
        private boolean ready;
        private final Object key;
        /* The images it is made from, for when one of their files changes */
        private final List<Link> inputs;
        private final TextureTweenManager.SourcePair recovery;
        private Boolean opaque;
        private TextureOpacity opacity;
        private long lastUsedNanos;
        private long lastUsedFrame;

        private Slot(long id, Object key, List<Link> inputs, TextureTweenManager.SourcePair recovery)
        {
            String base = TextureTweenBridge.PATH_PREFIX + "slot_" + id;

            this.albedoLink = new Link(TextureTweenBridge.SOURCE, base + ".png");
            this.normalLink = new Link(TextureTweenBridge.SOURCE, base + "_n.png");
            this.specularLink = new Link(TextureTweenBridge.SOURCE, base + "_s.png");
            this.key = key;
            this.inputs = inputs;
            this.recovery = recovery;
        }

        void ensureScratch(int width, int height, boolean needNormal, boolean needSpecular)
        {
            if (this.albedoScratch == null || this.albedoScratch.width != width || this.albedoScratch.height != height)
            {
                this.deleteScratch();
                this.albedoScratch = Pixels.fromSize(width, height);
            }

            this.normalScratch = ensure(this.normalScratch, needNormal, width, height);
            this.specularScratch = ensure(this.specularScratch, needSpecular, width, height);
        }

        private static Pixels ensure(Pixels scratch, boolean needed, int width, int height)
        {
            if (needed)
            {
                return scratch == null ? Pixels.fromSize(width, height) : scratch;
            }

            if (scratch != null)
            {
                scratch.delete();
            }

            return null;
        }

        private void deleteScratch()
        {
            this.normalScratch = ensure(this.normalScratch, false, 0, 0);
            this.specularScratch = ensure(this.specularScratch, false, 0, 0);
            this.albedoScratch = ensure(this.albedoScratch, false, 0, 0);
            this.ready = false;
        }

        boolean isReady()
        {
            return this.ready;
        }

        /** The images it is made from; a side with none is {@code null}. */
        List<Link> getInputs()
        {
            return this.inputs;
        }

        /** Which of its own texels can be seen. */
        TextureOpacity opacity()
        {
            if (this.opacity == null)
            {
                Pixels pixels = this.albedoScratch;

                this.opacity = TextureOpacity.of(pixels.width, pixels.height, pixels.width, pixels.height, pixels::getRgba);
            }

            return this.opacity;
        }

        /** Whether no texel of the color texture lets anything behind it show. */
        boolean isOpaque()
        {
            if (this.opaque == null && this.ready)
            {
                this.opaque = TextureComposition.isOpaque(this.albedoScratch);
            }

            return this.opaque != null && this.opaque;
        }
    }

    /** A frame owns its returned textures until all deferred and detached passes complete. */
    void beginFrame()
    {
        this.frame += 1;
        this.trim(MAX_ENTRIES);
    }

    /** The slot of a key, kept for this frame, or {@code null} when there is none. */
    Slot find(Object key)
    {
        Slot slot = this.slots.remove(key);

        if (slot != null)
        {
            this.touch(slot);
            this.slots.put(key, slot);
        }

        return slot;
    }

    /**
     * The slot of a key, made when there is none, and kept for this frame.
     *
     * @param inputs   the images it is made from
     * @param recovery the images to store instead of its links, should one reach saved data
     */
    Slot acquire(Object key, List<Link> inputs, TextureTweenManager.SourcePair recovery)
    {
        this.cleanupExpired(System.nanoTime());

        Slot slot = this.find(key);

        if (slot != null)
        {
            return slot;
        }

        this.trim(MAX_ENTRIES - 1);

        slot = new Slot(this.nextSlotId++, key, inputs, recovery);
        this.byLink.put(slot.albedoLink, slot);
        this.byLink.put(slot.normalLink, slot);
        this.byLink.put(slot.specularLink, slot);
        this.slots.put(key, slot);
        this.touch(slot);

        return slot;
    }

    /** The slot one of its three links belongs to, kept for this frame since what is asked of it is used. */
    Slot of(Link link)
    {
        Slot slot = this.byLink.get(link);

        if (slot != null)
        {
            this.touch(slot);
        }

        return slot;
    }

    TextureTweenManager.SourcePair recoveryOf(Link link)
    {
        Slot slot = this.byLink.get(link);

        return slot != null ? slot.recovery : this.retiredSources.get(link);
    }

    boolean isUploaded(Slot slot)
    {
        return slot.ready && BBSModClient.getTextures().textures.containsKey(slot.albedoLink);
    }

    /** Puts the scratch pixels of the slot on the GPU. A map it has no pixels for has no texture. */
    void upload(Slot slot)
    {
        TextureManager textures = BBSModClient.getTextures();

        uploadPixels(textures, slot.albedoLink, slot.albedoScratch);
        uploadOrDelete(textures, slot.normalLink, slot.normalScratch);
        uploadOrDelete(textures, slot.specularLink, slot.specularScratch);

        slot.ready = true;
        slot.opaque = null;
        slot.opacity = null;
    }

    /** Drops every slot made from the image or one of its maps, and the slots made from those. */
    void invalidate(Link link)
    {
        Set<Link> gone = new HashSet<>();
        boolean again = true;

        while (again)
        {
            again = false;

            for (Slot slot : new ArrayList<>(this.slots.values()))
            {
                if (slot.inputs.stream().anyMatch((input) -> gone.contains(input) || TextureTweenPbr.matchesLinkOrCompanion(input, link)))
                {
                    gone.add(slot.albedoLink);
                    this.slots.remove(slot.key);
                    this.dispose(slot);
                    again = true;
                }
            }
        }
    }

    void clear()
    {
        for (Slot slot : this.slots.values())
        {
            if (RenderSystem.isOnRenderThread())
            {
                this.dispose(slot);
            }
            else
            {
                slot.deleteScratch();
            }
        }

        this.slots.clear();
        this.byLink.clear();
        this.retiredSources.clear();
    }

    private void touch(Slot slot)
    {
        slot.lastUsedFrame = this.frame;
        slot.lastUsedNanos = System.nanoTime();
    }

    private void trim(int target)
    {
        Iterator<Slot> iterator = this.slots.values().iterator();

        while (this.slots.size() > target && iterator.hasNext())
        {
            Slot slot = iterator.next();

            if (slot.lastUsedFrame != this.frame)
            {
                iterator.remove();
                this.dispose(slot);
            }
        }
    }

    private void cleanupExpired(long now)
    {
        if (now - this.lastCleanupNanos < CLEANUP_NANOS)
        {
            return;
        }

        this.lastCleanupNanos = now;

        Iterator<Slot> iterator = this.slots.values().iterator();

        while (iterator.hasNext())
        {
            Slot slot = iterator.next();

            if (slot.lastUsedFrame != this.frame && now - slot.lastUsedNanos > TTL_NANOS)
            {
                iterator.remove();
                this.dispose(slot);
            }
        }
    }

    private void dispose(Slot slot)
    {
        Link[] links = {slot.albedoLink, slot.normalLink, slot.specularLink};

        for (Link link : links)
        {
            this.byLink.remove(link);
            this.retiredSources.put(link, slot.recovery);
        }

        while (this.retiredSources.size() > MAX_RETIRED_LINKS)
        {
            this.retiredSources.remove(this.retiredSources.keySet().iterator().next());
        }

        slot.deleteScratch();

        TextureManager textures = BBSModClient.getTextures();

        if (textures != null && RenderSystem.isOnRenderThread())
        {
            for (Link link : links)
            {
                textures.delete(link);
                /* An extruded form builds a mesh of its own for every image it shows */
                textures.getExtruder().delete(link);
            }
        }
    }

    /** A copy of the pixels of one of the three textures of a slot, for who reads an image to build something of it. */
    Pixels copyPixels(Link link)
    {
        Slot slot = this.of(link);

        if (slot == null || !slot.ready)
        {
            return null;
        }

        Pixels source = link.equals(slot.normalLink) ? slot.normalScratch : (link.equals(slot.specularLink) ? slot.specularScratch : slot.albedoScratch);

        if (source == null)
        {
            return null;
        }

        Pixels copy = Pixels.fromSize(source.width, source.height);
        ByteBuffer from = source.getBuffer().duplicate();
        ByteBuffer to = copy.getBuffer().duplicate();

        from.clear();
        to.clear();
        to.put(from);
        copy.rewindBuffer();

        return copy;
    }

    private static void uploadOrDelete(TextureManager textures, Link link, Pixels pixels)
    {
        if (pixels == null)
        {
            textures.delete(link);
        }
        else
        {
            uploadPixels(textures, link, pixels);
        }
    }

    private static void uploadPixels(TextureManager textures, Link link, Pixels pixels)
    {
        int previousBinding = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        Texture texture = textures.createTexture(link, GL11.GL_NEAREST);

        pixels.rewindBuffer();
        texture.bind();

        try (TextureUploadState ignored = TextureUploadState.push())
        {
            TextureUploadState.ensureSingleLevelParameters();

            if (texture.width == pixels.width && texture.height == pixels.height && texture.isValid())
            {
                GL11.glTexSubImage2D(
                    GL11.GL_TEXTURE_2D,
                    0,
                    0,
                    0,
                    pixels.width,
                    pixels.height,
                    TextureFormat.RGBA_U8.format,
                    TextureFormat.RGBA_U8.type,
                    pixels.getBuffer()
                );
            }
            else
            {
                texture.setFormat(TextureFormat.RGBA_U8);
                texture.setSize(pixels.width, pixels.height);
                GL11.glTexImage2D(
                    GL11.GL_TEXTURE_2D,
                    0,
                    TextureFormat.RGBA_U8.internal,
                    pixels.width,
                    pixels.height,
                    0,
                    TextureFormat.RGBA_U8.format,
                    TextureFormat.RGBA_U8.type,
                    pixels.getBuffer()
                );
            }
        }

        GlState.rebindTexture(previousBinding);
        pixels.rewindBuffer();
    }
}
