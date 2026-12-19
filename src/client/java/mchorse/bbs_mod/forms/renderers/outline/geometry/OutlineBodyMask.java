package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.OffscreenTextures;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.TextureFormat;
import mchorse.bbs_mod.mixin.client.GameRendererAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.fog.FogRenderer;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;

/**
 * The silhouette of the body of a form, in a texture of the size of the frame: the alpha is set where the body covers the pixel. A
 * luminous outline drawn after the shader pack composed the frame discards its fragments where the mask is set, which is what the
 * body does when it is drawn over the outline in the normal order (the faces of the outline that sit in front of another part, under
 * the head, are hidden): the body is already in the image by then, so the mask stands for it. No stencil: a texture the own program
 * reads by the screen coordinate. Render thread only.
 */
public final class OutlineBodyMask
{
    /**
     * Slot 0 is the shared mask of a single draw; the others keep the union silhouette of a group of forms until its draws are done (see {@link OutlineGroupShells}), so up to
     * {@code SLOTS - 1} groups of a frame keep theirs. A slot costs nothing until it is used (its texture is made then, at the size of the screen); a group that finds its slot taken by
     * another one draws its mask again.
     */
    public static final int SLOTS = 8;

    /** The texture units of the game's shaders that the mask puts back (the texture, the overlay, the lightmap and the ones after them). */
    private static final int SHADER_TEXTURES = 12;

