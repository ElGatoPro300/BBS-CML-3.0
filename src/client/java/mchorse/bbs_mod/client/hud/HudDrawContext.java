package mchorse.bbs_mod.client.hud;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.ScreenRect;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.ArrayDeque;
import java.util.Deque;

/** Widget scissors and tooltip bounds belong to the painted surface, independently of the real window. */
public final class HudDrawContext extends DrawContext
{
    public static final int SCALE = 2;

    private final int width;
    private final int height;
    private final Deque<ScreenRect> scissors = new ArrayDeque<>();

    public HudDrawContext(int width, int height)
    {
        super(MinecraftClient.getInstance(), MinecraftClient.getInstance().getBufferBuilders().getEntityVertexConsumers());
        this.width = width;
        this.height = height;
    }

    @Override
    public int getScaledWindowWidth()
    {
        return this.width;
    }

    @Override
    public int getScaledWindowHeight()
    {
        return this.height;
    }

    @Override
    public void enableScissor(int x1, int y1, int x2, int y2)
    {
        ScreenRect rect = new ScreenRect(x1, y1, Math.max(0, x2 - x1), Math.max(0, y2 - y1));
        if (!this.scissors.isEmpty())
        {
            ScreenRect intersection = rect.intersection(this.scissors.peekLast());
            rect = intersection == null ? ScreenRect.empty() : intersection;
        }
        this.scissors.addLast(rect);
        this.applyScissor();
    }

    @Override
    public void disableScissor()
    {
        this.scissors.removeLast();
        this.applyScissor();
    }

    public boolean scissorContains(int x, int y)
    {
        if (this.scissors.isEmpty())
        {
            return true;
        }

        ScreenRect rect = this.scissors.peekLast();

        return x >= rect.getLeft() && x < rect.getRight() && y >= rect.getTop() && y < rect.getBottom();
    }

    private void applyScissor()
    {
        this.draw();
        if (this.scissors.isEmpty())
        {
            RenderSystem.disableScissor();
        }
        else
        {
            ScreenRect rect = this.scissors.peekLast();
            RenderSystem.enableScissor(rect.getLeft() * SCALE, (this.height - rect.getBottom()) * SCALE,
                rect.width() * SCALE, rect.height() * SCALE);
        }
    }
}
