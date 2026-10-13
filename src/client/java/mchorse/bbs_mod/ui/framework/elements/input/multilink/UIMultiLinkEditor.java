package mchorse.bbs_mod.ui.framework.elements.input.multilink;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UICanvasEditor;
import mchorse.bbs_mod.ui.textures.UITextureBrowserTabs;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.resources.FilteredLink;

import com.mojang.blaze3d.opengl.GlProgram;
import com.mojang.blaze3d.opengl.GlStateManager;

import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;

/**
 * Multi-skin canvas editor with modern glass styling and layer controls.
 */
public class UIMultiLinkEditor extends UICanvasEditor
{
    public final UITexturePicker picker;
    public FilteredLink link;

    /* Top navigation bar */
    public final UIElement topBar;
    public final UIIcon back;
    public final UIIcon close;

    /* Properties sidebar */
    public final UIScrollView properties;
    public final UIColor color;
    public final UITrackpad scale;
    public final UIToggle scaleToLargest;
    public final UITrackpad shiftX;
    public final UITrackpad shiftY;
    public final UITrackpad pixelate;
    public final UIToggle erase;
    public final UIToggle autoSize;
    public final UITrackpad sizeW;
    public final UITrackpad sizeH;
    public final UITrackpad brightness;

    private final UIHomeBackground homeBackground = new UIHomeBackground();

    public UIMultiLinkEditor(UITexturePicker picker)
    {
        super();

        this.picker = picker;

        /* 1. Top Bar */
        this.topBar = new UIElement();
        this.topBar.relative(this).x(0).y(0).w(1F).h(UITextureBrowserTabs.TABS_HEIGHT);

        this.back = new UIIcon(Icons.ARROW_LEFT, (b) -> this.picker.toggleEditor());
        this.back.tooltip(L10n.lang("bbs.ui.textures.browser.up"), Direction.BOTTOM);
        this.back.relative(this.topBar).x(4).y(1).wh(UITextureBrowserTabs.TABS_HEIGHT - 2, UITextureBrowserTabs.TABS_HEIGHT - 2);

        this.close = new UIIcon(Icons.CLOSE, (b) -> this.picker.close());
        this.close.tooltip(UIKeys.GENERAL_CLOSE, Direction.BOTTOM);
        this.close.relative(this.topBar).x(1F, -(UITextureBrowserTabs.TABS_HEIGHT + 2)).y(1).wh(UITextureBrowserTabs.TABS_HEIGHT - 2, UITextureBrowserTabs.TABS_HEIGHT - 2);

        this.topBar.add(this.back, this.close);

        /* 2. Floating properties panel */
        this.properties = new UIScrollView();
        this.properties.relative(this).x(1F, -164).y(UITextureBrowserTabs.TABS_HEIGHT + 6).w(158).h(1F, -(UITextureBrowserTabs.TABS_HEIGHT + 48));
        this.properties.column(4).vertical().stretch().padding(6);

        this.color = new UIColor((value) -> this.link.color = value).withAlpha();
        this.color.direction(Direction.LEFT).tooltip(UIKeys.TEXTURE_EDITOR_COLOR);

        this.scale = new UITrackpad((value) -> this.link.scale = value.floatValue());
        this.scale.limit(0).metric();
        this.scaleToLargest = new UIToggle(UIKeys.TEXTURE_EDITOR_SCALE_TO_LARGEST, (toggle) -> this.link.scaleToLargest = toggle.getValue());

        this.shiftX = new UITrackpad((value) -> this.link.shiftX = value.intValue());
        this.shiftX.integer();
        this.shiftY = new UITrackpad((value) -> this.link.shiftY = value.intValue());
        this.shiftY.integer();

        this.pixelate = new UITrackpad((value) -> this.link.pixelate = value.intValue());
        this.pixelate.integer().limit(1);
        this.erase = new UIToggle(UIKeys.TEXTURE_EDITOR_ERASE, (toggle) -> this.link.erase = toggle.getValue());
        this.erase.tooltip(UIKeys.TEXTURE_EDITOR_ERASE_TOOLTIP, Direction.TOP);

        this.autoSize = new UIToggle(UIKeys.TEXTURE_EDITOR_AUTO_SIZE, (toggle) ->
        {
            this.link.autoSize = toggle.getValue();
            this.resizeCanvas();
        });
        this.autoSize.tooltip(UIKeys.TEXTURE_EDITOR_AUTO_SIZE_TOOLTIP);

        this.sizeW = new UITrackpad((value) ->
        {
            this.link.sizeW = value.intValue();
            this.resizeCanvas();
        });
        this.sizeW.integer().limit(0).tooltip(UIKeys.TEXTURE_EDITOR_SIZE_W);

        this.sizeH = new UITrackpad((value) ->
        {
            this.link.sizeH = value.intValue();
            this.resizeCanvas();
        });
        this.sizeH.integer().limit(0).tooltip(UIKeys.TEXTURE_EDITOR_SIZE_H);

        this.properties.add(this.color);
        this.properties.add(UI.label(UIKeys.TEXTURE_EDITOR_SCALE).background(), this.scale, this.scaleToLargest);
        this.properties.add(UI.label(UIKeys.TEXTURE_EDITOR_SHIFT).background(), this.shiftX, this.shiftY);
        this.properties.add(UI.label(UIKeys.TEXTURE_EDITOR_PIXELATE).background(), this.pixelate, this.erase);
        this.properties.add(UI.label(UIKeys.TEXTURE_EDITOR_CUSTOM_SIZE).background(), this.autoSize, this.sizeW, this.sizeH);

        /* 3. Brightness trackpad */
        this.brightness = new UITrackpad();
        this.brightness.limit(0, 1).setValue(0.7);
        this.brightness.tooltip(UIKeys.TEXTURES_VIEWER_BRIGHTNESS, Direction.TOP);
        this.brightness.relative(this).x(1F, -164).y(1F, -34).w(158).h(20);

        /* Replace default UICanvasEditor editor element with properties */
        this.editor.removeFromParent();
        this.add(this.topBar, this.properties, this.brightness);
    }

