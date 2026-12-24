package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.OffscreenTextures;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;
import mchorse.bbs_mod.mixin.client.GameRendererAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.fog.FogRenderer;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;

/**
 * The silhouette of the body of a form, in a texture of the size of the frame: the alpha is set where the body covers the pixel. A
 * luminous outline drawn after the shader pack composed the frame discards its fragments where the mask is set, which is what the
 * body does when it is drawn over the outline in the normal order (the faces of the outline that sit in front of another part, under
 * the head, are hidden): the body is already in the image by then, so the mask stands for it. No stencil: a texture the own program
 * reads by the screen coordinate. A mask can also keep the depth of the body ({@link #depthOf}), for an outline around every cube of a
 * body that leaves none in the frame (a translucent or an invisible one): what is behind the body is hidden and what is in front of it is
 * not. Render thread only.
 */
public final class OutlineBodyMask
{
    /**
     * Slot 0 is the shared mask of a single draw; the others keep the union silhouette of a group of forms until its draws are done (see {@link OutlineGroupShells}), so up to
     * {@code SLOTS - 1} groups of a frame keep theirs. A slot costs nothing until it is used (its texture is made then, at the size of the screen); a group that finds its slot taken by
     * another one draws its mask again.
     */
    public static final int SLOTS = 8;

    private static final Framebuffer[] gpuFramebuffers = new Framebuffer[SLOTS];
    private static final int[] texture = new int[SLOTS];
    private static final int[] width = new int[SLOTS];
    private static final int[] height = new int[SLOTS];
    /** The depth of the bodies of a slot, made the first time one is asked for with it, and whether the mask the slot holds now has it. */
    private static final int[] depth = new int[SLOTS];
    private static final boolean[] deep = new boolean[SLOTS];
    /** What each slot holds the mask of, so a mask that is still in its slot is not drawn again. */
    private static final Object[] owner = new Object[SLOTS];
    /** Whether the body is being drawn into the mask (see {@link #drawing()}). */
    private static boolean drawing;

    private OutlineBodyMask()
    {}

    /**
     * @return whether the body is being drawn into the mask: the program of the body, once bound, leaves the color mask of the GL at nothing (found in the
     *         log: 0000 as the draw starts, 1111 just before), so the draw sets it again on the GL itself after binding it
     */
    public static boolean drawing()
    {
        return drawing;
    }

    /**
     * Clears the mask, runs a draw into it (the body, in flat white, with the matrices of the queued entry) and puts the framebuffer, the
     * viewport and the state back.
     *
     * @return the id of the texture of the mask, or 0 when it could not be made (then the outline is drawn with no mask)
     */
    public static int render(Runnable body)
    {
        return render(body, false);
    }

    /** @param withDepth whether the depth of the body is kept too (see {@link #depthOf}) */
    public static int render(Runnable body, boolean withDepth)
    {
        return render(body, 0, withDepth);
    }

    /** @return the texture with the depth of the bodies of a mask (the farthest one, see {@link DepthConvention}, where there is none), or 0 when the mask was made without it */
    public static int depthOf(int mask)
    {
        for (int slot = 0; slot < SLOTS; slot++)
        {
            if (mask != 0 && texture[slot] == mask && deep[slot])
            {
                return depth[slot];
            }
        }

        return 0;
    }

    /**
     * The same into a slot of its own.
     *
     * @param holder    what the mask in the slot is for ({@code null} for the shared slot): a slot that already holds the mask of that holder is returned as it is, unless it lacks the depth
     * @param withDepth whether the depth of the body is kept too (see {@link #depthOf})
     */
    public static int render(Runnable body, int slot, Object holder, boolean withDepth)
    {
        if (holder != null && owner[slot] == holder && texture[slot] != 0 && (deep[slot] || !withDepth))
        {
            return texture[slot];
        }

        int made = render(body, slot, withDepth);

        owner[slot] = made != 0 ? holder : null;

        return made;
    }

    private static int render(Runnable body, int slot, boolean withDepth)
    {
        owner[slot] = null;
        deep[slot] = withDepth;

        RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();

        return renderRenderPearl(body, slot, main.width, main.height, withDepth);
    }

    private static int renderRenderPearl(Runnable body, int slot, int w, int h, boolean withDepth)
    {
        if (w <= 0 || h <= 0)
        {
            return 0;
        }

        if (gpuFramebuffers[slot] == null || width[slot] != w || height[slot] != h)
        {
            if (gpuFramebuffers[slot] != null)
            {
                gpuFramebuffers[slot].delete();
            }

            Framebuffer buffer = new Framebuffer().deleteTextures();

            buffer.attach(OffscreenTextures.create(w, h, TextureFormat.RGBA_U8, FilterMode.NEAREST));
            gpuFramebuffers[slot] = buffer;
            texture[slot] = buffer.getMainTexture().id;
            depth[slot] = 0;
            width[slot] = w;
            height[slot] = h;
        }

        if (withDepth && depth[slot] == 0)
        {
            Texture made = OffscreenTextures.create(w, h, TextureFormat.DEPTH_F24, FilterMode.NEAREST);

            gpuFramebuffers[slot].attach(made);
            depth[slot] = made.id;
        }

        float[] shaderColor = ShaderDrawScope.getColorArray();
        boolean hasViewport = GlState.hasViewport();
        int[] savedViewport = hasViewport ? GlState.getViewport() : null;

        try (RenderPassState state = new RenderPassState())
        {
            gpuFramebuffers[slot].bind();

            if (hasViewport)
            {
                GlState._viewport(savedViewport[0], savedViewport[1], savedViewport[2], savedViewport[3]);
            }
            else
            {
                GlState._viewport(0, 0, w, h);
            }

            GlState._disableScissorTest();
            GlState._disableBlend();

            if (withDepth)
            {
                GlState._enableDepthTest();
                DepthConvention.depthCloserOrEqual();
                GlState._disablePolygonOffset();
            }
            else
            {
                GlState._disableDepthTest();
            }

            gpuFramebuffers[slot].clear();
            RenderSystem.setShaderFog(((GameRendererAccessor) Minecraft.getInstance().gameRenderer).bbs$getFogRenderer().getBuffer(FogRenderer.FogMode.NONE));
            drawing = true;

            try
            {
                BBSRendering.renderOffscreen(() ->
                {
                    try (GlState.WriteScope writes = GlState.overrideWrites(withDepth, true))
                    {
                        body.run();
                    }
                });
            }
            finally
            {
                drawing = false;
                ShaderDrawScope.setColor(shaderColor[0], shaderColor[1], shaderColor[2], shaderColor[3]);
            }
        }

        return texture[slot];
    }
}
