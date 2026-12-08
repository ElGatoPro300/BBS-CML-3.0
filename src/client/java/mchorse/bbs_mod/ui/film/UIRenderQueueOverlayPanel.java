package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.RenderQueue;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIMessageOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIWindowOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.FFMpegUtils;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.joml.Vectors;

import org.joml.Vector2i;

import java.util.List;

/**
 * CML 3.0 batch render queue window: persistent session queue with numbered reorderable cards,
 * live export viewport preview, export settings summary, FFmpeg readiness badge, and batch launch.
 */
public class UIRenderQueueOverlayPanel extends UIWindowOverlayPanel
{
    private static final int PADDING = 8;
    private static final int GAP = 6;
    private static final int TOOLBAR_H = 22;
    private static final int CARD_H = 38;
    private static final int SUMMARY_H = 42;
    private static final int FOOTER_H = 26;
    private static final int READY_COLOR = 0xff3fd477;
    private static final int REMOVE_COLOR = 0xffe85d5d;

    private final UIFilmPanel panel;
    private final RenderQueue queue;
    private final boolean ffmpegReady;

    private final UIButton addButton;
    private final UIIcon addCurrentButton;
    private final UIIcon clearButton;
    private final UIScrollView queueScroll;
    private final UILabel emptyLabel;
    private final UIElement previewArea;
    private final UIElement summaryCard;
    private final UIElement queueCountBadge;
    private final UIButton renderButton;