    public void resetView()
    {
        int w = 0;
        int h = 0;

        for (FilteredLink child : this.picker.multiLink.children)
        {
            Texture texture = BBSModClient.getTextures().getTexture(child.path);

            w = Math.max(w, child.getWidth(texture.width));
            h = Math.max(h, child.getHeight(texture.height));
        }

        this.setSize(w, h);
        this.color.picker.removeFromParent();
    }

    private void resizeCanvas()
    {
        int w = 0;
        int h = 0;

        for (FilteredLink child : this.picker.multiLink.children)
        {
            try
            {
                Texture texture = BBSModClient.getTextures().getTexture(child.path);

                w = Math.max(w, child.getWidth(texture.width));
                h = Math.max(h, child.getHeight(texture.height));
            }
            catch (Exception ignored)
            {}
        }

        if (w != this.getWidth() || h != this.getHeight())
        {
            this.setSize(w, h);
        }
    }

    public void close()
    {
        this.color.picker.removeFromParent();
    }

    public void setLink(FilteredLink link)
    {
        this.link = link;

        this.color.setColor(link.color);
        this.scale.setValue(link.scale);
        this.scaleToLargest.setValue(link.scaleToLargest);
        this.shiftX.setValue(link.shiftX);
        this.shiftY.setValue(link.shiftY);

        this.pixelate.setValue(link.pixelate);
        this.erase.setValue(link.erase);

        this.autoSize.setValue(link.autoSize);
        this.sizeW.setValue(link.sizeW);
        this.sizeH.setValue(link.sizeH);
    }

    @Override
    protected void startDragging(UIContext context)
    {
        super.startDragging(context);

        if (this.mouse == 0)
        {
            this.lastT = this.link.shiftX;
            this.lastV = this.link.shiftY;
        }
    }

    @Override
    protected void dragging(UIContext context)
    {
        super.dragging(context);

        if (this.dragging && this.mouse == 0 && this.link != null)
        {
            double dx = (context.mouseX - this.lastX) / this.scaleX.getZoom();
            double dy = (context.mouseY - this.lastY) / this.scaleY.getZoom();

            if (Window.isShiftPressed()) dx = 0;
            if (Window.isCtrlPressed()) dy = 0;

            this.link.shiftX = (int) (dx) + (int) this.lastT;
            this.link.shiftY = (int) (dy) + (int) this.lastV;

            this.shiftX.setValue(this.link.shiftX);
            this.shiftY.setValue(this.link.shiftY);
        }
    }

    @Override
    protected boolean shouldDrawCanvas(UIContext context)
    {
        return this.picker.multiLink != null;
    }

    @Override
    protected void renderBackground(UIContext context)
    {
        if (BBSSettings.isSurfaceBlur())
        {
            UIHomeBackground.renderAuroraSurface(context, this.area);
        }
        else
        {
            this.area.render(context.batcher, BBSSettings.surfaceDark());
        }
    }

