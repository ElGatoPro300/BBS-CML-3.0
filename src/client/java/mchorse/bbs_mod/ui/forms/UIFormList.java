package mchorse.bbs_mod.ui.forms;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.locks.AssetLockClient;
import mchorse.bbs_mod.collab.locks.AssetLockType;
import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.collab.permissions.BbsOpDomain;
import mchorse.bbs_mod.forms.FormCategories;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.categories.UserFormCategory;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.library.LibraryOrder;
import mchorse.bbs_mod.forms.sections.FormSection;
import mchorse.bbs_mod.forms.sections.UserFormSection;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.platform.WorldLights;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.forms.categories.UIFormCategory;
import mchorse.bbs_mod.ui.forms.categories.UIFormSection;
import mchorse.bbs_mod.ui.forms.categories.UIRecentFormCategory;
import mchorse.bbs_mod.ui.forms.library.FormCategoryDragController;
import mchorse.bbs_mod.ui.forms.library.FormLibraryDragController;
import mchorse.bbs_mod.ui.forms.library.UIFormLibraryGrid;
import mchorse.bbs_mod.ui.forms.library.UIFormLibraryGrid.Entry;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import com.mojang.blaze3d.platform.Lighting;

import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class UIFormList extends UIElement
{
    public static final int TOP_BAR_H = 24;
    public static final int SEARCH_ICON_W = 18;

    public IUIFormList palette;

    public UIScrollView forms;
    public UIElement bar;
    public UIElement actions;
    public UITextbox search;
    public UIIcon addCategory;
    public UIIcon toggleCategoryOrderLock;
    public UIIcon edit;
    public UIIcon close;

    public final List<UIFormSection> sections = new ArrayList<>();
    public final List<UIFormCategory> categories = new ArrayList<>();
    private UIFormCategory recent;
    private boolean categoryOrderUnlocked;
    public final FormLibraryDragController drag = new FormLibraryDragController(this);
    public final FormCategoryDragController categoryDrag = new FormCategoryDragController(this);
    public final UIFormLibraryGrid results;
    private final List<Entry> matches = new ArrayList<>();

    private long lastUpdate;
    private int lastScroll;

    public UIFormList(IUIFormList palette)
    {
        this.palette = palette;

        this.forms = new UIFormListScroll();
        this.forms.column(0).vertical().stretch().scroll().padding(8);
        this.forms.scroll.cancelScrolling();
        this.results = new UIFormLibraryGrid(this, () -> this.matches, true);
        this.results.setVisible(false);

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

        this.addCategory = new UIIcon(Icons.ADD, (button) -> this.createCategory(null));
        this.addCategory.tooltip(UIKeys.FORMS_CATEGORIES_CONTEXT_ADD_CATEGORY, Direction.BOTTOM);
        this.addCategory.wh(18, 18);
        this.toggleCategoryOrderLock = new UIIcon(() -> this.categoryOrderUnlocked ? Icons.UNLOCKED : Icons.LOCKED, (button) -> this.toggleCategoryOrderLock());
        this.toggleCategoryOrderLock.tooltip(UIKeys.FORMS_LIST_TOGGLE_CATEGORY_ORDER_LOCK, Direction.BOTTOM);
        this.toggleCategoryOrderLock.wh(18, 18);
        this.actions.add(this.addCategory, this.toggleCategoryOrderLock, this.edit, this.close);

        this.bar.add(new UIRenderable(this::renderTopBarBackground), this.search, this.actions);
        this.forms.relative(this).x(0).y(TOP_BAR_H + 4).w(1F).h(1F, -(TOP_BAR_H + 4));

        this.add(this.forms, this.bar);

        this.search.keys().register(Keys.FORMS_FOCUS, this::focusSearch);

        this.markContainer();
        this.setupForms(BBSModClient.getFormCategories());
    }

    public boolean isCategoryOrderUnlocked()
    {
        return this.categoryOrderUnlocked;
    }

    private void toggleCategoryOrderLock()
    {
        this.categoryOrderUnlocked = !this.categoryOrderUnlocked;
        this.categoryDrag.cancel();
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
            context.batcher.box(this.bar.area.x, this.bar.area.y, this.bar.area.ex(), this.bar.area.y + TOP_BAR_H, topBg);
        }

        int outline = BBSSettings.outlineFor(BBSSettings.surfaceDark());
        context.batcher.box(this.bar.area.x, this.bar.area.y + TOP_BAR_H - 1, this.bar.area.ex(), this.bar.area.y + TOP_BAR_H, outline);

        /* Left side: Selected Morph Name & ID (exact two informations from original UI) */
        FontRenderer font = context.batcher.getFont();
        Form selected = this.getSelected();
        int leftX = this.bar.area.x + 10;
        int centerY = this.bar.area.y + TOP_BAR_H / 2;

        if (selected != null)
        {
            String displayName = selected.getDisplayName();
            String formId = selected.getFormId();

            context.batcher.icon(Icons.POSE, Colors.WHITE, leftX, centerY - 8);
            context.batcher.textShadow(displayName, leftX + 22, this.bar.area.y + 2, Colors.WHITE);
            context.batcher.textShadow(formId, leftX + 22, this.bar.area.y + 12, Colors.LIGHTEST_GRAY);
        }
        else
        {
            context.batcher.icon(Icons.POSE, Colors.setA(Colors.WHITE, 0.35F), leftX, centerY - 8);
            context.batcher.textShadow(UIKeys.GENERAL_NONE.get(), leftX + 22, centerY - font.getHeight() / 2, Colors.setA(Colors.WHITE, 0.35F));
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
        Form selected = this.getSelected();
        int scroll = (int) this.forms.scroll.getScroll();
        Map<FormSection, String> folders = new HashMap<>();
        Map<FormSection, String> opened = new HashMap<>();

        for (UIFormSection section : this.sections)
        {
            folders.put(section.section, section.getFolderId());

            if (section.drawer.isOpen() && section.drawer.getCategory() != null)
            {
                opened.put(section.section, section.drawer.getCategory().category.visible.getId());
            }
        }

        this.drag.cancel();
        this.categoryDrag.cancel();
        this.sections.clear();
        this.categories.clear();
        this.recent = null;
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

            uiSection.restore(folders.getOrDefault(section, ""), opened.get(section));
        }

        if (!this.sections.isEmpty())
        {
            this.sections.get(this.sections.size() - 1).marginBottom(40);
        }

        this.forms.add(this.results);
        this.search(this.search.getText());
        this.lastUpdate = formCategories.getLastUpdate();

        if (selected != null)
        {
            this.setSelected(selected);
        }

        this.lastScroll = scroll;
    }

    public void createCategory(UserFormCategory parent)
    {
        if (!BbsOpClientState.canUsePanels() || !BbsOpClientState.canEdit(BbsOpDomain.MODEL_EDITOR))
        {
            return;
        }

        UIOverlay.addOverlay(this.getContext(), new UIPromptOverlayPanel(
            UIKeys.FORMS_CATEGORIES_ADD_CATEGORY_TITLE,
            UIKeys.FORMS_CATEGORIES_ADD_CATEGORY_DESCRIPTION,
            (name) ->
            {
                if (name.trim().isEmpty())
                {
                    return;
                }

                FormCategories library = BBSModClient.getFormCategories();
                UserFormSection section = library.getUserForms();
                UserFormCategory category = new UserFormCategory(IKey.constant(name.trim()),
                    library.visibility.get(UUID.randomUUID().toString()), section);

                category.parentId.set(parent == null ? "" : parent.visible.getId());
                section.addUserCategory(category);
                this.setupForms(library);

                for (UIFormSection uiSection : this.sections)
                {
                    if (uiSection.section == section)
                    {
                        uiSection.browse(category.getParentId());
                    }
                }
            }
        ));
    }

    public String categoryPath(UIFormCategory category)
    {
        String path = category.category.getProcessedTitle();
        Set<String> visited = new HashSet<>();

        while (category.section != null && visited.add(category.category.visible.getId()))
        {
            UIFormCategory parent = category.section.findCategory(category.category.getParentId());

            if (parent == null)
            {
                break;
            }

            path = parent.category.getProcessedTitle() + " / " + path;
            category = parent;
        }

        return path;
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
        query = query.trim().toLowerCase(Locale.ROOT);
        this.matches.clear();
        this.results.setVisible(!query.isEmpty());

        if (query.isEmpty())
        {
            this.results.h(0);

            if (!this.sections.isEmpty())
            {
                this.sections.get(this.sections.size() - 1).marginBottom(40);
            }
        }

        for (UIFormCategory category : this.categories)
        {
            category.search("");

            if (!query.isEmpty())
            {
                boolean matchesCategory = this.categoryPath(category).toLowerCase(Locale.ROOT).contains(query);

                for (Form form : category.category.getForms())
                {
                    String modelId = form instanceof ModelForm model ? model.model.get() : "";

                    if (matchesCategory || form.getDisplayName().toLowerCase(Locale.ROOT).contains(query)
                        || form.getFormId().toLowerCase(Locale.ROOT).contains(query)
                        || modelId.toLowerCase(Locale.ROOT).contains(query))
                    {
                        this.matches.add(new Entry(category, form));
                    }
                }
            }
        }

        for (UIFormSection section : this.sections)
        {
            section.applyFolder();
            section.updateLayout();
            section.setVisible(query.isEmpty() && section.hasVisibleCards());
        }

        this.resize();
        this.forms.scroll.scrollTo(0);
    }

    public void showCategoryDestinations()
    {
        this.results.setVisible(false);
        this.results.h(0);

        for (UIFormSection section : this.sections)
        {
            section.applyFolder();
            section.updateLayout();
        }

        this.resize();
        this.forms.scroll.setScroll(0);
    }

    public void refreshSearch()
    {
        this.search(this.search.getText());
    }

    @Override
    public void resize()
    {
        super.resize();

        if (this.results != null && this.results.isVisible())
        {
            this.results.h(this.results.targetHeight());
            this.forms.resize();
        }
    }

    private void edit(UIIcon b)
    {
        if (!BbsOpClientState.canUsePanels() || !BbsOpClientState.canEdit(BbsOpDomain.MODEL_EDITOR))
        {
            return;
        }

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
            int index = LibraryOrder.identityIndex(category.category.getForms(), form);

            if (index == -1)
            {
                category.selected = null;
            }
            else
            {
                found = true;
                category.select(category.category.getForms().get(index), false);

                if (!this.results.isVisible() && category.section != null && !category.section.isCategoryActive(category))
                {
                    category.section.reveal(category);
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
                this.recent.section.reveal(this.recent);
            }
        }
    }

    @Override
    protected IUIElement childrenMouseReleased(UIContext context)
    {
        return this.drag.release(context) || this.categoryDrag.release(context) ? this : super.childrenMouseReleased(context);
    }

    @Override
    public boolean subKeyPressed(UIContext context)
    {
        if (context.isPressed(GLFW.GLFW_KEY_ESCAPE))
        {
            this.drag.cancel();
            this.categoryDrag.cancel();
        }

        return super.subKeyPressed(context);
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

        WorldLights.slot();

        this.drag.update(context);
        this.categoryDrag.update(context);
        boolean canEditForms = BbsOpClientState.canUsePanels() && BbsOpClientState.canEdit(BbsOpDomain.MODEL_EDITOR);
        boolean canEditSelected = canEditForms;
        Form selectedForm = this.getSelected();

        if (canEditSelected && selectedForm instanceof ModelForm modelForm)
        {
            String modelId = modelForm.model.get();

            if (modelId != null && !AssetLockClient.canEdit(AssetLockType.MODEL, modelId))
            {
                canEditSelected = false;
            }
        }

        this.edit.setEnabled(canEditSelected);
        this.addCategory.setEnabled(canEditForms);

        super.render(context);
        this.drag.render(context);
        this.categoryDrag.render(context);

        Lighting.setupForFlatItems();
    }
}
