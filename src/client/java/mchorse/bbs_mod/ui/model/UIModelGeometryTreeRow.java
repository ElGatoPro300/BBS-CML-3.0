package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.utils.TreeGuides;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/** Compact outliner row; the imported bone name remains user data. */
final class UIModelGeometryTreeRow extends UIButton
{
    private final UIModelGeometryEditor editor;
    final String bone;
    final int cube;
    private final TreeGuides.Meta meta;

    UIModelGeometryTreeRow(UIModelGeometryEditor editor, String bone, int cube, TreeGuides.Meta meta, IKey label)
    {
        super(label, b -> editor.select(bone, cube));
        this.editor = editor;
        this.bone = bone;
        this.cube = cube;
        this.meta = meta;
        this.h(UIConstants.LIST_ITEM_HEIGHT);
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (this.area.isInside(context))
        {
            if (context.mouseButton == 0 && this.cube < 0 && context.mouseX < this.area.x + 12 + this.meta.depth() * TreeGuides.DEFAULT_INDENT)
            {
                if (this.bone.isEmpty())
                {
                    return true;
                }
                if (!this.editor.session.collapsed.remove(this.bone))
                {
                    this.editor.session.collapsed.add(this.bone);
                }
                this.editor.refill();
                return true;
            }
            if (context.mouseButton == 0)
            {
                this.editor.tree.arm(context, this);
                return true;
            }
            if (context.mouseButton == 1)
            {
                if (this.bone.isEmpty())
                {
                    return true;
                }
                this.editor.select(this.bone, this.cube);
            }
        }
        return super.subMouseClicked(context);
    }

    @Override
    protected void renderSkin(UIContext context)
    {
        boolean selected = !this.bone.isEmpty() && this.bone.equals(this.editor.session.bone) && this.cube == this.editor.session.cube;
        int x = this.area.x + TreeGuides.DEFAULT_PADDING + this.meta.depth() * TreeGuides.DEFAULT_INDENT;
        if (selected)
        {
            context.batcher.gradientHBox(this.area.x, this.area.y, this.area.ex(), this.area.ey(),
                0x80000000 | BBSSettings.primaryColor.get(), 0x80000000 | BBSSettings.secondaryColor.get());
        }
        TreeGuides.render(context.batcher, this.area.x, this.area.y, this.area.h, this.meta, x);
        int color = this.editor.session.locked.contains(this.bone) ? 0xFF8794A6 : selected || this.area.isInside(context) ? 0xFFFFFFFF : 0xFFCCCCCC;
        if (this.editor.session.hidden.contains(this.bone))
        {
            color = 0xFF606977;
        }
        context.batcher.icon(this.bone.isEmpty() ? Icons.FOLDER : this.cube < 0 ? Icons.POSE : Icons.BLOCK, color, x + 10, this.area.y);
        context.batcher.textShadow(context.batcher.getFont().limitToWidth(this.label.get(), this.area.w - (x - this.area.x) - 30), x + 30,
            this.area.y + (this.area.h - context.batcher.getFont().getHeight()) / 2, color);
    }
}
