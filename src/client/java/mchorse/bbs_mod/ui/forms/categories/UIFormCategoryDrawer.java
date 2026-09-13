package mchorse.bbs_mod.ui.forms.categories;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.forms.UIFormList;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;

public class UIFormCategoryDrawer extends UIElement
{
    public static final int TILE_W = 70;
    public static final int TILE_H = 104;
    public static final int GAP = 6;
    public static final int HEADER_H = 26;

    public UIFormList list;
    public UIFormCategory category;

    private boolean open;
    private float progress;
    private long lastTime;
    private int hoveredIndex = -1;

    public UIFormCategoryDrawer(UIFormList list)
    {
        this.list = list;

        this.h(0);
        this.setVisible(false);
    }

    public boolean isOpen()
    {
        return this.open;
    }

    public UIFormCategory getCategory()
    {
        return this.category;
    }

    public int getTargetHeight()
    {
        if (this.category == null)
        {
            return 0;
        }

        List<Form> forms = this.category.getForms();

        if (forms.isEmpty())
        {
            return 0;
        }

        int availableW = Math.max(100, this.area.w - 20);
        int perRow = Math.max(1, (availableW + GAP) / (TILE_W + GAP));
        int totalRows = (forms.size() + perRow - 1) / perRow;

        return HEADER_H + totalRows * (TILE_H + GAP) + 4;
    }

    public void open(UIFormCategory category)
    {
        this.category = category;
        this.open = true;
        this.setVisible(true);
        this.lastTime = System.currentTimeMillis();
    }

    public void close()
    {
        this.open = false;
        this.lastTime = System.currentTimeMillis();
    }

    public void toggle(UIFormCategory category)
    {
        if (this.open && this.category == category)
        {
            this.close();
        }
        else
        {
            this.open(category);
        }
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (!this.open || this.progress <= 0.05F || this.category == null)
        {
            return super.subMouseClicked(context);
        }

        if (this.area.isInside(context))
        {
            List<Form> forms = this.category.getForms();
            int availableW = Math.max(100, this.area.w - 20);
            int perRow = Math.max(1, (availableW + GAP) / (TILE_W + GAP));
            int contentW = perRow * TILE_W + (perRow - 1) * GAP;
            int startX = this.area.x + 10 + Math.max(0, (availableW - contentW) / 2);

            for (int i = 0; i < forms.size(); i++)
            {
                int col = i % perRow;
                int row = i / perRow;

                int tx = startX + col * (TILE_W + GAP);
                int ty = this.area.y + HEADER_H + row * (TILE_H + GAP);

                if (context.mouseX >= tx && context.mouseX < tx + TILE_W &&
                    context.mouseY >= ty && context.mouseY < ty + TILE_H)
                {
                    Form form = forms.get(i);

                    if (context.mouseButton == 0)
                    {
                        this.category.select(form, true);
                        return true;
                    }
                    else if (context.mouseButton == 1)
                    {
                        this.category.selected = form;
                        return this.category.subMouseClicked(context);
                    }
                }
            }

            if (context.mouseButton == 0)
            {
                this.category.select(null, true);
                return true;
            }

            if (context.mouseButton == 1)
            {
                return this.category.subMouseClicked(context);
            }

            return true;
        }

        return super.subMouseClicked(context);
    }