    private static final int[] framebuffer = new int[SLOTS];
    private static final Framebuffer[] gpuFramebuffers = new Framebuffer[SLOTS];
    private static final int[] texture = new int[SLOTS];
    private static final int[] width = new int[SLOTS];
    private static final int[] height = new int[SLOTS];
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
        return render(body, 0);
    }

    /**
     * The same into a slot of its own.
     *
     * @param holder what the mask in the slot is for ({@code null} for the shared slot): a slot that already holds the mask of that holder is returned as it is
     */
    public static int render(Runnable body, int slot, Object holder)
    {
        if (holder != null && owner[slot] == holder && texture[slot] != 0)
        {
            return texture[slot];
        }

        int made = render(body, slot);

        owner[slot] = made != 0 ? holder : null;

        return made;
    }

    private static int render(Runnable body, int slot)
    {
        owner[slot] = null;

        RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();

        if (!GlState.isOpenGl())
        {
            return renderRenderPearl(body, slot, main.width, main.height);
        }

        if (!ensure(slot, main.width, main.height))
        {
            return 0;
        }

        int previous = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int[] viewport = new int[4];
        boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        GpuBufferSlice savedFog = RenderSystem.getShaderFog();
        OutlineGlState saved = OutlineGlState.capture();
        int[] shaderTextures = new int[SHADER_TEXTURES];
        float[] shaderColor = ShaderDrawScope.getColorArray();

        /* The mask is made when a draw reads it, in the middle of the draw of a body: the textures the game hands the program, its color, and the lightmap and the overlay that the forms drawn into the mask leave off, are put back for it */
        for (int i = 0; i < shaderTextures.length; i++)
        {
            shaderTextures[i] = ShaderDrawScope.getShaderTexture(i);
        }


        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);

        try
        {
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, framebuffer[slot]);
            GL11.glViewport(viewport[0], viewport[1], viewport[2], viewport[3]);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GlState._colorMask(15);
            /* Inside a framebuffer form the extra attachments stay closed for what is not the program of the model (see FramebufferEmission) */
            FramebufferEmission.afterDraw();

            /* The cache of the game says the color mask is on already while the GL holds the one a shader pack set (nothing), so the call above does nothing: set it on the GL itself */
            GL11.glColorMask(true, true, true, true);
            /* Inside a framebuffer form the extra attachments stay closed for what is not the program of the model (see FramebufferEmission) */
            FramebufferEmission.afterDraw();
            GlState._depthMask(false);
            GlState._disableDepthTest();
            GlState._disableBlend(0);
            GL11.glClearColor(0F, 0F, 0F, 0F);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);

            /* The fog fades the alpha of the body with the distance: the silhouette is the same at any distance */
            RenderSystem.setShaderFog(((GameRendererAccessor) Minecraft.getInstance().gameRenderer).bbs$getFogRenderer().getBuffer(FogRenderer.FogMode.NONE));

            drawing = true;

            try
            {
                /* Drawn as an offscreen draw: under a shader pack the draws of the mask that use a program of the game (the picture of a framebuffer form) would otherwise be taken by the pack, which binds its own
                 * framebuffer, as soon as a framebuffer form inside it gives the pack back the main target; the picking colours then landed on the screen and not in the mask */
                BBSRendering.renderOffscreen(body);
            }
            finally
            {
                drawing = false;
            }
        }
        finally
        {
            RenderSystem.setShaderFog(savedFog);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, previous);
            GL11.glViewport(viewport[0], viewport[1], viewport[2], viewport[3]);

            if (scissor)
            {
                GL11.glEnable(GL11.GL_SCISSOR_TEST);
            }

            saved.restore();

            for (int i = 0; i < shaderTextures.length; i++)
            {
                ShaderDrawScope.setShaderTexture(i, shaderTextures[i]);
            }

            ShaderDrawScope.setColor(shaderColor[0], shaderColor[1], shaderColor[2], shaderColor[3]);
        }

        return texture[slot];
    }

    private static int renderRenderPearl(Runnable body, int slot, int w, int h)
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

            buffer.attach(OffscreenTextures.create(w, h, TextureFormat.RGBA_U8, GL11.GL_NEAREST), GL30.GL_COLOR_ATTACHMENT0);
            gpuFramebuffers[slot] = buffer;
            texture[slot] = buffer.getMainTexture().id;
            width[slot] = w;
            height[slot] = h;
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
            GlState._colorMask(15);
            FramebufferEmission.afterDraw();
            GlState._depthMask(false);
            GlState._disableDepthTest();
            GlState._disableBlend(0);
            gpuFramebuffers[slot].clear();
            RenderSystem.setShaderFog(((GameRendererAccessor) Minecraft.getInstance().gameRenderer).bbs$getFogRenderer().getBuffer(FogRenderer.FogMode.NONE));
            drawing = true;

            try (GlState.WriteScope writes = GlState.overrideWrites(false, true))
            {
                BBSRendering.renderOffscreen(body);
            }
            finally
            {
                drawing = false;
                ShaderDrawScope.setColor(shaderColor[0], shaderColor[1], shaderColor[2], shaderColor[3]);
            }
        }

        return texture[slot];
    }

    /** Makes the texture and the framebuffer of the mask for a size, or keeps the ones it has. */
    private static boolean ensure(int slot, int w, int h)
    {
        if (w <= 0 || h <= 0)
        {
            return false;
        }

        if (framebuffer[slot] != 0 && width[slot] == w && height[slot] == h)
        {
            return true;
        }

        int previousTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int previousFramebuffer = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);

        if (framebuffer[slot] != 0)
        {
            GL30.glDeleteFramebuffers(framebuffer[slot]);
            GL11.glDeleteTextures(texture[slot]);
        }

        texture[slot] = GL11.glGenTextures();
        framebuffer[slot] = GL30.glGenFramebuffers();
        width[slot] = w;
        height[slot] = h;

        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture[slot]);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL30.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL30.GL_CLAMP_TO_EDGE);

        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer[slot]);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, texture[slot], 0);

        boolean complete = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) == GL30.GL_FRAMEBUFFER_COMPLETE;

        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, previousFramebuffer);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, previousTexture);

        if (!complete)
        {
            GL30.glDeleteFramebuffers(framebuffer[slot]);
            GL11.glDeleteTextures(texture[slot]);
            framebuffer[slot] = 0;
            texture[slot] = 0;
        }

        return complete;
    }
}
