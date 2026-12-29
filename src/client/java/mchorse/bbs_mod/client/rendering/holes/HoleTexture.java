package mchorse.bbs_mod.client.rendering.holes;

import mchorse.bbs_mod.modifiers.geometry.mesh.HolePicture;

import net.minecraft.client.MinecraftClient;

import com.mojang.blaze3d.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;

import java.lang.ref.Cleaner;
import java.nio.ShortBuffer;
import java.util.function.Consumer;

/** A picture of the noise of a dissolve in the memory of the graphics card. It is freed when nobody has it any more, or before with {@link #delete}. Render thread only. */
public final class HoleTexture
{
    private static final Cleaner CLEANER = Cleaner.create();

    private final HolePicture picture;
    private final int id;
    private final Cleaner.Cleanable cleanable;

    /** @param texels {@code null} to leave it with nothing written */
    private static int create(int width, int height, boolean places, short[] texels)
    {
        int texture = GlStateManager._genTexture();

        send(texture, texels, (buffer) ->
        {
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
            GL11.glTexImage2D(
                GL11.GL_TEXTURE_2D, 0, places ? GL11.GL_RGBA16 : GL30.GL_R16, width, height, 0, places ? GL11.GL_RGBA : GL11.GL_RED, GL11.GL_UNSIGNED_SHORT, buffer
            );
        });

        return texture;
    }

    private static void send(int texture, short[] values, Consumer<ShortBuffer> upload)
    {
        int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        ShortBuffer texels = values == null ? null : MemoryUtil.memAllocShort(values.length).put(values).flip();

        try
        {
            GlStateManager._bindTexture(texture);
            GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
            GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
            GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
            GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 2);
            upload.accept(texels);
        }
        finally
        {
            GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
            GlStateManager._bindTexture(previous);
            MemoryUtil.memFree(texels);
        }
    }

    /** Apart from the texture, so it can be freed when that is gone. */
    private static Runnable release(int texture)
    {
        return () -> MinecraftClient.getInstance().execute(() -> GlStateManager._deleteTexture(texture));
    }

    public HoleTexture(HolePicture picture)
    {
        this(picture, picture.width(), picture.height(), picture.channels() > 1, picture.texels());
    }

    /** One for many pictures, which are written later ({@link #write}); it tells the places of the blocks too. */
    HoleTexture(int width, int height)
    {
        this(null, width, height, true, null);
    }

    private HoleTexture(HolePicture picture, int width, int height, boolean places, short[] texels)
    {
        this.picture = picture;
        this.id = create(width, height, places, texels);
        this.cleanable = CLEANER.register(this, release(this.id));
    }

    /** @param texels as in {@link HolePicture#texels}, four numbers for each one */
    void write(int left, int top, int width, int height, short[] texels)
    {
        send(this.id, texels, (buffer) -> GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, left, top, width, height, GL11.GL_RGBA, GL11.GL_UNSIGNED_SHORT, buffer));
    }

    /** @return the only one it has, or {@code null} */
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
