package mchorse.bbs_mod.ui.forms.categories;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.forms.UIFormList;
import mchorse.bbs_mod.ui.forms.library.UIFormLibraryGrid;
import mchorse.bbs_mod.ui.forms.library.UIFormLibraryGrid.Entry;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.context.UIContextMenu;
import mchorse.bbs_mod.ui.utils.animation.Easing;
import mchorse.bbs_mod.ui.utils.animation.UIAnimation;
import mchorse.bbs_mod.ui.utils.animation.UIAnimations;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.List;

public class UIFormCategoryDrawer extends UIElement
{
    public static final int HEADER_H = 26;

    public final UIFormList list;
    public final UIFormLibraryGrid grid;
    public final UIAnimation animation = new UIAnimation(UIAnimations.DURATION, Easing.HERMITE);
    public UIFormCategory category;

    private final List<Entry> entries = new ArrayList<>();

    public UIFormCategoryDrawer(UIFormList list)
    {
        this.list = list;
        this.grid = new UIFormLibraryGrid(list, this::getEntries, false);
        this.grid.relative(this).xy(10, HEADER_H).w(1F, -20);
        this.add(this.grid);
        this.h(0);
        this.setVisible(false);
    }

    private List<Entry> getEntries()
    {
        List<Form> forms = this.category == null ? List.of() : this.category.getForms();
        boolean changed = forms.size() != this.entries.size();

        for (int i = 0; !changed && i < forms.size(); i++)
        {
            changed = forms.get(i) != this.entries.get(i).form() || this.entries.get(i).category() != this.category;
        }

        if (changed)
        {
            this.entries.clear();

            for (Form form : forms)
            {
                this.entries.add(new Entry(this.category, form));
            }
        }

        return this.entries;
    }

    public boolean isOpen()
    {
        return this.animation.isForward();
    }

    public UIFormCategory getCategory()
    {
        return this.category;
    }

    public int getTargetHeight()
    {
        return this.category == null ? 0 : HEADER_H + this.grid.targetHeight() + 4;
    }

    public void open(UIFormCategory category)
    {
        this.category = category;
        this.animation.forward();
        this.setVisible(true);
    }

    public void close()
    {
        this.animation.backward();
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (!this.isOpen() || this.category == null || !this.area.isInside(context))
        {
            return false;
        }

        if (context.mouseButton == 1)
        {
            this.category.select(null, false);
            return this.mouseClickedContextMenu(context);
        }

        return true;
    }

    @Override
    public UIContextMenu createContextMenu(UIContext context)
    {
        return this.category == null ? null : this.category.createContextMenu(context);
    }

    @Override
    protected IUIElement childrenMouseClicked(UIContext context)
    {
        return this.isOpen() && this.area.isInside(context) ? super.childrenMouseClicked(context) : null;
    }

    @Override
    public void render(UIContext context)
    {
        float eased = this.animation.update();

        if (this.animation.isClosed())
        {
            this.setVisible(false);
            this.category = null;
        }

        int currentH = (int) (this.getTargetHeight() * eased);

        this.grid.h(this.grid.targetHeight());
        this.grid.resize();

        if (this.area.h != currentH)
        {
            this.h(currentH);
            this.list.forms.resize();
        }

        if (currentH <= 2 || this.category == null)
        {
            return;
        }

        context.batcher.clip(this.area, context);

        if (BBSSettings.isSurfaceBlur())
        {
            UIHomeBackground.renderAuroraSurface(context, this.area);
        }
        else
        {
            context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), BBSSettings.surfaceRecessed());
        }

        context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), BBSSettings.primaryColor(Colors.A100));
        String title = context.batcher.getFont().limitToWidth(this.category.category.getProcessedTitle(), this.area.w - 60);

        context.batcher.textCard(title, this.area.x + 10, this.area.y + 7, Colors.WHITE, 0);
        context.batcher.textShadow("(" + this.getEntries().size() + ")", this.area.ex() - 42, this.area.y + 8, Colors.LIGHTEST_GRAY);
        super.render(context);
        context.batcher.unclip(context);
    }
}
