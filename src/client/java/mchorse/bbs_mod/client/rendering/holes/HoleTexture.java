package mchorse.bbs_mod.client.rendering.holes;

import mchorse.bbs_mod.modifiers.geometry.mesh.HolePicture;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;

import java.lang.ref.Cleaner;
import java.nio.ShortBuffer;

/** A picture of the noise of a dissolve in the memory of the graphics card. It is freed when nobody has it any more, or before with {@link #delete}. Render thread only. */
public final class HoleTexture
{
    private static final Cleaner CLEANER = Cleaner.create();

    private final HolePicture picture;
    private final int id;
    private final Cleaner.Cleanable cleanable;

    private static int upload(HolePicture picture)
    {
        int texture = GlStateManager._genTexture();
        int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        ShortBuffer texels = MemoryUtil.memAllocShort(picture.texels().length);

        try
        {
            texels.put(picture.texels()).flip();
            GlStateManager._bindTexture(texture);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
            GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
            GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
            GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
            GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 2);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, picture.channels() == 1 ? GL30.GL_R16 : GL11.GL_RGBA16, picture.width(), picture.height(), 0, picture.channels() == 1 ? GL11.GL_RED : GL11.GL_RGBA, GL11.GL_UNSIGNED_SHORT, texels);
        }
        finally
        {
            GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
            GlStateManager._bindTexture(previous);
            MemoryUtil.memFree(texels);
        }

        return texture;
    }

    /** Apart from the texture, so it can be freed when that is gone. */
    private static Runnable release(int texture)
    {
        return () -> RenderSystem.recordRenderCall(() -> GlStateManager._deleteTexture(texture));
    }

    public HoleTexture(HolePicture picture)
    {
        this.picture = picture;
        this.id = upload(picture);
        this.cleanable = CLEANER.register(this, release(this.id));
    }

    public HolePicture picture()
    {
        return this.picture;
    }

    int id()
    {
        return this.id;
    }

    public void delete()
    {
        this.cleanable.clean();
    }
}
