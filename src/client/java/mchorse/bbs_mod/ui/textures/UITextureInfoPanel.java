package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.io.File;

/**
 * Details and metadata panel on the right of the texture browser.
 */
public class UITextureInfoPanel extends UIElement
{
    private static final int PADDING = 8;

    public final UIToggle linear;
    public final UIToggle mipmap;
    public final UIButton edit;
    public final UIIcon copy;
    public final UIIcon openFolder;

    private final UITextureBrowser browser;
    private final UIElement controls;

    private Link link;
    private Texture texture;
    private long fileSize = 0L;

    public UITextureInfoPanel(UITextureBrowser browser)
    {
        this.browser = browser;

        this.linear = new UIToggle(UIKeys.TEXTURES_LINEAR, (b) ->
        {
            if (this.texture != null)
            {
                int filter = b.getValue() ? GL11.GL_LINEAR : GL11.GL_NEAREST;

                if (this.texture.isReallyMipmap())
                {
                    filter = b.getValue() ? GL30.GL_LINEAR_MIPMAP_NEAREST : GL30.GL_NEAREST_MIPMAP_NEAREST;
                }

                this.texture.bind();
                this.texture.setFilter(filter);
            }
        });

        this.mipmap = new UIToggle(UIKeys.TEXTURES_MIPMAP, (b) ->
        {
            if (this.texture != null)
            {
                this.texture.bind();

                if (!this.texture.isMipmap())
                {
                    this.texture.generateMipmap();
                }

                this.texture.setParameter(GL30.GL_TEXTURE_MAX_LEVEL, b.getValue() ? 4 : 0);
            }
        });

        this.edit = new UIButton(UIKeys.GENERAL_EDIT, (b) ->
        {
            if (this.link != null)
            {
                this.browser.openInEditor(this.link);
            }
        });

        this.copy = new UIIcon(Icons.COPY, (b) ->
        {
            if (this.link != null)
            {
                Window.setClipboard(this.link.toString());
            }
        });
        this.copy.tooltip(UIKeys.TEXTURES_COPY, Direction.LEFT);

        this.openFolder = new UIIcon(Icons.FOLDER, (b) ->
        {
            if (this.link != null)
            {
                File file = TextureFiles.file(this.link);

                if (file != null && file.exists())
                {
                    UIUtils.openFolder(file.isDirectory() ? file : file.getParentFile());
                }
            }
        });
        this.openFolder.tooltip(UIKeys.TEXTURE_OPEN_FOLDER, Direction.LEFT);

        UIElement buttonsRow = UI.row(4, this.copy, this.openFolder);
        buttonsRow.h(20);

        this.controls = UI.column(4, 0, this.linear, this.mipmap, this.edit, buttonsRow);
        this.controls.relative(this).x(PADDING).y(1F, -PADDING).w(1F, -PADDING * 2).anchorY(1F);

        this.add(this.controls);
    }

    public void set(Link link)
    {
        if (link != null && (link.path.isEmpty() || link.path.endsWith("/") || !TextureFiles.isTexture(link)))
        {
            link = null;
        }

        this.link = link;
        this.texture = null;
        this.fileSize = 0L;

        if (link != null)
        {
            Texture tex = BBSModClient.getTextures().getTexture(link);

            if (tex != null && tex != BBSModClient.getTextures().getError())
            {
                this.texture = tex;
                this.texture.bind();
                this.linear.setValue(this.texture.isLinear());
                this.mipmap.setValue(this.texture.isReallyMipmap());
            }

            File file = TextureFiles.file(link);

            if (file != null && file.exists())
            {
                this.fileSize = file.length();
            }
        }
    }

    @Override
    public void render(UIContext context)
    {
        int outline = 0x18ffffff;
        int bg = 0x28000000;

        context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), bg);
        context.batcher.box(this.area.x, this.area.y, this.area.x + 1, this.area.ey(), outline);

        FontRenderer font = context.batcher.getFont();

        if (this.link != null && !this.link.path.isEmpty() && !this.link.path.endsWith("/") && TextureFiles.isTexture(this.link))
        {
            String name = StringUtils.fileName(this.link.path);
            int previewPadding = PADDING;
            int previewX = this.area.x + previewPadding;
            int previewY = this.area.y + previewPadding + 20;
            int previewW = this.area.w - previewPadding * 2;
            int previewH = Math.min(previewW, this.area.h - 170);

            /* Title */
            context.batcher.textShadow(name, previewX, this.area.y + previewPadding, Colors.WHITE);

            /* Big preview box */
            if (previewH > 30)
            {
                context.batcher.box(previewX, previewY, previewX + previewW, previewY + previewH, 0x38000000);
                context.batcher.outline(previewX, previewY, previewX + previewW, previewY + previewH, 0x20ffffff, 1);

                if (this.texture != null)
                {
                    int tw = Math.max(1, this.texture.width);
                    int th = Math.max(1, this.texture.height);
                    float scale = Math.min((previewW - 8) / (float) tw, (previewH - 8) / (float) th);
                    int fw = Math.max(1, Math.round(tw * scale));
                    int fh = Math.max(1, Math.round(th * scale));
                    int fx = previewX + (previewW - fw) / 2;
                    int fy = previewY + (previewH - fh) / 2;

                    context.batcher.iconArea(Icons.CHECKBOARD, fx, fy, fw, fh);
                    context.batcher.fullTexturedBox(this.texture, fx, fy, fw, fh);
                }
            }

            /* Info specs */
            int infoY = previewY + previewH + 8;

            if (this.texture != null)
            {
                String dim = this.texture.width + " x " + this.texture.height + " px";

                context.batcher.textShadow(dim, previewX, infoY, Colors.LIGHTEST_GRAY);
                infoY += font.getHeight() + 4;
            }

            if (this.fileSize > 0)
            {
                String size = formatFileSize(this.fileSize);

                context.batcher.textShadow(size, previewX, infoY, Colors.GRAY);
            }

            this.controls.setVisible(true);
        }
        else
        {
            int cy = this.area.y + (this.area.h - 100) / 2;

            context.batcher.sizedIcon(Icons.IMAGE, Colors.GRAY, this.area.mx() - 16, cy, 32, 32);
            context.batcher.textShadow(UIKeys.TEXTURE_NO_DATA.get(), this.area.mx() - font.getWidth(UIKeys.TEXTURE_NO_DATA.get()) / 2, cy + 38, Colors.GRAY);
            this.controls.setVisible(false);
        }

        super.render(context);
    }

    private static String formatFileSize(long bytes)
    {
        if (bytes < 1024)
        {
            return bytes + " B";
        }
        else if (bytes < 1024 * 1024)
        {
            return String.format("%.1f KB", bytes / 1024.0);
        }
        else
        {
            return String.format("%.1f MB", bytes / (1024.0 * 1024.0));
        }
    }
}
