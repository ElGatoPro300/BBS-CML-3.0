package mchorse.bbs_mod.ui.creator;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * UICreatorHierarchyPanel — Tree view showing scene element hierarchy.
 *
 * <p>Renders an indented tree of canvas elements with BBS icons, synchronized
 * selection with canvas & gizmo, and quick delete / reparent actions.</p>
 */
public class UICreatorHierarchyPanel extends UIElement
{
    public static class ElementEntry
    {
        public final UIElement element;
        public final int depth;

        public ElementEntry(UIElement element, int depth)
        {
            this.element = element;
            this.depth = depth;
        }

        public Icon getIcon()
        {
            if (this.element instanceof UICreatorContainer) return Icons.FOLDER;
            if (this.element instanceof UICreatorShape) return Icons.SHAPES;
            if (this.element instanceof UICreatorImage) return Icons.IMAGE;
            if (this.element instanceof UIButton) return Icons.ACTION;
            if (this.element instanceof UIIcon) return Icons.GEAR;
            if (this.element instanceof UIToggle) return Icons.CHECKMARK;
            if (this.element instanceof UITextbox) return Icons.EDIT;
            if (this.element instanceof UITrackpad) return Icons.MORE;
            if (this.element instanceof UIColor) return Icons.MATERIAL;
            if (this.element instanceof UILabel || this.element instanceof UIText) return Icons.FONT;

            return Icons.CODE;
        }

        public String describe()
        {
            if (this.element instanceof UICreatorContainer c) return UIKeys.UI_CREATOR_S_CONTAINER.format(c.getTitleKey().get()).get();
            if (this.element instanceof UICreatorShape s) return UICreatorShape.SHAPE_NAMES[Math.min(s.shapeType, UICreatorShape.SHAPE_NAMES.length - 1)].get();
            if (this.element instanceof UICreatorImage i) return i.texture == null ? UIKeys.UI_CREATOR_IMAGE.get() : i.texture.path;
            if (this.element instanceof UIButton b) return b.label == null ? UIKeys.UI_CREATOR_BUTTON.get() : b.label.get();
            if (this.element instanceof UILabel l) return l.label == null ? UIKeys.UI_CREATOR_LABEL.get() : l.label.get();
            if (this.element instanceof UITextbox tb) return UIKeys.UI_CREATOR_TEXTBOX_S.format(tb.getText()).get();

            if (this.element instanceof UIToggle t) return t.label == null ? UIKeys.UI_CREATOR_TOGGLE.get() : t.label.get();
            if (this.element instanceof UIIcon) return UIKeys.UI_CREATOR_ICON_BUTTON.get();
            if (this.element instanceof UITrackpad) return UIKeys.UI_CREATOR_TRACKPAD.get();
            if (this.element instanceof UIColor) return UIKeys.UI_CREATOR_COLOR_PICKER.get();
            if (this.element instanceof UIText t) return t.getText() == null ? UIKeys.UI_CREATOR_WRAPPED_TEXT.get() : t.getText().get();

            return this.element.getClass().getSimpleName();
        }
    }

    private HierarchyList list;
    private Consumer<UIElement> onSelect;
    private Runnable onDelete;

    public UICreatorHierarchyPanel(Consumer<UIElement> onSelect, Runnable onDelete)
    {
        super();

        this.onSelect = onSelect;
        this.onDelete = onDelete;

        UIElement bar = new UIElement();
        bar.relative(this).w(1F).h(20);

        UILabel label = UI.label(UIKeys.UI_CREATOR_HIERARCHY);
        label.relative(bar).x(6).y(4);

        UIIcon deleteBtn = new UIIcon(Icons.REMOVE, (b) ->
        {
            if (this.onDelete != null)
            {
                this.onDelete.run();
            }
        });
        deleteBtn.tooltip(UIKeys.UI_CREATOR_DELETE_SELECTED_ELEMENT_DEL);
        deleteBtn.relative(bar).x(1F, -20).y(2).wh(16, 16);

        bar.add(label, deleteBtn);

        this.list = new HierarchyList((l) ->
        {
            if (l != null && !l.isEmpty() && this.onSelect != null)
            {
                this.onSelect.accept(l.get(0).element);
            }
        });
        this.list.relative(this).y(20).w(1F).h(1F, -20);

        this.add(bar, this.list);
    }

    public void rebuild(UIElement root)
    {
        List<ElementEntry> entries = new ArrayList<>();

        if (root != null)
        {
            this.buildHierarchy(root, 0, entries);
        }

        this.list.setList(entries);
    }

    private void buildHierarchy(UIElement parent, int depth, List<ElementEntry> entries)
    {
        for (IUIElement child : parent.getChildren())
        {
            if (child instanceof UIElement uie)
            {
                entries.add(new ElementEntry(uie, depth));

                if (uie instanceof UICreatorContainer container)
                {
                    this.buildHierarchy(container, depth + 1, entries);
                }
            }
        }
    }

    public void select(UIElement target)
    {
        List<ElementEntry> entries = this.list.getList();

        for (int i = 0; i < entries.size(); i++)
        {
            if (entries.get(i).element == target)
            {
                this.list.setIndex(i);

                return;
            }
        }

        this.list.deselect();
    }

    @Override
    public void render(UIContext context)
    {
        Area a = this.area;
        context.batcher.box(a.x, a.y, a.ex(), a.ey(), BBSSettings.surfaceDark());
        context.batcher.outline(a.x, a.y, a.ex(), a.ey(), BBSSettings.surfaceOutline(), 1);

        super.render(context);
    }

    private static class HierarchyList extends UIList<ElementEntry>
    {
        public HierarchyList(Consumer<List<ElementEntry>> callback)
        {
            super(callback);

            this.scroll.scrollItemSize = 18;
        }

        @Override
        protected void renderElementPart(UIContext context, ElementEntry entry, int i, int x, int y, boolean hover, boolean selected)
        {
            int indent = entry.depth * 10;
            Icon icon = entry.getIcon();

            context.batcher.icon(icon, selected ? (BBSSettings.primaryColor.get() | Colors.A100) : Colors.WHITE, x + indent + 2, y + 1);

            int textX = x + indent + 20;
            String text = entry.describe();
            int maxW = this.area.w - (indent + 24);

            if (context.batcher.getFont().getWidth(text) > maxW && maxW > 20)
            {
                while (text.length() > 3 && context.batcher.getFont().getWidth(text + "...") > maxW)
                {
                    text = text.substring(0, text.length() - 1);
                }
                text += "...";
            }

            context.batcher.text(text, textX, y + 5, selected ? BBSSettings.primaryColor.get() : Colors.WHITE);
        }
    }
}