    @Override
    protected void renderCheckboard(UIContext context, Area area)
    {
        int brightnessVal = (int) (this.brightness.getValue() * 255);
        int checkColor = Colors.setA(brightnessVal << 16 | brightnessVal << 8 | brightnessVal, 1F);

        context.batcher.iconArea(Icons.CHECKBOARD, checkColor, area.x, area.y, area.w, area.h);
    }

    @Override
    protected void renderCanvasFrame(UIContext context)
    {
        for (FilteredLink child : this.picker.multiLink.children)
        {
            Texture texture = context.render.getTextures().getTexture(child.path);

            int ow = texture.width;
            int oh = texture.height;
            int ww = ow;
            int hh = oh;

            if (child.scaleToLargest)
            {
                ww = this.w;
                hh = this.h;
            }
            else if (child.scale != 1)
            {
                ww = (int) (ww * child.scale);
                hh = (int) (hh * child.scale);
            }

            if (ww > 0 && hh > 0)
            {
                Area area = this.calculate(-this.w / 2 + child.shiftX, -this.h / 2 + child.shiftY, -this.w / 2 + child.shiftX + ww, -this.h / 2 + child.shiftY + hh);
                boolean needsMultLinkShader = child.pixelate > 1 || child.erase;

                if (needsMultLinkShader)
                {
                    GlProgram program = BBSShaders.getMultiLink();
                    if (program != null && program.getProgramId() > 0)
                    {
                        BBSShaders.withProgram(program, prog ->
                        {
                            int sizeLoc = GL20.glGetUniformLocation(prog.getProgramId(), "Size");
                            if (sizeLoc != -1)
                            {
                                GL20.glUniform2f(sizeLoc, (float) ow, (float) oh);
                            }
                            int filtersLoc = GL20.glGetUniformLocation(prog.getProgramId(), "Filters");
                            if (filtersLoc != -1)
                            {
                                GL20.glUniform4f(filtersLoc, (float) child.pixelate, child.erase ? 1F : 0F, 0F, 0F);
                            }
                        });
                    }

                    GlStateManager._activeTexture(GL13.GL_TEXTURE3);
                    GlStateManager._bindTexture(context.render.getTextures().getTexture(Icons.ATLAS).id);
                    GlStateManager._activeTexture(GL13.GL_TEXTURE0);

                    context.batcher.texturedBox(() -> BBSShaders.multiLinkPipeline, texture.id, child.color, area.x, area.y, area.w, area.h, 0, 0, texture.width, texture.height, texture.width, texture.height);
                }
                else
                {
                    context.batcher.texturedBox(texture.id, child.color, area.x, area.y, area.w, area.h, 0, 0, texture.width, texture.height, texture.width, texture.height);
                }

                if (child == this.picker.currentFiltered)
                {
                    context.batcher.outline(area.x, area.y, area.ex(), area.ey(), BBSSettings.primaryColor.get());
                }
            }
        }
    }

    @Override
    protected void renderForeground(UIContext context)
    {
        super.renderForeground(context);

        FontRenderer font = context.batcher.getFont();
        int outline = BBSSettings.outlineFor(BBSSettings.surfaceDark());

        /* 1. Top bar background and header line */
        int topBg = 0x28000000;
        context.batcher.box(this.topBar.area.x, this.topBar.area.y, this.topBar.area.ex(), this.topBar.area.ey(), topBg);
        context.batcher.box(this.topBar.area.x, this.topBar.area.ey() - 1, this.topBar.area.ex(), this.topBar.area.ey(), outline);

        String layerName = this.link != null && this.link.path != null ? StringUtils.fileName(this.link.path.path) : "Layer";
        String title = UIKeys.TEXTURE_MULTISKIN.get() + " › " + layerName;
        int titleY = this.topBar.area.y + (this.topBar.area.h - font.getHeight()) / 2 + 1;

        context.batcher.textShadow(title, this.topBar.area.x + 28, titleY, Colors.WHITE);

        /* 2. Floating properties glass card background */
        Area propArea = this.properties.area;
        int glassBg = 0xee14161f;

        context.batcher.box(propArea.x, propArea.y, propArea.ex(), propArea.ey(), glassBg);
        context.batcher.box(propArea.x, propArea.y, propArea.ex(), propArea.ey(), outline);

        /* 3. Bottom left canvas HUD info */
        String resolution = this.w + "×" + this.h;
        int hudY = this.area.ey() - 14;

        context.batcher.textShadow(resolution, this.area.x + 8, hudY, Colors.LIGHTEST_GRAY);
    }
}
