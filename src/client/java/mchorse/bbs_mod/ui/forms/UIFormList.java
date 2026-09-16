package mchorse.bbs_mod.ui.forms;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.forms.FormCategories;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.sections.FormSection;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.forms.categories.UIFormCategory;
import mchorse.bbs_mod.ui.forms.categories.UIFormSection;
import mchorse.bbs_mod.ui.forms.categories.UIRecentFormCategory;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.render.DiffuseLighting;

import org.joml.Matrix3f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.ArrayList;
import java.util.List;

public class UIFormList extends UIElement
{
    public static final int TOP_BAR_H = 24;
    public static final int SEARCH_ICON_W = 18;

    public IUIFormList palette;

    public UIScrollView forms;
    public UIElement bar;
    public UIElement actions;
    public UITextbox search;
    public UIIcon edit;
    public UIIcon close;

    public final List<UIFormSection> sections = new ArrayList<>();
    public final List<UIFormCategory> categories = new ArrayList<>();
    private UIFormCategory recent;

    private long lastUpdate;
    private int lastScroll;

    public UIFormList(IUIFormList palette)
    {
        this.palette = palette;

        this.forms = UI.scrollView(0, 8);
        this.forms.scroll.cancelScrolling();

        this.bar = new UIElement();
        this.bar.relative(this).x(0).y(0).w(1F).h(TOP_BAR_H);

        this.search = new UITextbox(100, this::search).placeholder(UIKeys.FORMS_LIST_SEARCH);
        this.search.noBorder().background(false);
        this.search.relative(this.bar)
            .x(0.5F, SEARCH_ICON_W / 2).y(0.5F)
            .w(320)
            .h(18)
            .anchor(0.5F, 0.5F);

        this.actions = new UIElement();
        this.actions.relative(this.bar).x(1F, -94).y(0.5F).anchor(0F, 0.5F).w(88).h(18).row(4).height(18);

        this.edit = new UIIcon(Icons.EDIT, this::edit);
        this.edit.tooltip(UIKeys.FORMS_LIST_EDIT, Direction.BOTTOM);
        this.edit.wh(18, 18);

        this.close = new UIIcon(Icons.CLOSE, this::close);
        this.close.wh(18, 18);

        this.actions.add(this.edit, this.close);

        this.bar.add(new UIRenderable(this::renderTopBarBackground), this.search, this.actions);
        this.forms.relative(this).x(0).y(TOP_BAR_H + 4).w(1F).h(1F, -(TOP_BAR_H + 4));

        this.add(this.forms, this.bar);

        this.search.keys().register(Keys.FORMS_FOCUS, this::focusSearch);

        this.markContainer();
        this.setupForms(BBSModClient.getFormCategories());
    }

    private void renderTopBarBackground(UIContext context)
    {
        /* Top bar surface ground with blur / aurora effect */
        if (BBSSettings.isSurfaceBlur())
        {
            UIHomeBackground.renderAuroraSurface(context, this.bar.area);
        }
        else
        {
            int topBg = 0xff14141a;
            context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.y + TOP_BAR_H, topBg);
        }

        int outline = BBSSettings.outlineFor(BBSSettings.surfaceDark());
        context.batcher.box(this.area.x, this.area.y + TOP_BAR_H - 1, this.area.ex(), this.area.y + TOP_BAR_H, outline);

        /* Left side: Selected Morph Name & ID (exact two informations from original UI) */
        FontRenderer font = context.batcher.getFont();
        Form selected = this.getSelected();
        int leftX = this.area.x + 10;
        int centerY = this.area.y + TOP_BAR_H / 2;

        if (selected != null)
        {
            String displayName = selected.getDisplayName();
            String formId = selected.getFormId();

            context.batcher.icon(Icons.POSE, Colors.WHITE, leftX, centerY - 8);
            context.batcher.textShadow(displayName, leftX + 22, this.area.y + 2, Colors.WHITE);
            context.batcher.textShadow(formId, leftX + 22, this.area.y + 12, Colors.LIGHTEST_GRAY);
        }
        else
        {
            context.batcher.icon(Icons.POSE, Colors.setA(Colors.WHITE, 0.35F), leftX, centerY - 8);
            context.batcher.textShadow("No Morph", leftX + 22, centerY - font.getHeight() / 2, Colors.setA(Colors.WHITE, 0.35F));
        }

