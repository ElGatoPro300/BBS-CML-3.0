package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.graphics.GlState;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;

import java.util.ArrayDeque;
import java.util.Deque;

/** Widget scissors and tooltip bounds belong to the painted surface, independently of the real window. */
public final class HudDrawContext extends GuiGraphicsExtractor
{
    public static final int SCALE = 2;

    private final int width;
    private final int height;
    private final Deque<ScreenRectangle> scissors = new ArrayDeque<>();

    public HudDrawContext(int width, int height)
    {
        super(Minecraft.getInstance(), Minecraft.getInstance().renderBuffers().bufferSource());
        this.width = width;
        this.height = height;
    }

    @Override
    public int guiWidth()
    {
        return this.width;
    }

    @Override
    public int guiHeight()
    {
        return this.height;
    }

    @Override
    public void enableScissor(int x1, int y1, int x2, int y2)
    {
        ScreenRectangle rect = new ScreenRectangle(x1, y1, Math.max(0, x2 - x1), Math.max(0, y2 - y1));
        if (!this.scissors.isEmpty())
        {
            ScreenRectangle intersection = rect.intersection(this.scissors.peekLast());
            rect = intersection == null ? ScreenRectangle.empty() : intersection;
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

    /** An override in the versions of the game that ask for it. */
    public boolean containsPointInScissor(int x, int y)
    {
        ScreenRectangle rect = this.scissors.peekLast();

        return rect == null || x >= rect.left() && x < rect.right() && y >= rect.top() && y < rect.bottom();
    }

    private void applyScissor()
    {
        this.flush();
        if (this.scissors.isEmpty())
        {
            GlState.disableScissor();
        }
        else
        {
            ScreenRectangle rect = this.scissors.peekLast();
            GlState.enableScissor(rect.left() * SCALE, (this.height - rect.bottom()) * SCALE,
                rect.width() * SCALE, rect.height() * SCALE);
        }
    }
}
