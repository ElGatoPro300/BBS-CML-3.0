package mchorse.bbs_mod.modifiers.ui.stack;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;

import java.util.List;
import java.util.function.Consumer;

/**
 * Drag-sortable view of a form's {@link ModifierStack}. List index matches
 * stack index (0 = applied first).
 */
public class UIModifierList extends UIList<Modifier>
{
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
    protected String elementToString(UIContext context, int i, Modifier element)
    {
        String type = element.getType().toString();
        String id = element.instanceId.get();
        String shortId = id.length() > 8 ? id.substring(0, 8) : id;
        String enabled = element.enabled.get() ? "" : " [off]";

        return type + " · " + shortId + enabled;
    }
}
