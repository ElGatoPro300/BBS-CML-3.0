package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import java.io.File;
import java.util.List;
import java.util.function.Consumer;

/**
 * Quick-find overlay for textures (Ctrl+F in {@code UITexturePicker}), featuring live
 * search, two-line file/folder rows, checkerboard preview, and resolution/file-size metadata.
 */
public final class UITextureFindOverlayPanel extends UIOverlayPanel
{
    private static final int PADDING = 6;
    private static final int GAP = 6;
    private static final int HEADER_CARD_HEIGHT = 36;
    private static final int FOOTER_HEIGHT = 22;
    private static final int META_HEIGHT = 16;

    private final Consumer<String> callback;
    private final TexturePathList pathList;
    private final UISearchList<String> searchList;
    private final UILabel emptyLabel;
    private final UILabel countLabel;
    private final UILabel titleLabel;
    private final UILabel pathLabel;
    private final UILabel metaLabel;
    private final UIIcon copyButton;
    private final UIButton confirmButton;

    private String selectedPath = "";
    private Link selectedLink;
    private Texture previewTexture;
    private long fileSizeBytes;

    public UITextureFindOverlayPanel(List<String> textures, Link current, Consumer<String> callback)
    {
        super(UIKeys.TEXTURE_FIND_TITLE);

        this.resizable(460, 290);
        this.callback = callback;

        UIElement leftPane = new UIElement();
        leftPane.relative(this.content).xy(PADDING, PADDING).w(0.52F, -PADDING - GAP / 2).h(1F, -PADDING * 2);

        UIElement rightPane = new UIElement();
        rightPane.relative(this.content).x(0.52F, GAP / 2).y(PADDING).w(0.48F, -PADDING - GAP / 2).h(1F, -PADDING * 2);

        this.pathList = new TexturePathList(this::onSelectRow, this::confirmSelection);
        this.pathList.background();
        this.pathList.add(textures);
        this.pathList.sort();

        this.searchList = new UISearchList<>(this.pathList);
        this.searchList.label(UIKeys.GENERAL_SEARCH);
        this.searchList.relative(leftPane).xy(0, 0).w(1F).h(1F, -16);

        this.emptyLabel = UI.label(UIKeys.TEXTURE_FIND_EMPTY).labelAnchor(0.5F, 0.5F).color(Colors.LIGHTEST_GRAY);
        this.emptyLabel.relative(this.searchList.list).xy(6, 0).w(1F, -12).h(1F);
        this.emptyLabel.setVisible(textures.isEmpty());

        this.countLabel = UI.label(UIKeys.TEXTURE_FIND_COUNT.format(textures.size())).color(Colors.LIGHTEST_GRAY);
        this.countLabel.relative(leftPane).x(2).y(1F, -13).w(1F, -4).h(12);

        leftPane.add(this.searchList, this.emptyLabel, this.countLabel);

        /* Right pane: selected header card, live checkerboard preview, metadata, confirm */
        UIElement headerCard = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), TextureEditorStyle.recessed());
                context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), TextureEditorStyle.outline());
                super.render(context);
            }
        };
        headerCard.relative(rightPane).xy(0, 0).w(1F).h(HEADER_CARD_HEIGHT);

        this.copyButton = new UIIcon(Icons.COPY, (b) ->
        {
            if (!this.selectedPath.isEmpty())
            {
                Window.setClipboard(this.selectedPath);
            }
        });
        this.copyButton.tooltip(UIKeys.TEXTURES_COPY, Direction.LEFT);
        this.copyButton.relative(headerCard).x(1F, -22).y(8).wh(20, 20);

        this.titleLabel = UI.label(IKey.EMPTY).color(Colors.WHITE);
        this.titleLabel.relative(headerCard).xy(8, 6).w(1F, -32).h(12);

        this.pathLabel = UI.label(IKey.EMPTY).color(Colors.LIGHTEST_GRAY);
        this.pathLabel.relative(headerCard).xy(8, 19).w(1F, -32).h(12);

        headerCard.add(this.titleLabel, this.pathLabel, this.copyButton);

        UIElement previewBox = new TexturePreviewBox();
        previewBox.relative(rightPane).xy(0, HEADER_CARD_HEIGHT + 6).w(1F).h(1F, -(HEADER_CARD_HEIGHT + META_HEIGHT + FOOTER_HEIGHT + 16));

        this.metaLabel = UI.label(IKey.EMPTY).color(Colors.LIGHTEST_GRAY);
        this.metaLabel.relative(rightPane).x(2).y(1F, -(FOOTER_HEIGHT + META_HEIGHT + 4)).w(1F, -4).h(META_HEIGHT);

        this.confirmButton = new UIButton(UIKeys.GENERAL_OK, (b) -> this.confirmSelection());
        this.confirmButton.relative(rightPane).x(0).y(1F, -FOOTER_HEIGHT).w(1F).h(FOOTER_HEIGHT);

        rightPane.add(headerCard, previewBox, this.metaLabel, this.confirmButton);
        this.content.add(leftPane, rightPane);

        if (current != null)
        {
            String currentStr = current.toString();

            if (this.pathList.getList().contains(currentStr))
            {
                this.pathList.setCurrentScroll(currentStr);
                this.setSelectedPath(currentStr);
            }
        }

        if (this.selectedPath.isEmpty() && !this.pathList.getList().isEmpty())
        {
            this.pathList.setIndex(0);
            this.setSelectedPath(this.pathList.getCurrentFirst());
        }
        else if (this.selectedPath.isEmpty())
        {
            this.setSelectedPath("");
        }
    }

    @Override
    protected void onAdd(UIElement parent)
    {
        super.onAdd(parent);

        this.getContext().focus(this.searchList.search);
    }

    @Override
    public boolean subKeyPressed(UIContext context)
    {
        if (context.isPressed(InputCodes.KEY_ENTER) && !this.selectedPath.isEmpty())
        {
            this.confirmSelection();

            return true;
        }

        return super.subKeyPressed(context);
    }

    @Override
    public void render(UIContext context)
    {
        int visible = this.pathList.getList().size();

        this.emptyLabel.setVisible(visible == 0);
        this.countLabel.label = UIKeys.TEXTURE_FIND_COUNT.format(visible);

        super.render(context);
    }

    private void onSelectRow(List<String> values)
    {
        if (values != null && !values.isEmpty())
        {
            this.setSelectedPath(values.get(0));
        }
    }

    private void setSelectedPath(String path)
    {
        this.selectedPath = path == null ? "" : path;
        this.selectedLink = this.selectedPath.isEmpty() ? null : Link.create(this.selectedPath);
        this.previewTexture = null;
        this.fileSizeBytes = 0L;

        if (this.selectedLink != null)
        {
            this.titleLabel.label = IKey.constant(StringUtils.fileName(this.selectedLink.path));
            this.pathLabel.label = IKey.constant(this.selectedPath);
            this.previewTexture = BBSModClient.getTextures().getTexture(this.selectedLink);

            File file = TextureFiles.file(this.selectedLink);

            if (file != null && file.exists())
            {
                this.fileSizeBytes = file.length();
            }
        }
        else
        {
            this.titleLabel.label = UIKeys.TEXTURE_FIND_SELECT_HINT;
            this.pathLabel.label = IKey.EMPTY;
        }

        this.updateMetaLabel();
        this.confirmButton.setEnabled(!this.selectedPath.isEmpty());
        this.copyButton.setEnabled(!this.selectedPath.isEmpty());
    }

    private void updateMetaLabel()
    {
        if (this.previewTexture == null || this.previewTexture.width <= 0 || this.previewTexture.height <= 0)
        {
            this.metaLabel.label = IKey.EMPTY;

            return;
        }

        StringBuilder sb = new StringBuilder();

        sb.append(this.previewTexture.width).append(" x ").append(this.previewTexture.height).append(" px");

        if (this.fileSizeBytes > 0L)
        {
            sb.append("  ·  ").append(formatBytes(this.fileSizeBytes));
        }

        this.metaLabel.label = IKey.constant(sb.toString());
    }

    private void confirmSelection()
    {
        if (this.selectedPath.isEmpty())
        {
            return;
        }

        if (this.callback != null)
        {
            this.callback.accept(this.selectedPath);
        }

        this.close();
    }

    private static String formatBytes(long bytes)
    {
        if (bytes < 1024L)
        {
            return bytes + " B";
        }

        if (bytes < 1024L * 1024L)
        {
            return String.format("%.1f KB", bytes / 1024D);
        }

        return String.format("%.2f MB", bytes / (1024D * 1024D));
    }

    private final class TexturePreviewBox extends UIElement
    {
        @Override
        public void render(UIContext context)
        {
            int x = this.area.x;
            int y = this.area.y;
            int w = this.area.w;
            int h = this.area.h;

            context.batcher.box(x, y, x + w, y + h, TextureEditorStyle.recessed());

            Texture texture = UITextureFindOverlayPanel.this.previewTexture;

            if (texture != null && texture.getParent() != null)
            {
                texture = texture.getParent().getTexture((int) context.getTick());
            }

            if (texture != null && texture.width > 0 && texture.height > 0)
            {
                float scale = Math.min((w - 12) / (float) texture.width, (h - 12) / (float) texture.height);
                int drawW = Math.max(1, Math.round(texture.width * scale));
                int drawH = Math.max(1, Math.round(texture.height * scale));
                int drawX = x + (w - drawW) / 2;
                int drawY = y + (h - drawH) / 2;

                context.batcher.iconArea(Icons.CHECKBOARD, drawX, drawY, drawW, drawH);
                context.batcher.fullTexturedBox(texture, drawX, drawY, drawW, drawH);
                UITextureFindOverlayPanel.this.updateMetaLabel();
            }
            else
            {
                String hint = UIKeys.TEXTURE_FIND_SELECT_HINT.get();
                FontRenderer font = context.batcher.getFont();
                int tw = font.getWidth(hint);

                context.batcher.textShadow(hint, this.area.mx() - tw / 2, this.area.my() - font.getHeight() / 2, Colors.LIGHTEST_GRAY);
            }

            context.batcher.outline(x, y, x + w, y + h, TextureEditorStyle.outline());
        }
    }

    private static final class TexturePathList extends UIStringList
    {
        private static final long DOUBLE_CLICK_MS = 320L;

        private final Runnable onDoubleClick;
        private int lastClickedIndex = -1;
        private long lastClickMs;

        private TexturePathList(Consumer<List<String>> callback, Runnable onDoubleClick)
        {
            super(callback);

            this.onDoubleClick = onDoubleClick;
            this.scroll.scrollItemSize = 30;
        }

        @Override
        public boolean subMouseClicked(UIContext context)
        {
            int idx = this.scroll.getIndex(context.mouseX, context.mouseY);
            boolean clicked = super.subMouseClicked(context);

            if (clicked && context.mouseButton == 0 && this.area.isInside(context) && idx >= 0 && idx < this.list.size())
            {
                long now = System.currentTimeMillis();

                if (idx == this.lastClickedIndex && now - this.lastClickMs <= DOUBLE_CLICK_MS)
                {
                    this.lastClickedIndex = -1;

                    if (this.onDoubleClick != null)
                    {
                        this.onDoubleClick.run();
                    }
                }
                else
                {
                    this.lastClickedIndex = idx;
                    this.lastClickMs = now;
                }
            }

            return clicked;
        }

        @Override
        protected void renderElementPart(UIContext context, String element, int i, int x, int y, boolean hover, boolean selected)
        {
            FontRenderer font = context.batcher.getFont();
            int slash = element.lastIndexOf('/');
            int colon = element.indexOf(':');
            String fileName = slash >= 0 ? element.substring(slash + 1) : (colon >= 0 ? element.substring(colon + 1) : element);
            String folder = slash >= 0 ? element.substring(0, slash) : (colon >= 0 ? element.substring(0, colon) : "");
            int maxW = Math.max(20, this.area.w - 14);

            context.batcher.textShadow(font.limitToWidth(fileName, maxW), x + 6, y + 4, hover || selected ? Colors.HIGHLIGHT : Colors.WHITE);
            context.batcher.textShadow(font.limitToWidth(folder, maxW), x + 6, y + 16, Colors.LIGHTEST_GRAY);
        }
    }
}
