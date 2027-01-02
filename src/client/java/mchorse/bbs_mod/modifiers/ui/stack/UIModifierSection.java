package mchorse.bbs_mod.modifiers.ui.stack;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierFamily;
import mchorse.bbs_mod.modifiers.ui.ModifierFamilyUi;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierInspectorFrame;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.utils.UIDraggable;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;
import java.util.function.Consumer;

/** One family of the stack of a form: its buttons and its list, whose height is dragged. What they do is of {@link UIModifierStackPanel}. */
public class UIModifierSection extends UIElement
{
    private static final int VISIBLE_ROWS = 6;
    private static final int MIN_ROWS = 3;
    private static final int MAX_ROWS = 30;
    private static final int RESIZER_H = 6;
    private static final int LIST_INSET = 2;

    /** The height of the list of each family the author chose (without the margins and the bar), kept for the session; 0 = the default. */
    private static final int[] SAVED_HEIGHTS = new int[ModifierFamily.values().length];

    public final ModifierFamily family;
    public final UIButton addButton;
    public final UIButton removeButton;
    public final UIElement listZone;
    public final UIModifierList list;
    public final UILabel emptyHint;

    /** The inspector of the modifier picked in this list, which the panel puts under the sections; {@code null} with none. */
    UIModifierInspectorFrame inspector;

    public UIModifierSection(ModifierFamily family, Runnable add, Runnable remove, Consumer<List<Modifier>> selection)
    {
        this.family = family;
        this.addButton = new UIButton(ModifierFamilyUi.add(family), (b) -> add.run());
        this.removeButton = new UIButton(UIKeys.FORMS_EDITORS_MODIFIERS_REMOVE, (b) -> remove.run());

        this.list = new UIModifierList(family, selection);
        this.list.tooltip(ModifierFamilyUi.reorderHint(family), Direction.LEFT);

        this.emptyHint = UI.label(ModifierFamilyUi.emptyForm(family))
            .color(Colors.GRAY)
            .labelAnchor(0.5F, 0.5F);

        this.listZone = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                int surface = BBSSettings.isSurfaceBlur()
                    ? 0x22000000
                    : BBSSettings.surfaceRecessed();

                context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), surface);
                context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(),
                    BBSSettings.outlineFor(surface));

                super.render(context);
            }
        };

        /* The height of the list is the one the author dragged it to, kept while the game runs; else six rows */
        int saved = SAVED_HEIGHTS[family.ordinal()];
        int listH = saved > 0 ? saved : UIStringList.DEFAULT_HEIGHT * VISIBLE_ROWS;

        this.listZone.h(listH + LIST_INSET * 2 + RESIZER_H);
        this.list.relative(this.listZone).xy(LIST_INSET, LIST_INSET).w(1F, -LIST_INSET * 2).h(1F, -LIST_INSET * 2 - RESIZER_H);
        this.emptyHint.relative(this.listZone).xy(LIST_INSET, LIST_INSET).w(1F, -LIST_INSET * 2).h(1F, -LIST_INSET * 2 - RESIZER_H);
        this.listZone.add(this.list, this.emptyHint);
        this.listZone.add(this.createListResizer());

        this.column(4).vertical().stretch();
        this.add(UI.row(this.addButton, this.removeButton), this.listZone);
    }

    /** The bar under the list: dragging it up or down sets how many rows the list shows. */
    private UIDraggable createListResizer()
    {
        UIDraggable resizer = new UIDraggable((context) ->
        {
            int rowH = UIStringList.DEFAULT_HEIGHT;
            int height = context.mouseY - this.listZone.area.y - LIST_INSET - RESIZER_H;
            int clamped = Math.max(rowH * MIN_ROWS, Math.min(rowH * MAX_ROWS, height));

            SAVED_HEIGHTS[this.family.ordinal()] = clamped;
            this.listZone.h(clamped + LIST_INSET * 2 + RESIZER_H);

            if (this.getRoot() != null)
            {
                this.getRoot().resize();
            }
        });

        resizer.cursors(InputCodes.VRESIZE_CURSOR, InputCodes.VRESIZE_CURSOR);
        resizer.relative(this.listZone).x(0F).y(1F, -RESIZER_H).w(1F).h(RESIZER_H);
        resizer.rendering((context) ->
        {
            int grip = Colors.setA(Colors.WHITE, resizer.area.isInside(context) ? 0.8F : 0.35F);
            int midX = resizer.area.mx();

            context.batcher.box(midX - 12, resizer.area.my() - 1, midX + 12, resizer.area.my() + 1, grip);
        });

        return resizer;
    }

    /** What the buttons and the list are after a change of the form, of the stack or of what is selected. */
    void update(boolean hasForm)
    {
        boolean empty = this.list.getList().isEmpty();
        boolean hasSelection = this.list.getSelectedModifier() != null || this.list.getSelectedFolder() != null;

        this.addButton.setVisible(hasForm);
        this.addButton.setEnabled(hasForm);
        this.removeButton.setVisible(hasForm);
        this.removeButton.setEnabled(hasForm && hasSelection);
        this.listZone.setVisible(hasForm);
        this.emptyHint.setVisible(hasForm && empty);
        this.list.setVisible(hasForm && !empty);
    }
}
