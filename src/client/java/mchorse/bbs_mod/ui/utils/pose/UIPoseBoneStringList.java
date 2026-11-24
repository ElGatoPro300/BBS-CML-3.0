package mchorse.bbs_mod.ui.utils.pose;

import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.bones.UIBoneTreeList;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Bone tree list for {@link UIPoseEditor}: supports hierarchy indentation and tree guides,
 * as well as multi-selection with the default list behavior (Shift = range selection, Ctrl = toggle).
 */
public class UIPoseBoneStringList extends UIBoneTreeList
{
    private static final int MARK_WIDTH = 16;

    private Predicate<String> marked;
    private Consumer<String> toggleMark;
    private IKey emptyMessage;

    public UIPoseBoneStringList(Consumer<List<String>> callback)
    {
        super(callback);

        this.multi();
    }

    public void marking(Predicate<String> marked, Consumer<String> toggle)
    {
        this.marked = marked;
        this.toggleMark = toggle;
    }

    public void emptyMessage(IKey message)
    {
        this.emptyMessage = message;
    }

    @Override
    protected int rowContentX(String element)
    {
        return super.rowContentX(element) + (this.marked == null ? 0 : MARK_WIDTH);
    }

    /** The guide of a row stops before the mark, which is drawn where the guide would end. */
    @Override
    protected int guideEndX(String element)
    {
        return super.rowContentX(element);
    }

    @Override
    protected void renderElementPart(UIContext context, String element, int i, int x, int y, boolean hover, boolean selected)
    {
        super.renderElementPart(context, element, i, x, y, hover, selected);
        if (this.marked == null) return;
        int color = this.marked.test(element) ? Colors.WHITE : Colors.setA(Colors.WHITE, 0.3F);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        /* The mark scrolls with its row and is cut where the content is */
        this.beginRowClip(context, x, y, this.scroll.scrollItemSize, x + this.area.w);
        context.batcher.icon(Icons.CHECKMARK, color, x + super.rowContentX(element) - this.hScrollOffset(), y + (this.scroll.scrollItemSize - MARK_WIDTH) / 2);
        this.endRowClip(context);
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (this.toggleMark != null && context.mouseButton == 0 && this.area.isInside(context) && Window.isShiftPressed())
        {
            int index = this.scroll.getIndex(context.mouseX, context.mouseY);
            String bone = this.getElementAt(index);
            if (bone != null)
            {
                int x = this.area.x + super.rowContentX(bone) - this.hScrollOffset();
                if (context.mouseX >= x && context.mouseX < x + MARK_WIDTH)
                {
                    this.toggleMark.accept(bone);
                    return true;
                }
            }
        }
        return super.subMouseClicked(context);
    }

    @Override
    public void render(UIContext context)
    {
        super.render(context);
        if (this.emptyMessage != null && this.getVisibleList().isEmpty())
        {
            context.batcher.clip(this.area, context);
            context.batcher.wallText(this.emptyMessage.get(), this.area.x + 4, this.area.y + 4, Colors.LIGHTEST_GRAY, Math.max(1, this.area.w - 8));
            context.batcher.unclip(context);
        }
    }
}
