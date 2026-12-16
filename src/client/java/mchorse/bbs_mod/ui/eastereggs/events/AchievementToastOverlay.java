package mchorse.bbs_mod.ui.eastereggs.events;

import mchorse.bbs_mod.eastereggs.EasterEggDefinition;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Minecraft-styled golden pixel-art achievement toast rendered in the top-right
 * corner of the dashboard without blocking user input.
 */
public class AchievementToastOverlay
{
    private static final float ENTER_DURATION = 0.30F;
    private static final float HOLD_DURATION = 3.50F;
    private static final float EXIT_DURATION = 0.35F;
    private static final float TOTAL_DURATION = ENTER_DURATION + HOLD_DURATION + EXIT_DURATION;

    private static final int FRAME_DARK = 0xFF1F0E03;
    private static final int GOLD_WHITE = 0xFFFFFCE0;
    private static final int GOLD_BRIGHT = 0xFFFCDF4B;
    private static final int GOLD_MID = 0xFFE9B115;
    private static final int GOLD_DEEP = 0xFFB06208;
    private static final int GOLD_OUTLINE = 0xFF3E1C04;
    private static final int PANEL_TOP = 0xF2241A0E;
    private static final int PANEL_BOTTOM = 0xF5140E08;

    private final Deque<EasterEggDefinition> queue = new ArrayDeque<>();
    private EasterEggDefinition current;
    private long startNanos;

    public void enqueue(EasterEggDefinition definition)
    {
        if (definition == null)
        {
            return;
        }

        if (this.current == null)
        {
            this.startToast(definition);
        }
        else if (!this.current.id().equals(definition.id()))
        {
            this.queue.addLast(definition);
        }
    }

    public void stop()
    {
        this.current = null;
        this.queue.clear();
    }

    public void render(UIRenderingContext context, int width, int height)
    {
        if (this.current == null)
        {
            return;
        }

        float elapsed = (System.nanoTime() - this.startNanos) / 1_000_000_000F;

        if (elapsed >= TOTAL_DURATION)
        {
            EasterEggDefinition next = this.queue.pollFirst();

            if (next != null)
            {
                this.startToast(next);
                elapsed = 0F;
            }
            else
            {
                this.current = null;

                return;
            }
        }

        float slide = this.computeSlideFactor(elapsed);
        Batcher2D batcher = context.batcher;
        FontRenderer font = batcher.getFont();

        String header = UIKeys.ACHIEVEMENTS_TOAST_HEADER.get();
        String title = L10n.lang(this.current.titleKey()).get();

        int textW = Math.max(font.getWidth(header), font.getWidth(title));
        int toastW = Math.min(width - 20, Math.max(176, 48 + textW + 14));
        int toastH = 38;

        int targetX = width - toastW - 10;
        int hiddenX = width + 8;
        int x = Math.round(hiddenX + (targetX - hiddenX) * slide);
        int y = 26;

        this.drawPixelFrame(batcher, x, y, toastW, toastH);
        this.drawIcon(context, batcher, x + 7, y + 7, 24);

        batcher.textShadow(header, x + 38, y + 8, GOLD_BRIGHT);
        batcher.textShadow(title, x + 38, y + 20, Colors.WHITE);
    }

    private void startToast(EasterEggDefinition definition)
    {
        this.current = definition;
        this.startNanos = System.nanoTime();
        this.playToastSound();
    }

    private void playToastSound()
    {
        Minecraft mc = Minecraft.getInstance();

        if (mc == null || mc.getSoundManager() == null)
        {
            return;
        }

        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_TOAST_IN, 1.0F, 0.75F));
        mc.getSoundManager().play(SimpleSoundInstance.forUI(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.EXPERIENCE_ORB_PICKUP), 1.2F, 0.45F));
    }

    private float computeSlideFactor(float elapsed)
    {
        if (elapsed < ENTER_DURATION)
        {
            float t = Math.max(0F, Math.min(1F, elapsed / ENTER_DURATION));
            float inv = 1F - t;

            return 1F - inv * inv * inv;
        }

        if (elapsed > ENTER_DURATION + HOLD_DURATION)
        {
            float t = Math.max(0F, Math.min(1F, (elapsed - ENTER_DURATION - HOLD_DURATION) / EXIT_DURATION));

            return 1F - t * t;
        }

        return 1F;
    }

    private void drawPixelFrame(Batcher2D batcher, int x, int y, int w, int h)
    {
        int p = 2;
        int ex = x + w;
        int ey = y + h;

        batcher.dropShadow(x, y, ex, ey, 8, Colors.setA(GOLD_DEEP, 0.35F), 0);

        batcher.box(x + p, y, ex - p, ey, FRAME_DARK);
        batcher.box(x, y + p, ex, ey - p, FRAME_DARK);

        batcher.box(x + p, y + p, ex - p, ey - p, GOLD_MID);
        batcher.box(x + p, y + p, ex - p * 2, y + p * 2, GOLD_WHITE);
        batcher.box(x + p, y + p, x + p * 2, ey - p * 2, GOLD_BRIGHT);
        batcher.box(x + p * 2, ey - p * 2, ex - p, ey - p, GOLD_DEEP);
        batcher.box(ex - p * 2, y + p * 2, ex - p, ey - p, GOLD_DEEP);

        batcher.box(x + p * 2, y + p * 2, ex - p * 2, ey - p * 2, GOLD_OUTLINE);
        batcher.gradientVBox(x + p * 2 + 1, y + p * 2 + 1, ex - p * 2 - 1, ey - p * 2 - 1, PANEL_TOP, PANEL_BOTTOM);
    }

    private void drawIcon(UIRenderingContext context, Batcher2D batcher, int ix, int iy, int size)
    {
        batcher.box(ix, iy, ix + size, iy + size, 0xCC120B04);
        batcher.outline(ix, iy, ix + size, iy + size, GOLD_DEEP);

        if (this.current.iconTexture() != null)
        {
            Texture texture = context.getTextures().getTexture(this.current.iconTexture());

            batcher.fullTexturedBox(texture, Colors.WHITE, ix + 2, iy + 2, size - 4, size - 4);
        }
        else
        {
            Icon icon = this.current.iconId() != null ? Icons.ICONS.get(this.current.iconId()) : Icons.FAVORITE;

            if (icon == null)
            {
                icon = Icons.FAVORITE;
            }

            batcher.icon(icon, GOLD_BRIGHT, ix + size * 0.5F, iy + size * 0.5F, 0.5F, 0.5F);
        }
    }
}