    public UIRenderQueueOverlayPanel(UIFilmPanel panel)
    {
        super(UIKeys.RENDER_QUEUE_TITLE);

        this.resizable(560, 360);

        this.panel = panel;
        this.queue = panel.getRenderQueue();
        this.ffmpegReady = FFMpegUtils.checkFFMPEG();

        UIIcon folderIcon = new UIIcon(Icons.FOLDER, (b) -> UIUtils.openFolder(BBSRendering.getVideoFolder()));
        folderIcon.tooltip(UIKeys.RENDER_QUEUE_OPEN_FOLDER, Direction.BOTTOM);
        this.icons.addBefore(this.close, folderIcon);
        this.icons.resize();

        /* Left column: Queue manager */
        UIElement leftCol = new UIElement();
        leftCol.relative(this.content).xy(PADDING, PADDING).w(0.42F, -(PADDING + GAP / 2)).h(1F, -PADDING * 2);

        UIElement toolbar = new UIElement();
        toolbar.relative(leftCol).xy(0, 0).w(1F).h(TOOLBAR_H);

        this.addButton = new UIButton(UIKeys.RENDER_QUEUE_ADD, (b) -> this.openFilmPicker())
        {
            @Override
            protected void renderSkin(UIContext context)
            {
                boolean hover = this.area.isInside(context);
                int primary = Colors.A100 | BBSSettings.primaryColor.get();
                int bg = Colors.setA(primary, hover ? 0.36F : 0.24F);
                int border = Colors.setA(primary, hover ? 0.95F : 0.65F);

                this.area.render(context.batcher, bg);
                context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), border);

                FontRenderer font = context.batcher.getFont();
                String text = font.limitToWidth(this.label.get(), Math.max(20, this.area.w - 28));
                int totalW = 16 + 4 + font.getWidth(text);
                int startX = this.area.mx() - totalW / 2;

                context.batcher.icon(Icons.ADD, Colors.WHITE, startX, this.area.my() - 8);
                context.batcher.textShadow(text, startX + 20, this.area.my() - font.getHeight() / 2, Colors.WHITE);
            }
        };
        this.addButton.relative(toolbar).xy(0, 0).w(1F, -48).h(TOOLBAR_H);

        this.addCurrentButton = new UIIcon(Icons.FILM, (b) -> this.addCurrentFilm());
        this.addCurrentButton.tooltip(UIKeys.RENDER_QUEUE_ADD_CURRENT, Direction.BOTTOM);
        this.addCurrentButton.relative(toolbar).x(1F, -44).y(1).wh(20, 20);

        this.clearButton = new UIIcon(Icons.REMOVE, (b) -> this.clearQueue());
        this.clearButton.tooltip(UIKeys.RENDER_QUEUE_CLEAR, Direction.BOTTOM);
        this.clearButton.iconColor(REMOVE_COLOR);
        this.clearButton.relative(toolbar).x(1F, -20).y(1).wh(20, 20);

        toolbar.add(this.addButton, this.addCurrentButton, this.clearButton);

        this.queueScroll = new UIScrollView();
        this.queueScroll.column(GAP).vertical().stretch().scroll().padding(6);
        this.queueScroll.scroll.scrollSpeed = CARD_H * 2;
        this.queueScroll.relative(leftCol).xy(0, TOOLBAR_H + GAP).w(1F).h(1F, -(TOOLBAR_H + GAP));

        this.emptyLabel = UI.label(UIKeys.RENDER_QUEUE_EMPTY).labelAnchor(0.5F, 0.5F).color(Colors.LIGHTEST_GRAY);
        this.emptyLabel.relative(this.queueScroll).xy(10, 0).w(1F, -20).h(1F);

        leftCol.add(toolbar, this.queueScroll, this.emptyLabel);

        /* Right column: Live export preview + summary + launch */
        UIElement rightCol = new UIElement();
        rightCol.relative(this.content).x(0.42F, GAP / 2).y(PADDING).w(0.58F, -(PADDING + GAP / 2)).h(1F, -PADDING * 2);

        this.previewArea = new UIElement();
        this.previewArea.relative(rightCol).xy(0, 0).w(1F).h(1F, -(SUMMARY_H + FOOTER_H + GAP * 2));

        this.summaryCard = new ExportSummaryCard();
        this.summaryCard.relative(rightCol).x(0).y(1F, -(SUMMARY_H + FOOTER_H + GAP)).w(1F).h(SUMMARY_H);

        UIElement footer = new UIElement();
        footer.relative(rightCol).x(0).y(1F, -FOOTER_H).w(1F).h(FOOTER_H);

        this.queueCountBadge = new QueueCountBadge();
        this.queueCountBadge.relative(footer).xy(0, 0).w(1F, -166).h(FOOTER_H);

        this.renderButton = new UIButton(UIKeys.RENDER_QUEUE_RENDER, (b) -> this.startRender())
        {
            @Override
            protected void renderSkin(UIContext context)
            {
                boolean enabled = !UIRenderQueueOverlayPanel.this.queue.isEmpty();
                boolean hover = enabled && this.area.isInside(context);
                int primary = Colors.A100 | BBSSettings.primaryColor.get();
                int bg = enabled ? Colors.setA(primary, hover ? 0.52F : 0.36F) : 0x1a000000;
                int border = enabled ? Colors.setA(primary, 0.95F) : 0x26ffffff;

                this.area.render(context.batcher, bg);
                context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), border);

                FontRenderer font = context.batcher.getFont();
                int size = UIRenderQueueOverlayPanel.this.queue.size();
                String text = size > 0
                    ? this.label.get() + " (" + size + ")"
                    : this.label.get();
                int totalW = 16 + 4 + font.getWidth(text);
                int startX = this.area.mx() - totalW / 2;
                int fg = enabled ? Colors.WHITE : Colors.GRAY;

                context.batcher.icon(Icons.PLAY, fg, startX, this.area.my() - 8);
                context.batcher.textShadow(text, startX + 20, this.area.my() - font.getHeight() / 2, fg);
            }
        };
        this.renderButton.relative(footer).x(1F, -160).y(0).wh(160, FOOTER_H);

        footer.add(this.queueCountBadge, this.renderButton);
        rightCol.add(this.previewArea, this.summaryCard, footer);

        this.content.add(leftCol, rightCol);
        this.rebuildQueueCards();
    }

    private String getCurrentFilmId()
    {
        Film data = this.panel.getData();

        return data == null ? "" : data.getId();
    }

    private void openFilmPicker()
    {
        UIFilmPickerOverlayPanel picker = new UIFilmPickerOverlayPanel(
            this.queue.getNames(),
            this.getCurrentFilmId(),
            (name) ->
            {
                if (this.queue.add(name))
                {
                    this.rebuildQueueCards();
                }
            },
            (name) ->
            {
                if (this.queue.remove(name))
                {
                    this.rebuildQueueCards();
                }
            }
        );

        UIOverlay.addOverlay(this.getContext(), picker, 0.62F, 0.72F);
    }

    private void addCurrentFilm()
    {
        String current = this.getCurrentFilmId();

        if (!current.isEmpty() && this.queue.add(current))
        {
            UIUtils.playClick();
            this.rebuildQueueCards();
        }
    }

    private void clearQueue()
    {
        if (!this.queue.isEmpty())
        {
            UIUtils.playClick();
            this.queue.clear();
            this.rebuildQueueCards();
        }
    }

    private void rebuildQueueCards()
    {
        this.queueScroll.removeAll();

        List<String> names = this.queue.getNames();

        for (int i = 0; i < names.size(); i++)
        {
            this.queueScroll.add(new QueueCard(names.get(i), i, names.size()));
        }

        String current = this.getCurrentFilmId();

        this.addCurrentButton.setEnabled(!current.isEmpty() && !this.queue.contains(current));
        this.clearButton.setEnabled(!names.isEmpty());
        this.renderButton.setEnabled(!names.isEmpty());
        this.emptyLabel.setVisible(names.isEmpty());
        this.queueScroll.resize();
    }

    private void startRender()
    {
        if (this.queue.isEmpty())
        {
            return;
        }

        if (!FFMpegUtils.checkFFMPEG())
        {
            UIOverlay.addOverlay(this.getContext(), new UIMessageOverlayPanel(UIKeys.GENERAL_WARNING, UIKeys.GENERAL_FFMPEG_ERROR_DESCRIPTION));

            return;
        }

        FilmRenderQueueRunner runner = new FilmRenderQueueRunner(this.panel, this.queue);

        this.close();
        runner.start();
    }

    private Area calcPreviewViewport()
    {
        int width = BBSRendering.getVideoWidth();
        int height = BBSRendering.getVideoHeight();

        if (width <= 0 || height <= 0)
        {
            return this.previewArea.area;
        }

        Vector2i size = Vectors.resize(width / (float) height, this.previewArea.area.w - 4, this.previewArea.area.h - 4);
        Area area = new Area();

        area.setSize(size.x, size.y);
        area.setPos(this.previewArea.area.mx() - area.w / 2, this.previewArea.area.my() - area.h / 2);

        return area;
    }

    @Override
    protected void renderBackground(UIContext context)
    {
        super.renderBackground(context);

        this.renderPane(context, this.queueScroll.area.x, this.queueScroll.area.y, this.queueScroll.area.ex(), this.queueScroll.area.ey());

        Area pa = this.previewArea.area;

        context.batcher.box(pa.x, pa.y, pa.ex(), pa.ey(), Colors.A100);
        context.batcher.outline(pa.x, pa.y, pa.ex(), pa.ey(), 0x35ffffff);

        Texture texture = BBSRendering.getTexture();

        if (texture != null && texture.id > 0)
        {
            Area vp = this.calcPreviewViewport();

            context.batcher.flush();
            context.batcher.texturedBox(texture.id, Colors.WHITE, vp.x, vp.y, vp.w, vp.h, 0, texture.height, texture.width, 0, texture.width, texture.height);
        }
        else
        {
            FontRenderer font = context.batcher.getFont();
            String label = UIKeys.RENDER_QUEUE_NO_PREVIEW.get();
            int tw = font.getWidth(label);

            context.batcher.icon(Icons.FILM, Colors.GRAY, pa.mx() - 8, pa.my() - 18);
            context.batcher.text(label, pa.mx() - tw / 2, pa.my() + 4, Colors.GRAY);
        }

        this.renderPreviewBadges(context, pa);
    }

    private void renderPreviewBadges(UIContext context, Area pa)
    {
        FontRenderer font = context.batcher.getFont();
        String resText = BBSRendering.getVideoWidth() + " × " + BBSRendering.getVideoHeight()
            + " · " + BBSSettings.videoSettings.frameRate.get() + " FPS";
        int resW = font.getWidth(resText) + 10;

        context.batcher.box(pa.x + 6, pa.y + 6, pa.x + 6 + resW, pa.y + 20, 0xbb0d121a);
        context.batcher.outline(pa.x + 6, pa.y + 6, pa.x + 6 + resW, pa.y + 20, 0x40ffffff);
        context.batcher.textShadow(resText, pa.x + 11, pa.y + 6 + (14 - font.getHeight()) / 2, Colors.WHITE);

        int statusColor = this.ffmpegReady ? READY_COLOR : REMOVE_COLOR;
        String statusText = (this.ffmpegReady ? UIKeys.RENDER_QUEUE_FFMPEG_READY : UIKeys.RENDER_QUEUE_FFMPEG_MISSING).get();
        int statusW = font.getWidth(statusText) + 10;
        int sx = pa.ex() - statusW - 6;

        context.batcher.box(sx, pa.y + 6, sx + statusW, pa.y + 20, Colors.setA(statusColor, 0.24F));
        context.batcher.outline(sx, pa.y + 6, sx + statusW, pa.y + 20, Colors.setA(statusColor, 0.75F));
        context.batcher.textShadow(statusText, sx + 5, pa.y + 6 + (14 - font.getHeight()) / 2, Colors.WHITE);
    }

    private final class QueueCard extends UIElement
    {
        private static final int BTN_W = 18;

        private final String filmId;
        private final String title;
        private final String folder;
        private final int index;
        private final int total;
        private final boolean isCurrent;

        private QueueCard(String filmId, int index, int total)
        {
            this.filmId = filmId;
            this.title = UIFilmPickerOverlayPanel.baseNameOf(filmId);
            this.folder = UIFilmPickerOverlayPanel.folderOf(filmId);
            this.index = index;
            this.total = total;
            this.isCurrent = filmId.equals(UIRenderQueueOverlayPanel.this.getCurrentFilmId());
            this.h(CARD_H);
        }

        private int hitButton(UIContext context)
        {
            if (!this.area.isInside(context))
            {
                return -1;
            }

            int removeX = this.area.ex() - BTN_W - 4;
            int downX = removeX - BTN_W - 2;
            int upX = downX - BTN_W - 2;

            if (context.mouseX >= removeX && context.mouseX < removeX + BTN_W)
            {
                return 2;
            }

            if (context.mouseX >= downX && context.mouseX < downX + BTN_W)
            {
                return 1;
            }

            if (context.mouseX >= upX && context.mouseX < upX + BTN_W)
            {
                return 0;
            }

            return -1;
        }

        @Override
        public boolean subMouseClicked(UIContext context)
        {
            if (this.area.isInside(context) && context.mouseButton == 0)
            {
                int btn = this.hitButton(context);

                if (btn == 0 && this.index > 0)
                {
                    if (UIRenderQueueOverlayPanel.this.queue.moveUp(this.filmId))
                    {
                        UIUtils.playClick();
                        UIRenderQueueOverlayPanel.this.rebuildQueueCards();
                    }

                    return true;
                }

                if (btn == 1 && this.index < this.total - 1)
                {
                    if (UIRenderQueueOverlayPanel.this.queue.moveDown(this.filmId))
                    {
                        UIUtils.playClick();
                        UIRenderQueueOverlayPanel.this.rebuildQueueCards();
                    }

                    return true;
                }

                if (btn == 2)
                {
                    if (UIRenderQueueOverlayPanel.this.queue.remove(this.filmId))
                    {
                        UIUtils.playClick();
                        UIRenderQueueOverlayPanel.this.rebuildQueueCards();
                    }

                    return true;
                }
            }

            return super.subMouseClicked(context);
        }

        @Override
        public void render(UIContext context)
        {
            boolean hover = this.area.isInside(context);
            int hoveredBtn = this.hitButton(context);
            int primary = Colors.A100 | BBSSettings.primaryColor.get();
            int bg = hover ? 0x2cffffff : 0x20000000;
            int border = hover ? Colors.setA(primary, 0.70F) : 0x30ffffff;

            this.area.render(context.batcher, bg);
            context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), border);
            context.batcher.box(this.area.x, this.area.y, this.area.x + 3, this.area.ey(), primary);

            FontRenderer font = context.batcher.getFont();
            String orderText = "#" + (this.index + 1);
            int pillW = Math.max(20, font.getWidth(orderText) + 8);
            int pillX = this.area.x + 7;

            context.batcher.box(pillX, this.area.my() - 7, pillX + pillW, this.area.my() + 7, Colors.setA(primary, 0.28F));
            context.batcher.textShadow(orderText, pillX + (pillW - font.getWidth(orderText)) / 2, this.area.my() - font.getHeight() / 2, Colors.WHITE);

            int removeX = this.area.ex() - BTN_W - 4;
            int downX = removeX - BTN_W - 2;
            int upX = downX - BTN_W - 2;

            this.renderMiniButton(context, upX, Icons.ARROW_UP, this.index > 0, hoveredBtn == 0, primary);
            this.renderMiniButton(context, downX, Icons.ARROW_DOWN, this.index < this.total - 1, hoveredBtn == 1, primary);
            this.renderMiniButton(context, removeX, Icons.REMOVE, true, hoveredBtn == 2, REMOVE_COLOR);

            int textX = pillX + pillW + 6;
            int maxW = Math.max(20, upX - textX - 6);
            String sub = this.isCurrent
                ? (this.folder.isEmpty() ? UIKeys.RENDER_QUEUE_CURRENT_BADGE.get() : this.folder + " · " + UIKeys.RENDER_QUEUE_CURRENT_BADGE.get())
                : this.folder;

            if (sub.isEmpty())
            {
                context.batcher.textShadow(font.limitToWidth(this.title, maxW), textX, this.area.my() - font.getHeight() / 2, Colors.WHITE);
            }
            else
            {
                context.batcher.textShadow(font.limitToWidth(this.title, maxW), textX, this.area.y + 6, Colors.WHITE);
                context.batcher.text(font.limitToWidth(sub, maxW), textX, this.area.y + 20, this.isCurrent ? Colors.setA(primary, 1F) : Colors.LIGHTEST_GRAY);
            }
        }

        private void renderMiniButton(UIContext context, int x, Icon icon, boolean enabled, boolean hovered, int hoverColor)
        {
            int y = this.area.my() - 9;

            if (enabled && hovered)
            {
                context.batcher.box(x, y, x + BTN_W, y + 18, Colors.setA(hoverColor, 0.30F));
            }

            int color = !enabled ? 0x44ffffff : (hovered ? hoverColor : Colors.LIGHTER_GRAY);

            context.batcher.icon(icon, color, x + 1, y + 1);
        }
    }

    private final class ExportSummaryCard extends UIElement
    {
        @Override
        public void render(UIContext context)
        {
            UIRenderQueueOverlayPanel.this.renderPane(context, this.area.x, this.area.y, this.area.ex(), this.area.ey());

            FontRenderer font = context.batcher.getFont();
            int colW = Math.max(40, this.area.w / 3);
            boolean audioOn = BBSSettings.videoSettings.audio.get();

            this.renderMetric(
                context, font, this.area.x, colW,
                UIKeys.RENDER_QUEUE_METRIC_RESOLUTION.get(),
                BBSRendering.getVideoWidth() + " × " + BBSRendering.getVideoHeight(),
                Colors.WHITE
            );
            this.renderMetric(
                context, font, this.area.x + colW, colW,
                UIKeys.RENDER_QUEUE_METRIC_FPS.get(),
                BBSSettings.videoSettings.frameRate.get() + " FPS",
                Colors.WHITE
            );
            this.renderMetric(
                context, font, this.area.x + colW * 2, this.area.w - colW * 2,
                UIKeys.RENDER_QUEUE_METRIC_AUDIO.get(),
                (audioOn ? UIKeys.RENDER_QUEUE_AUDIO_ON : UIKeys.RENDER_QUEUE_AUDIO_OFF).get(),
                audioOn ? READY_COLOR : Colors.LIGHTEST_GRAY
            );

            context.batcher.box(this.area.x + colW, this.area.y + 8, this.area.x + colW + 1, this.area.ey() - 8, 0x24ffffff);
            context.batcher.box(this.area.x + colW * 2, this.area.y + 8, this.area.x + colW * 2 + 1, this.area.ey() - 8, 0x24ffffff);
        }

        private void renderMetric(UIContext context, FontRenderer font, int x, int w, String label, String value, int valueColor)
        {
            int maxW = Math.max(20, w - 12);
            String l = font.limitToWidth(label, maxW);
            String v = font.limitToWidth(value, maxW);

            context.batcher.text(l, x + 8, this.area.y + 8, Colors.LIGHTEST_GRAY);
            context.batcher.textShadow(v, x + 8, this.area.y + 22, valueColor);
        }
    }

    private final class QueueCountBadge extends UIElement
    {
        @Override
        public void render(UIContext context)
        {
            FontRenderer font = context.batcher.getFont();
            int count = UIRenderQueueOverlayPanel.this.queue.size();
            String text = UIKeys.RENDER_QUEUE_COUNT.format(count).get();
            int pillW = font.getWidth(text) + 12;
            int y = this.area.my() - 7;
            int accent = count > 0 ? READY_COLOR : Colors.GRAY;

            context.batcher.box(this.area.x, y, this.area.x + pillW, y + 14, Colors.setA(accent, 0.22F));
            context.batcher.outline(this.area.x, y, this.area.x + pillW, y + 14, Colors.setA(accent, 0.60F));
            context.batcher.textShadow(text, this.area.x + 6, y + (14 - font.getHeight()) / 2, Colors.WHITE);
        }
    }
}
