package mchorse.bbs_mod.ui.eastereggs.events;

import mchorse.bbs_mod.eastereggs.events.DiscoBarState;
import mchorse.bbs_mod.ui.dashboard.UIMenuBar;
import mchorse.bbs_mod.ui.eastereggs.IEasterEggOverlay;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.utils.colors.Colors;

import java.awt.Color;

/**
 * Brief rainbow shimmer wave across the top menu bar for the Disco Mode easter egg.
 */
public class DiscoBarOverlay implements IEasterEggOverlay
{
    private static final int SEGMENTS = 16;

    private final DiscoBarState state = new DiscoBarState();

    @Override
    public void trigger()
    {
        this.state.trigger(System.nanoTime());
    }

    @Override
    public void stop()
    {
        this.state.stop();
    }

    @Override
    public void render(UIRenderingContext context, int width, int height)
    {
        DiscoBarState.Snapshot snapshot = this.state.sample(System.nanoTime());

        if (snapshot == null || width <= 0)
        {
            return;
        }

        Batcher2D batcher = context.batcher;
        float segW = (float) width / SEGMENTS;
        float barH = UIMenuBar.HEIGHT;
        float alpha = snapshot.alpha() * 0.42F;

        for (int i = 0; i < SEGMENTS; i++)
        {
            float hue1 = (snapshot.phase() + (float) i / SEGMENTS) % 1F;
            float hue2 = (snapshot.phase() + (float) (i + 1) / SEGMENTS) % 1F;

            int c1 = Colors.setA(Color.HSBtoRGB(hue1, 0.9F, 1F), alpha);
            int c2 = Colors.setA(Color.HSBtoRGB(hue2, 0.9F, 1F), alpha);
            float x1 = i * segW;
            float x2 = (i + 1) * segW;

            batcher.gradientHBox(x1, 0F, x2, barH, c1, c2);
        }
    }
}
