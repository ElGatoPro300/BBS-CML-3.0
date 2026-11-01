package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.models.editor.ModelGeometryHierarchy;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.utils.UIUtils;

/** Pointer orchestration for native hierarchy moves; document commands own validation and history. */
final class UIModelGeometryTree extends UIScrollView
{
    private final UIModelGeometryEditor editor;
    private UIModelGeometryTreeRow source;
    private UIModelGeometryTreeRow target;
    private int startX;
    private int startY;
    private int edge;
    private boolean dragging;
    private boolean valid;
    private long lastScroll;

    UIModelGeometryTree(UIModelGeometryEditor editor)
    {
        this.editor = editor;
        this.column(2).scroll().vertical().stretch().padding(4);
    }

    void arm(UIContext context, UIModelGeometryTreeRow row)
    {
        this.cancel();
        if (row.bone.isEmpty())
        {
            return;
        }
        this.source = row;
        this.startX = context.mouseX;
        this.startY = context.mouseY - (int) this.scroll.getScroll();
        this.editor.viewport.stop();
    }

    void cancel()
    {
        this.source = this.target = null;
        this.dragging = this.valid = false;
    }

    private boolean locked(String bone)
    {
        MapType groups = this.editor.document().groups();
        for (String current = bone; !current.isEmpty(); current = groups.getMap(current).getString("parent"))
        {
            if (this.editor.session.locked.contains(current))
            {
                return true;
            }
        }
        return false;
    }

    private void update(UIContext context)
    {
        this.target = null;
        this.valid = false;
        if (this.source == null)
        {
            return;
        }
        this.dragging |= Math.abs(context.mouseX - this.startX) + Math.abs(context.mouseY - this.startY) > 5;
        if (!this.dragging || !this.area.isInside(context))
        {
            return;
        }
        int y = context.mouseY + (int) this.scroll.getScroll();
        for (IUIElement child : this.getChildren())
        {
            if (child instanceof UIModelGeometryTreeRow row && row.area.isInside(context.mouseX, y))
            {
                this.target = row;
                int position = y - row.area.y;
                this.edge = row.cube >= 0 ? (position < row.area.h / 2 ? -1 : 1)
                    : position < row.area.h / 4 ? -1 : position >= row.area.h * 3 / 4 ? 1 : 0;
                if (row.bone.isEmpty() || this.source.cube >= 0 && row.cube < 0)
                {
                    this.edge = 0;
                }
                this.valid = !this.locked(this.source.bone) && !this.locked(row.bone);
                if (this.valid)
                {
                    try
                    {
                        ModelGeometryHierarchy.move(this.editor.document().source(), this.source.bone, this.source.cube, row.bone, row.cube, this.edge);
                    }
                    catch (IllegalArgumentException e)
                    {
                        this.valid = false;
                    }
                }
                break;
            }
        }
    }

    @Override
    protected IUIElement childrenMouseReleased(UIContext context)
    {
        if (context.mouseButton != 0 || this.source == null)
        {
            return super.childrenMouseReleased(context);
        }
        this.update(context);
        UIModelGeometryTreeRow source = this.source;
        UIModelGeometryTreeRow target = this.target;
        boolean move = this.dragging && this.valid;
        boolean click = !this.dragging && this.area.isInside(context);
        int edge = this.edge;
        this.cancel();
        context.defer(() ->
        {
            if (move)
            {
                ModelGeometryHierarchy.Selection selection = this.editor.session.commands.move(source.bone, source.cube, target.bone, target.cube, edge);
                this.editor.session.collapsed.remove(selection.bone());
                this.editor.select(selection.bone(), selection.cube());
                UIUtils.playClick();
            }
            else if (click)
            {
                this.editor.select(source.bone, source.cube);
            }
        });
        return this;
    }

    @Override
    public void render(UIContext context)
    {
        this.update(context);
        if (this.dragging && this.area.isInside(context) && System.currentTimeMillis() - this.lastScroll > 30L)
        {
            int direction = context.mouseY < this.area.y + 16 ? -1 : context.mouseY > this.area.ey() - 16 ? 1 : 0;
            this.scroll.setScroll(this.scroll.getScroll() + direction * 6);
            this.lastScroll = System.currentTimeMillis();
        }
        super.render(context);
        if (this.dragging && this.target != null)
        {
            int color = this.valid ? 0xFF3C9FFF : 0xFFFF5555;
            int y = this.target.area.y - (int) this.scroll.getScroll();
            context.batcher.clip(this.area, context);
            if (this.edge == 0)
            {
                context.batcher.outline(this.target.area.x, y, this.target.area.ex(), y + this.target.area.h, color);
            }
            else
            {
                int line = this.edge < 0 ? y : y + this.target.area.h;
                context.batcher.box(this.target.area.x, line - 1, this.target.area.ex(), line + 1, color);
            }
            context.batcher.unclip(context);
            String label = this.source.cube < 0 ? this.source.bone : UIKeys.MODELS_GEOMETRY_CUBE.format(this.source.cube + 1).get();
            context.batcher.textCard(label, context.mouseX + 8, context.mouseY + 8);
        }
    }
}
