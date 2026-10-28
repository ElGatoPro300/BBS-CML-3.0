package mchorse.bbs_mod.modifiers.ui.stack;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.client.ModifierClientDescriptors;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;
import java.util.function.Consumer;

/**
 * Drag-sortable view of a form's {@link ModifierStack}. List index matches
 * stack index (0 = applied first).
 */
public class UIModifierList extends UIList<Modifier>
{
    private static final int DOT_SIZE = 4;
    private static final int DOT_GAP = 6;
    private static final int ICON_GAP = 4;
    private static final int DISABLED_ICON = 0x66FFFFFF;
    private static final int TEXT_INSET = 4;

    private ModifierStack stack;

    public UIModifierList(Consumer<List<Modifier>> callback)
    {
        super(callback);

        this.scroll.scrollItemSize = UIStringList.DEFAULT_HEIGHT;
        this.sorting();
    }

    public void setStack(ModifierStack stack)
    {
        this.stack = stack;
        this.refreshFromStack();
    }

    public void refreshFromStack()
    {
        this.clear();

        if (this.stack != null)
        {
            this.add(this.stack.getAllTyped());
        }
    }

    @Override
    protected void handleSwap(int from, int to)
    {
        if (this.stack == null)
        {
            return;
        }

        this.stack.moveModifier(from, to);
        this.refreshFromStack();
        this.setIndex(to);
    }

    @Override
    protected void renderElementPart(UIContext context, Modifier element, int i, int x, int y, boolean hover, boolean selected)
    {
        int rowH = this.scroll.scrollItemSize;
        int midY = y + rowH / 2;
        boolean enabled = element.enabled.get() && !element.muted.get();
        int dotColor = enabled
            ? (Colors.A100 | BBSSettings.primaryColor.get())
            : Colors.GRAY;

        IModifierClientDescriptor descriptor = ModifierClientDescriptors.INSTANCE.get(element.getType());
        Icon icon = descriptor == null ? Icons.MORE : descriptor.getIcon();

        /* The icon of the type starts the row with its own colors (dimmed when the modifier is off), then the dot of its state */
        context.batcher.icon(icon, enabled ? Colors.WHITE : DISABLED_ICON, x + TEXT_INSET, midY - icon.h / 2);

        int dotX = x + TEXT_INSET + icon.w + ICON_GAP;

        context.batcher.box(dotX, midY - DOT_SIZE / 2, dotX + DOT_SIZE, midY + DOT_SIZE / 2, dotColor);

        String type = element.getType().toString();
        String id = element.instanceId.get();
        String shortId = id.length() > 8 ? id.substring(0, 8) : id;
        int textX = dotX + DOT_SIZE + DOT_GAP;
        int textY = y + (rowH - context.batcher.getFont().getHeight()) / 2;
        int typeColor = hover ? Colors.HIGHLIGHT : Colors.WHITE;
        int idColor = hover ? Colors.LIGHTER_GRAY : Colors.GRAY;

        context.batcher.textShadow(type, textX, textY, typeColor);

        int typeW = context.batcher.getFont().getWidth(type);
        String idPart = " · " + shortId;

        context.batcher.textShadow(idPart, textX + typeW, textY, idColor);
    }

    @Override
    protected String elementToString(UIContext context, int i, Modifier element)
    {
        String type = element.getType().toString();
        String id = element.instanceId.get();
        String shortId = id.length() > 8 ? id.substring(0, 8) : id;

        /* Filter / search still matches type + id; enabled state is visual only. */
        return type + " · " + shortId;
    }
}
