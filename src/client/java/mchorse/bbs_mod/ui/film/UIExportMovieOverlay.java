package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.utils.EventPropagation;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.joml.Vectors;

import org.joml.Vector2i;

import org.lwjgl.glfw.GLFW;

public class UIExportMovieOverlay extends UIElement
{
    private final UIFilmRecorder recorder;
    private final UIButton cancel;
    private final UIHomeBackground background = new UIHomeBackground();

    public UIExportMovieOverlay(UIFilmRecorder recorder)
    {
        super();

        this.recorder = recorder;
        this.cancel = new UIButton(UIKeys.GENERAL_CANCEL, (b) -> this.recorder.stop());

        this.add(this.cancel);
        this.markContainer();
        this.eventPropagataion(EventPropagation.BLOCK);
        this.noCulling();
    }

    @Override
    protected boolean subKeyPressed(UIContext context)
    {
        if (context.isPressed(GLFW.GLFW_KEY_ESCAPE))
        {
            this.recorder.stop();

            return true;
        }

        return super.subKeyPressed(context);
    }

    @Override
    public void resize()
    {
        super.resize();

        int centerX = this.area.mx();
        int centerY = this.area.my();

        int maxCardW = Math.max(120, Math.min(this.area.w - 80, 420));
        int maxCardH = Math.max(70, Math.min(this.area.h - 180, 236));

        int texW = this.recorder.getPendingWidth();
        int texH = this.recorder.getPendingHeight();
        float aspect = (texW > 0 && texH > 0) ? (texW / (float) texH) : (16F / 9F);

        Vector2i previewSize = Vectors.resize(aspect, maxCardW, maxCardH);
        int cardH = previewSize.y;

        int totalContentH = 14 + 14 + 18 + cardH + 10 + 14 + 6 + 14 + 20;
        int startY = centerY - totalContentH / 2;

        int subtitleY = startY + 14;
        int cardY = subtitleY + 18;
        int infoY = cardY + cardH + 10;
        int barY = infoY + 14;
        int btnY = barY + 6 + 14;

        this.cancel.area.set(centerX - 40, btnY, 80, 20);
    }

    @Override
    public void render(UIContext context)
    {
        /* 1. Atmospheric Home Aurora Background */
        this.background.render(context, this.area);

        int centerX = this.area.mx();
        int centerY = this.area.my();

        int maxCardW = Math.max(120, Math.min(this.area.w - 80, 420));
        int maxCardH = Math.max(70, Math.min(this.area.h - 180, 236));

        int texW = this.recorder.getPendingWidth();
        int texH = this.recorder.getPendingHeight();
        float aspect = (texW > 0 && texH > 0) ? (texW / (float) texH) : (16F / 9F);

        Vector2i previewSize = Vectors.resize(aspect, maxCardW, maxCardH);
        int cardW = previewSize.x;
        int cardH = previewSize.y;

        int totalContentH = 14 + 14 + 18 + cardH + 10 + 14 + 6 + 14 + 20;
        int startY = centerY - totalContentH / 2;

        /* 2. Header: Title & Subtitle */
        IKey title = UIKeys.FILM_EXPORTING_TITLE;
        IKey subtitle = UIKeys.FILM_EXPORTING_SUBTITLE;

        int titleY = startY;
        int subtitleY = titleY + 14;
        String titleStr = title.get();
        String subtitleStr = subtitle.get();

        context.batcher.text(titleStr, centerX - context.batcher.getFont().getWidth(titleStr) / 2, titleY, Colors.ACTIVE, true);
        context.batcher.text(subtitleStr, centerX - context.batcher.getFont().getWidth(subtitleStr) / 2, subtitleY, Colors.LIGHTER_GRAY, true);

        /* 3. Centered Live Frame Preview Card */
        int cardX = centerX - cardW / 2;
        int cardY = subtitleY + 18;

        /* Card drop shadow, dark background & outline */
        context.batcher.dropShadow(cardX - 2, cardY - 2, cardX + cardW + 2, cardY + cardH + 2, 10, Colors.A50, 0);
        context.batcher.box(cardX - 2, cardY - 2, cardX + cardW + 2, cardY + cardH + 2, 0xff101014);
        context.batcher.outline(cardX - 2, cardY - 2, cardX + cardW + 2, cardY + cardH + 2, 0x55ffffff);

        int textureId = this.recorder.getPendingTextureId();

        if (textureId > 0 && texW > 0 && texH > 0)
        {
            /* Render flipped texture to match OpenGL framebuffer orientation */
            context.batcher.texturedBox(textureId, Colors.WHITE, cardX, cardY, cardW, cardH, 0, texH, texW, 0, texW, texH);
        }
        else
        {
            /* Placeholder if no frame texture yet */
            context.batcher.box(cardX, cardY, cardX + cardW, cardY + cardH, 0xff101010);
        }

        /* 4. Progress calculations */
        int totalFrames = Math.max(1, this.recorder.getEnd() - this.recorder.getStart());
        int currentFrame = MathUtils.clamp(this.recorder.editor.getCursor() - this.recorder.getStart(), 0, totalFrames);
        float progress = currentFrame / (float) totalFrames;
        float percent = progress * 100F;

        int remainingSeconds = 0;

        if (this.recorder.isPreparing())
        {
            long remainingMs = Math.max(0L, this.recorder.getStartRecordingAtMs() - System.currentTimeMillis());
            remainingSeconds = (int) Math.ceil(remainingMs / 1000D);
        }
        else
        {
            long elapsedMs = Math.max(1L, System.currentTimeMillis() - this.recorder.getRecordingStartTimeMs());
            float elapsedSec = elapsedMs / 1000F;
            float fps = currentFrame / elapsedSec;

            if (fps > 0.05F)
            {
                remainingSeconds = (int) Math.ceil((totalFrames - currentFrame) / fps);
            }
        }

        int infoY = cardY + cardH + 10;
        int barW = cardW;
        int barX = cardX;

        /* Left: Remaining time, Right: Frame count & percentage */
        IKey remainingKey = UIKeys.FILM_EXPORTING_REMAINING.format(remainingSeconds);
        IKey framesKey = UIKeys.FILM_EXPORTING_FRAMES.format(currentFrame, totalFrames, String.format("%.1f", percent));

        String remStr = remainingKey.get();
        String framesStr = framesKey.get();

        context.batcher.text(remStr, barX, infoY, Colors.WHITE, true);
        context.batcher.text(framesStr, barX + barW - context.batcher.getFont().getWidth(framesStr), infoY, Colors.LIGHTER_GRAY, true);

        /* 5. Progress bar */
        int barY = infoY + 14;
        int barH = 6;

        context.batcher.box(barX, barY, barX + barW, barY + barH, 0x77000000);
        context.batcher.outline(barX, barY, barX + barW, barY + barH, 0x33ffffff);

        int fillW = (int) (barW * MathUtils.clamp(progress, 0F, 1F));

        if (fillW > 0)
        {
            context.batcher.box(barX, barY, barX + fillW, barY + barH, Colors.ACTIVE);
        }

        /* 6. Cancel Button position */
        int btnY = barY + barH + 14;
        this.cancel.area.set(centerX - 40, btnY, 80, 20);

        /* Render child elements (cancel button) */
        super.render(context);
    }
}