    @Override
    public void render(UIContext context)
    {
        long now = System.currentTimeMillis();
        float dt = this.lastTime == 0 ? 0.016F : Math.min(0.1F, (now - this.lastTime) / 220F);
        this.lastTime = now;

        if (this.open)
        {
            this.progress = Math.min(1.0F, this.progress + dt);
        }
        else
        {
            this.progress = Math.max(0.0F, this.progress - dt);

            if (this.progress <= 0.0F)
            {
                this.setVisible(false);
                this.category = null;
            }
        }

        /* Smooth Hermite S-curve */
        float eased = this.progress * this.progress * (3.0F - 2.0F * this.progress);
        int targetH = this.getTargetHeight();
        int currentH = (int) (targetH * eased);

        if (this.area.h != currentH)
        {
            this.h(currentH);

            UIElement parent = this.getParentContainer();

            if (parent != null)
            {
                parent.resize();
            }
        }

        if (currentH <= 2 || this.category == null)
        {
            return;
        }

        int primary = BBSSettings.primaryColor.get();

        context.batcher.clip(this.area, context);

        /* Render Drawer Surface: Aurora blur if enabled, solid opaque dark if disabled */
        if (BBSSettings.isSurfaceBlur())
        {
            UIHomeBackground.renderAuroraSurface(context, this.area);
        }
        else
        {
            context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), 0xff14141a);
        }

        /* Completely colored single outline */
        context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), Colors.A100 | primary, 1);

        /* Drawer Header */
        FontRenderer font = context.batcher.getFont();
        String title = this.category.category.getProcessedTitle();
        List<Form> forms = this.category.getForms();
        String countStr = "(" + forms.size() + ")";

        context.batcher.textCard(title, this.area.x + 10, this.area.y + 7, Colors.WHITE, 0);
        context.batcher.textShadow(countStr, this.area.x + 14 + font.getWidth(title), this.area.y + 8, Colors.setA(Colors.WHITE, 0.55F));

        /* Render Form Tiles in a grid */
        int outline = BBSSettings.outlineFor(BBSSettings.surfaceRecessed());
        int availableW = Math.max(100, this.area.w - 20);
        int perRow = Math.max(1, (availableW + GAP) / (TILE_W + GAP));
        int contentW = perRow * TILE_W + (perRow - 1) * GAP;
        int startX = this.area.x + 10 + Math.max(0, (availableW - contentW) / 2);

        this.hoveredIndex = -1;

        for (int i = 0; i < forms.size(); i++)
        {
            int col = i % perRow;
            int row = i / perRow;

            int tx = startX + col * (TILE_W + GAP);
            int ty = this.area.y + HEADER_H + row * (TILE_H + GAP);

            if (ty + TILE_H < this.area.y || ty > this.area.ey())
            {
                continue;
            }

            Form form = forms.get(i);
            boolean isSelected = this.category.selected == form;
            boolean isHovered = context.mouseX >= tx && context.mouseX < tx + TILE_W &&
                context.mouseY >= ty && context.mouseY < ty + TILE_H;

            if (isHovered)
            {
                this.hoveredIndex = i;
            }

            /* Tile background: Aurora / subtle translucent if blur enabled, solid dark if blur disabled */
            int tileBg = isSelected
                ? (Colors.A25 | primary)
                : (isHovered ? (0x30000000 | primary) : (BBSSettings.isSurfaceBlur() ? 0x22000000 : 0xff101016));

            context.batcher.box(tx, ty, tx + TILE_W, ty + TILE_H, tileBg);

            int tileBorder = isSelected
                ? (Colors.A100 | primary)
                : (isHovered ? BBSSettings.primaryColor(Colors.A50) : outline);

            context.batcher.outline(tx, ty, tx + TILE_W, ty + TILE_H, tileBorder, 1);

            /* Render 3D Model / Form Preview */
            context.batcher.clip(tx + 1, ty + 1, TILE_W - 2, TILE_H - 2, context);
            FormUtilsClient.renderUI(form, context, tx, ty, tx + TILE_W, ty + TILE_H);
            context.batcher.unclip(context);
        }

        context.batcher.unclip(context);

        /* Tooltip for hovered item */
        if (this.hoveredIndex >= 0 && this.hoveredIndex < forms.size())
        {
            Form form = forms.get(this.hoveredIndex);
            String name = form.getDisplayName();

            if (name != null && !name.isEmpty())
            {
                int col = this.hoveredIndex % perRow;
                int row = this.hoveredIndex / perRow;

                int tx = startX + col * (TILE_W + GAP);
                int ty = this.area.y + HEADER_H + row * (TILE_H + GAP);

                int tooltipX = tx + TILE_W / 2 - font.getWidth(name) / 2;
                int tooltipY = ty + TILE_H + 4;

                if (tooltipY + font.getHeight() + 4 > this.area.ey())
                {
                    tooltipY = ty - font.getHeight() - 4;
                }

                context.batcher.textCard(name, tooltipX, tooltipY, Colors.WHITE, Colors.A75);
            }
        }
    }
}