        /* Center: Search field chrome */
        int sx = this.search.area.x - SEARCH_ICON_W;
        int sy = this.search.area.y;
        int ex = this.search.area.ex();
        int ey = this.search.area.ey();
        int searchBg = BBSSettings.isSurfaceBlur() ? 0x2e000000 : BBSSettings.surfaceRecessed();

        context.batcher.box(sx, sy, ex, ey, searchBg);
        context.batcher.outline(sx, sy, ex, ey, this.search.isFocused()
            ? BBSSettings.primaryColor(Colors.A100)
            : BBSSettings.outlineFor(searchBg));
        context.batcher.icon(Icons.SEARCH, Colors.setA(Colors.WHITE, 0.5F), sx + 3, (sy + ey) / 2, 0F, 0.5F);
    }

    private void focusSearch()
    {
        this.search.clickItself();
    }

    public void setupForms(FormCategories formCategories)
    {
        this.sections.clear();
        this.categories.clear();
        this.forms.removeAll();

        for (FormSection section : formCategories.getSections())
        {
            if (section.getCategories().isEmpty())
            {
                continue;
            }

            UIFormSection uiSection = new UIFormSection(section, this);

            this.sections.add(uiSection);
            this.forms.add(uiSection);

            for (UIFormCategory card : uiSection.getCards())
            {
                this.categories.add(card);

                if (card instanceof UIRecentFormCategory)
                {
                    this.recent = card;
                }
            }
        }

        if (!this.sections.isEmpty())
        {
            this.sections.get(this.sections.size() - 1).marginBottom(40);
        }

        this.resize();
        this.lastUpdate = formCategories.getLastUpdate();
    }

    public void closeOtherDrawers(UIFormSection activeSection)
    {
        for (UIFormSection section : this.sections)
        {
            if (section != activeSection)
            {
                section.closeDrawer();
            }
        }
    }

    private void search(String query)
    {
        query = query.trim();

        for (UIFormCategory category : this.categories)
        {
            category.search(query);
        }

        for (UIFormSection section : this.sections)
        {
            section.setVisible(section.hasVisibleCards());
            section.updateLayout();
        }

        this.resize();
    }

    private void edit(UIIcon b)
    {
        this.palette.toggleEditor();
    }

    private void close(UIIcon b)
    {
        this.palette.exit();
    }

    public void selectCategory(UIFormCategory category, Form form, boolean notify)
    {
        this.deselect();

        category.selected = form;

        if (notify)
        {
            this.palette.accept(form);
        }
    }

    public void deselect()
    {
        for (UIFormCategory category : this.categories)
        {
            category.selected = null;
        }
    }

    public UIFormCategory getSelectedCategory()
    {
        for (UIFormCategory category : this.categories)
        {
            if (category.selected != null)
            {
                return category;
            }
        }

        return null;
    }

    public Form getSelected()
    {
        UIFormCategory category = this.getSelectedCategory();

        return category == null ? null : category.selected;
    }

    public void setSelected(Form form)
    {
        boolean found = false;

        this.deselect();

        for (UIFormCategory category : this.categories)
        {
            int index = category.category.getForms().indexOf(form);

            if (index == -1)
            {
                category.selected = null;
            }
            else
            {
                found = true;
                category.select(category.category.getForms().get(index), false);

                if (category.section != null && !category.section.isCategoryActive(category))
                {
                    category.section.toggleCategory(category);
                }
            }
        }

        if (!found && form != null && this.recent != null)
        {
            Form copy = FormUtils.copy(form);

            this.recent.category.addForm(copy);
            this.recent.select(copy, false);

            if (this.recent.section != null && !this.recent.section.isCategoryActive(this.recent))
            {
                this.recent.section.toggleCategory(this.recent);
            }
        }
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (context.mouseButton == 0 && this.area.isInside(context))
        {
            this.deselect();
            this.palette.accept(null);
            return true;
        }

        return super.subMouseClicked(context);
    }

    @Override
    public void render(UIContext context)
    {
        FormCategories formCategories = BBSModClient.getFormCategories();

        if (this.lastScroll >= 0)
        {
            this.forms.scroll.scrollTo(this.lastScroll);
            this.lastScroll = -1;
        }

        if (this.lastUpdate != formCategories.getLastUpdate())
        {
            this.lastScroll = (int) this.forms.scroll.getScroll();

            Form selected = this.getSelected();

            this.setupForms(formCategories);
            this.setSelected(selected);
        }

        DiffuseLighting.method_34742();

        super.render(context);

        DiffuseLighting.disableGuiDepthLighting();
    }
}
