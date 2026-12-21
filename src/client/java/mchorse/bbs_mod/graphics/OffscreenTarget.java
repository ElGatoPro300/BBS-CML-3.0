package mchorse.bbs_mod.graphics;

import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Engine textures that BBS form draws should land in instead of the main render target.
 *
 * <p>Since 26.3 GUI pictures (oversized items, entity previews) prepare their frame into
 * their own textures outside any render pass, so nested BBS passes and immediate draws
 * need to know that target explicitly.</p>
 */
public record OffscreenTarget(GpuTexture color, GpuTextureView colorView, GpuTexture depth, GpuTextureView depthView)
{
    private static final Deque<OffscreenTarget> STACK = new ArrayDeque<>();

    public static OffscreenTarget current()
    {
        return STACK.peek();
    }

    public static void push(OffscreenTarget target)
    {
        STACK.push(target);
        target.bind();
    }

    public static void pop()
    {
        STACK.pop();
    }

    public void bind()
    {
        GlState._viewport(0, 0, this.color.getWidth(0), this.color.getHeight(0));
    }
}
