package mchorse.bbs_mod.client.rendering.holes;

import mchorse.bbs_mod.modifiers.geometry.mesh.HolePicture;

import net.minecraft.client.Minecraft;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;

import org.lwjgl.system.MemoryUtil;

import java.lang.ref.Cleaner;
import java.nio.ByteBuffer;

/** A picture of the noise of a dissolve in the memory of the graphics card. It is freed when nobody has it any more, or before with {@link #delete}. Render thread only. */
public final class HoleTexture
{
    private static final Cleaner CLEANER = Cleaner.create();

    private final HolePicture picture;
    private final GpuTexture texture;
    private final GpuTextureView view;
    private final Cleaner.Cleanable cleanable;

    private static void send(GpuTexture texture, int left, int top, int width, int height, short[] values)
    {
        ByteBuffer texels = MemoryUtil.memAlloc(values.length * Short.BYTES);

        try
        {
            texels.asShortBuffer().put(values);
            RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, texels, 0, 0, left, top, width, height);
        }
        finally
        {
            MemoryUtil.memFree(texels);
        }
    }

    /** Apart from the texture, so it can be freed when that is gone. */
    private static Runnable release(GpuTexture texture, GpuTextureView view)
    {
        return () -> Minecraft.getInstance().execute(() ->
        {
            view.close();
            texture.close();
        });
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
        this.texture = RenderSystem.getDevice().createTexture(
            "bbs:holes", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, places ? GpuFormat.RGBA16_UNORM : GpuFormat.R16_UNORM, width, height, 1, 1
        );
        this.view = RenderSystem.getDevice().createTextureView(this.texture);
        this.cleanable = CLEANER.register(this, release(this.texture, this.view));

        if (texels != null)
        {
            send(this.texture, 0, 0, width, height, texels);
        }
    }

    /** @param texels as in {@link HolePicture#texels}, four numbers for each one */
    void write(int left, int top, int width, int height, short[] texels)
    {
        send(this.texture, left, top, width, height, texels);
    }

    /** @return the only one it has, or {@code null} */
    public HolePicture picture()
    {
        return this.picture;
    }

    /** @return {@code null} once it was freed */
    GpuTextureView view()
    {
        return this.view.isClosed() ? null : this.view;
    }

    public void delete()
    {
        this.cleanable.clean();
    }
}
