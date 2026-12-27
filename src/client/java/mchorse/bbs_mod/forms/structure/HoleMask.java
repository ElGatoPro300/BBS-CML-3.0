package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.color.render.PackHoleMask;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.modifiers.geometry.mesh.QuadHoles;

import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.GameRenderer;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;

import java.lang.ref.Cleaner;
import java.nio.ByteBuffer;

/**
 * The holes of a dissolve in the memory of the graphics card, for the program of the model, or the one of a shader pack, to leave out the pixels that fall on them. The vertices tell where they are on it in the place of the
 * overlay, which a structure does not have. Render thread only.
 */
final class HoleMask
{
    private static final Cleaner CLEANER = Cleaner.create();
    private static final String UNIFORM = "HoleMask";
    /** The one of {@code Sampler6}. */
    private static final int SLOT = 6;

    private final int texture;
    private final Cleaner.Cleanable cleanable;
    /** The program of the pack that has it now, or {@code null}. */
    private PackHoleMask pack;

    private static int upload(QuadHoles holes)
    {
        int texture = GlStateManager._genTexture();
        int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        ByteBuffer texels = MemoryUtil.memAlloc(holes.texels().length);

        try
        {
            texels.put(holes.texels()).flip();
            GlStateManager._bindTexture(texture);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
            GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
            GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
            GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
            GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 1);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_R8, holes.width(), holes.height(), 0, GL11.GL_RED, GL11.GL_UNSIGNED_BYTE, texels);
        }
        finally
        {
            GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
            GlStateManager._bindTexture(previous);
            MemoryUtil.memFree(texels);
        }

        return texture;
    }

    /** Apart from the mask, so it can be freed when that is gone. */
    private static Runnable release(int texture)
    {
        return () -> RenderSystem.recordRenderCall(() -> GlStateManager._deleteTexture(texture));
    }

    private static void set(boolean on)
    {
        ShaderProgram model = BBSShaders.getModel();
        GlUniform uniform = model == null ? null : model.getUniform(UNIFORM);

        if (uniform != null)
        {
            uniform.set(on ? 1 : 0);
        }
    }

    /** Whether the programs a structure is going to be drawn with know what to do with the holes: the one of the model does, and the ones of a shader pack when it could be patched. */
    static boolean isSupported()
    {
        return !BBSRendering.isIrisShadersEnabled()
            || (PackHoleMask.supports(GameRenderer.getRenderTypeEntityCutoutProgram()) && PackHoleMask.supports(GameRenderer.getRenderTypeEntityTranslucentCullProgram()));
    }

    HoleMask(QuadHoles holes)
    {
        this.texture = upload(holes);
        this.cleanable = CLEANER.register(this, release(this.texture));
    }

    /**
     * Gives these holes to the program of the layer that is about to be drawn, the one of the model when there is no shader pack; it goes after the state of the layer, and {@link #finish} after
     * the last one.
     */
    void begin()
    {
        this.leavePack();

        if (BBSRendering.isIrisShadersEnabled())
        {
            ShaderProgram program = RenderSystem.getShader();

            this.pack = PackHoleMask.supports(program) ? new PackHoleMask(program, this.texture) : null;

            return;
        }

        RenderSystem.setShader(BBSShaders::getModel);
        FramebufferEmission.prepareMeshProgram(BBSShaders.getModel());
        RenderSystem.setShaderTexture(SLOT, this.texture);
        set(true);
    }

    void finish()
    {
        this.leavePack();
        set(false);
        RenderSystem.setShaderTexture(SLOT, 0);
    }

    private void leavePack()
    {
        if (this.pack != null)
        {
            this.pack.close();
            this.pack = null;
        }
    }

    void delete()
    {
        this.cleanable.clean();
    }
}
