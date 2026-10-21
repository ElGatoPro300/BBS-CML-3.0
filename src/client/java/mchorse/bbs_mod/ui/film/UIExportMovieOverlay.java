package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.utils.TimeUtils;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.utils.EventPropagation;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.TimeUtilsClient;
import mchorse.bbs_mod.utils.colors.Colors;

import org.lwjgl.glfw.GLFW;

public class UIExportMovieOverlay extends UIElement
{
    private final UIFilmRecorder recorder;
    private final UIButton cancel;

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
        UIContext context = this.getContext();
        if (context != null && context.batcher != null)
        {
            this.updateLayout(context.batcher.getFont());
        }
    }

    private ExportMovieLayout updateLayout(FontRenderer font)
    {
        int totalTicks = Math.max(1, this.recorder.getEnd() - this.recorder.getStart());
        int currentTick = MathUtils.clamp(this.recorder.editor.getCursor() - this.recorder.getStart(), 0, totalTicks);
        String remaining = UIKeys.FILM_EXPORTING_REMAINING.format(
            TimeUtilsClient.formatTime(this.getRemainingSeconds(currentTick, totalTicks) * 20D)).get();
        String progress = UIKeys.FILM_EXPORTING_PROGRESS.format(TimeUtils.formatTime(currentTick),
            TimeUtilsClient.formatTime(totalTicks), String.format("%.1f", currentTick * 100F / totalTicks)).get();
        ExportMovieLayout layout = ExportMovieLayout.measure(this.area, font,
            this.recorder.getPendingWidth(), this.recorder.getPendingHeight(),
            UIKeys.FILM_EXPORTING_TITLE.get(), UIKeys.FILM_EXPORTING_SUBTITLE.get(), remaining, progress);
        this.cancel.area.copy(layout.cancel());

        return layout;
    }

    private int getRemainingSeconds(int currentTick, int totalTicks)
    {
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
            float ticksPerSecond = currentTick / elapsedSec;

            if (ticksPerSecond > 0.05F)
            {
                remainingSeconds = (int) Math.ceil((totalTicks - currentTick) / ticksPerSecond);
            }
        }

        return remainingSeconds;
    }

    @Override
    public void render(UIContext context)
    {
        if (BBSSettings.isSurfaceBlur())
        {
            UIHomeBackground.renderAuroraSurface(context, this.area);
        }
        else
        {
            this.area.render(context.batcher, BBSSettings.surfaceDark());
        }

        ExportMovieLayout layout = this.updateLayout(context.batcher.getFont());
        this.renderText(context, layout.title(), layout.lineHeight(), Colors.ACTIVE, 0.5F);
        this.renderText(context, layout.subtitle(), layout.lineHeight(), Colors.LIGHTER_GRAY, 0.5F);
        this.renderPreview(context, layout.preview());
        this.renderText(context, layout.remaining(), layout.lineHeight(), Colors.WHITE, 0F);
        this.renderText(context, layout.progress(), layout.lineHeight(), Colors.LIGHTER_GRAY, 1F);

        Area bar = layout.bar();
        bar.render(context.batcher, 0x77000000);
        context.batcher.outline(bar.x, bar.y, bar.ex(), bar.ey(), 0x33ffffff);
        int totalTicks = Math.max(1, this.recorder.getEnd() - this.recorder.getStart());
        float progress = MathUtils.clamp((this.recorder.editor.getCursor() - this.recorder.getStart()) / (float) totalTicks, 0F, 1F);
        int fillWidth = (int) (bar.w * progress);
        if (fillWidth > 0)
        {
            context.batcher.box(bar.x, bar.y, bar.x + fillWidth, bar.ey(), Colors.ACTIVE);
        }

        super.render(context);
    }

    private void renderText(UIContext context, ExportMovieLayout.TextBlock block, int lineHeight, int color, float anchor)
    {
        int y = block.area().y;
        for (String line : block.lines())
        {
            float x = block.area().x + (block.area().w - context.batcher.getFont().getWidth(line)) * anchor;
            context.batcher.text(line, x, y, color, true);
            y += lineHeight;
        }
    }

    private void renderPreview(UIContext context, Area card)
    {
        if (card.w <= 0 || card.h <= 0) return;
        context.batcher.dropShadow(card.x - 2, card.y - 2, card.ex() + 2, card.ey() + 2, 10, Colors.A50, 0);
        context.batcher.box(card.x - 2, card.y - 2, card.ex() + 2, card.ey() + 2, BBSSettings.surfaceRecessed());
        context.batcher.outline(card.x - 2, card.y - 2, card.ex() + 2, card.ey() + 2, 0x55ffffff);
        int texture = this.recorder.getPendingTextureId();
        int width = this.recorder.getPendingWidth();
        int height = this.recorder.getPendingHeight();
        if (texture > 0 && width > 0 && height > 0)
        {
            /* Flip the framebuffer texture without changing its aspect ratio. */
            context.batcher.texturedBox(texture, Colors.WHITE, card.x, card.y, card.w, card.h, 0, height, width, 0, width, height);
        }
        else
        {
            card.render(context.batcher, BBSSettings.surfaceRecessed());
        }
    }
}
