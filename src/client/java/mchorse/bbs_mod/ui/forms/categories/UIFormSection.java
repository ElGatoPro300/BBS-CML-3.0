package mchorse.bbs_mod.ui.forms.categories;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.categories.FormCategory;
import mchorse.bbs_mod.forms.sections.FormSection;
import mchorse.bbs_mod.ui.forms.UIFormList;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class UIFormSection extends UIElement
{
    public static final int HEADER_H = 22;
    public static final int CARD_GAP = 6;
    public static final int MARGIN_X = 8;
    public static final int MARGIN_BOTTOM = 14;

    public final FormSection section;
    public final UIFormList list;
    public final List<UIFormCategory> cards = new ArrayList<>();
    public final UIFormCategoryDrawer drawer;

    private final UIElement cardsContainer;
    private int lastCalculatedH = -1;
    private String folderId = "";

    public UIFormSection(FormSection section, UIFormList list)
    {
        this.section = section;
        this.list = list;

        this.cardsContainer = new UIElement();
        this.drawer = new UIFormCategoryDrawer(list);

        this.add(this.cardsContainer, this.drawer);
        this.markContainer();

        for (FormCategory category : section.getCategories())
        {
            UIFormCategory card = category.createUI(list);

            if (card instanceof UIRecentFormCategory && category.getForms().isEmpty())
            {
                card.setVisible(false);
            }

            card.setSection(this);
            this.cards.add(card);
            this.cardsContainer.add(card);
        }

        this.applyFolder();
    }

    public List<UIFormCategory> getCards()
    {
        return this.cards;
    }

    public void toggleCategory(UIFormCategory category)
    {
        if (this.hasChildren(category))
        {
            this.browse(category.category.visible.getId());
            return;
        }

        if (this.drawer.isOpen() && this.drawer.getCategory() == category)
        {
            this.drawer.close();
        }
        else
        {
            this.list.closeOtherDrawers(this);
            this.drawer.open(category);
        }

        this.updateLayout();
    }

    public String getFolderId()
    {
        return this.folderId;
    }

    public void restore(String folderId, String openedId)
    {
        this.folderId = this.findCategory(folderId) == null ? "" : folderId;
        this.applyFolder();
        UIFormCategory opened = this.findCategory(openedId);

        if (opened != null)
        {
            this.drawer.open(opened);
        }
    }

    public UIFormCategory findCategory(String id)
    {
        for (UIFormCategory card : this.cards)
        {
            if (card.category.visible.getId().equals(id))
            {
                return card;
            }
        }

        return null;
    }

    public UIFormCategory getFolder()
    {
        return this.findCategory(this.folderId);
    }

    public boolean hasChildren(UIFormCategory category)
    {
        for (UIFormCategory card : this.cards)
        {
            if (card.category.getParentId().equals(category.category.visible.getId()))
            {
                return true;
            }
        }

        return false;
    }

    public void browse(String id)
    {
        UIFormCategory folder = this.findCategory(id);

        this.folderId = folder == null ? "" : id;
        this.applyFolder();
        this.list.closeOtherDrawers(this);

        if (folder != null)
        {
            this.drawer.open(folder);
        }
        else
        {
            this.drawer.close();
        }

        this.updateLayout();
        this.list.resize();
    }

    public void reveal(UIFormCategory category)
    {
        this.folderId = category.category.getParentId();
        this.applyFolder();
        this.list.closeOtherDrawers(this);
        this.drawer.open(category);
        this.updateLayout();
    }

    public void applyFolder()
    {
        for (UIFormCategory card : this.cards)
        {
            String parentId = card.category.getParentId();
            boolean root = parentId.isEmpty() || this.findCategory(parentId) == null;

            card.setVisible(this.folderId.isEmpty() ? root : parentId.equals(this.folderId));

            if (card instanceof UIRecentFormCategory && card.category.getForms().isEmpty())
            {
                card.setVisible(false);
            }
        }
    }

    private String getPathTitle()
    {
        String title = "";
        UIFormCategory folder = this.getFolder();
        Set<String> visited = new HashSet<>();

        while (folder != null && visited.add(folder.category.visible.getId()))
        {
            title = " / " + folder.category.getProcessedTitle() + title;
            folder = this.findCategory(folder.category.getParentId());
        }

        return this.section.getTitle().get() + title;
    }

    public boolean isCategoryActive(UIFormCategory category)
    {
        return this.drawer.isOpen() && this.drawer.getCategory() == category;
    }

    public void closeDrawer()
    {
        if (this.drawer.isOpen())
        {
            this.drawer.close();
            this.updateLayout();
        }
    }

    public boolean hasVisibleCards()
    {
        if (this.getFolder() != null)
        {
            return true;
        }

        for (UIFormCategory card : this.cards)
        {
            if (card.isVisible())
            {
                return true;
            }
        }

        return false;
    }

    public void updateLayout()
    {
        if (this.list.results != null && this.list.results.isVisible())
        {
            /* ColumnResizer includes hidden children, so collapse their layout space too. */
            this.h(0);
            this.marginBottom(0);
            this.lastCalculatedH = -1;
            this.setVisible(false);
            return;
        }

        if (!this.hasVisibleCards())
        {
            if (this.lastCalculatedH != 0)
            {
                this.lastCalculatedH = 0;
                this.h(0);
                this.setVisible(false);

                if (this.list != null && this.list.forms != null)
                {
                    this.list.forms.resize();
                }
                else
                {
                    UIElement parent = this.getParent();

                    if (parent != null)
                    {
                        parent.resize();
                    }
                }
            }
            return;
        }

        this.setVisible(true);

        int availableW = Math.max(100, this.area.w - MARGIN_X * 2);
        int baseCardW = UIFormCategory.CARD_W;
        int cardH = UIFormCategory.CARD_H;
        int perRow = Math.max(1, (availableW + CARD_GAP) / (baseCardW + CARD_GAP));

        int activeRow = -1;
        UIFormCategory activeCategory = this.drawer.getCategory();

        if (this.drawer.isVisible() && activeCategory != null)
        {
            int visibleCount = 0;

            for (UIFormCategory card : this.cards)
            {
                if (!card.isVisible())
                {
                    continue;
                }

                if (card == activeCategory)
                {
                    activeRow = visibleCount / perRow;
                    break;
                }

                visibleCount++;
            }
        }

        int drawerH = this.drawer.isVisible() ? this.drawer.area.h : 0;
        int drawerSpacing = drawerH > 0 ? drawerH + CARD_GAP : 0;

        int visibleIndex = 0;

        for (UIFormCategory card : this.cards)
        {
            if (!card.isVisible())
            {
                continue;
            }

            int col = visibleIndex % perRow;
            int row = visibleIndex / perRow;

            int cx = MARGIN_X + col * (availableW + CARD_GAP) / perRow;
            int nextCx = MARGIN_X + (col + 1) * (availableW + CARD_GAP) / perRow - CARD_GAP;
            int cardW = nextCx - cx;
            int cy = HEADER_H + row * (cardH + CARD_GAP) + (activeRow != -1 && row > activeRow ? drawerSpacing : 0);

            card.relative(this).xy(cx, cy).wh(cardW, cardH);
            card.resize();
            visibleIndex++;
        }

        int totalRows = (visibleIndex + perRow - 1) / perRow;
        int cardsH = totalRows > 0 ? (totalRows * cardH + (totalRows - 1) * CARD_GAP) : 0;

        int drawerY;

        if (activeRow != -1)
        {
            int activeRowBottom = HEADER_H + (activeRow + 1) * cardH + activeRow * CARD_GAP;

            drawerY = activeRowBottom + CARD_GAP;
        }
        else
        {
            drawerY = HEADER_H + cardsH + (cardsH > 0 ? CARD_GAP : 0);
        }

        this.drawer.relative(this).xy(MARGIN_X, drawerY).w(1F, -MARGIN_X * 2);
        this.drawer.resize();

        int totalH = HEADER_H + cardsH + drawerSpacing + MARGIN_BOTTOM;

        this.cardsContainer.relative(this).xy(0, 0).w(1F).h(totalH);
        this.cardsContainer.resize();

        if (this.lastCalculatedH != totalH)
        {
            this.lastCalculatedH = totalH;
            this.h(totalH);

            if (this.list != null && this.list.forms != null)
            {
                this.list.forms.resize();
            }
            else
            {
                UIElement parent = this.getParent();

                if (parent != null)
                {
                    parent.resize();
                }
            }
        }
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (context.mouseButton == 0 && this.area.isInside(context)
            && context.mouseY < this.area.y + HEADER_H && this.getFolder() != null)
        {
            this.browse(this.getFolder().category.getParentId());
            return true;
        }

        if (context.mouseButton == 0 && this.area.isInside(context))
        {
            this.list.deselect();
            this.list.palette.accept(null);
            return true;
        }

        return super.subMouseClicked(context);
    }

    @Override
    public void resize()
    {
        super.resize();
        this.updateLayout();
    }

    @Override
    public void render(UIContext context)
    {
        if (!this.hasVisibleCards())
        {
            return;
        }

        this.updateLayout();

        /* Render Section Header */
        FontRenderer font = context.batcher.getFont();
        String title = this.getPathTitle();
        title = font.limitToWidth(title, this.area.w - MARGIN_X * 2 - 22);
        int titleW = font.getWidth(title);

        int tx = this.area.x + MARGIN_X;
        int ty = this.area.y + 4;

        if (this.getFolder() != null)
        {
            context.batcher.icon(Icons.ARROW_LEFT, Colors.WHITE, tx, this.area.y + 2);
            tx += 20;
        }

        context.batcher.textCard(title, tx, ty, Colors.WHITE, 0);

        /* Accent horizontal divider hairline */
        int lineX = tx + titleW + 10;
        int lineEx = this.area.ex() - MARGIN_X;
        int lineY = ty + font.getHeight() / 2;

        if (lineEx > lineX)
        {
            context.batcher.box(lineX, lineY, lineEx, lineY + 1, BBSSettings.primaryColor(Colors.A50));
        }

        super.render(context);
    }
}
