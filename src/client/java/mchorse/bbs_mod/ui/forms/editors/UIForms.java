package mchorse.bbs_mod.ui.forms.editors;

import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.BodyPartManager;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.modifiers.constraint.KeptTargets;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.utils.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

public class UIForms extends UIList<UIForms.FormEntry>
{
    private Form rootForm;
    private Runnable reorderCallback;

    public UIForms(Consumer<List<FormEntry>> callback)
    {
        super(callback);

        this.multi();
        this.sorting();
        this.scroll.cancelScrolling();
    }

    public UIForms setReorderCallback(Runnable reorderCallback)
    {
        this.reorderCallback = reorderCallback;

        return this;
    }

    public void setCurrentForm(Form form)
    {
        FormEntry toSelect = null;

        for (FormEntry entry : this.list)
        {
            if (entry.getForm() == form)
            {
                toSelect = entry;

                break;
            }
        }

        if (toSelect != null)
        {
            this.setCurrentScroll(toSelect);
        }
    }

    public void setForm(Form form)
    {
        this.rootForm = form;
        this.clear();

        this.add(new FormEntry(form, null, 0));

        for (BodyPart part : form.parts.getAllTyped())
        {
            this.setupRecursively(form, part, 1);
        }
    }

    private void setupRecursively(Form parent, BodyPart part, int depth)
    {
        this.add(new FormEntry(parent, part, depth));

        if (part.getForm() == null)
        {
            return;
        }

        for (BodyPart childPart : part.getForm().parts.getAllTyped())
        {
            this.setupRecursively(part.getForm(), childPart, depth + 1);
        }
    }

    /**
     * Drops a body part on another one of the same parent: it takes the place of the target among its siblings. The root form, parts of
     * another parent or of another depth are refused.
     */
    @Override
    protected void handleSwap(int from, int to)
    {
        if (!this.exists(from) || !this.exists(to))
        {
            return;
        }

        if (this.current.size() > 1 && this.current.contains(from))
        {
            this.handleMultiSwap(to);

            return;
        }

        FormEntry fromEntry = this.list.get(from);
        FormEntry toEntry = this.list.get(to);

        if (fromEntry.part == null || toEntry.part == null || fromEntry.depth != toEntry.depth)
        {
            return;
        }

        BodyPartManager manager = fromEntry.part.getManager();

        if (manager != toEntry.part.getManager())
        {
            return;
        }

        List<BodyPart> siblings = manager.getAllTyped();
        int indexFrom = siblings.indexOf(fromEntry.part);
        int indexTo = siblings.indexOf(toEntry.part);

        if (indexFrom < 0 || indexTo < 0 || indexFrom == indexTo)
        {
            return;
        }

        BodyPart moved = fromEntry.part;

        KeptTargets.keep(this.rootForm, () -> manager.moveBodyPart(moved, indexTo));

        if (this.rootForm != null)
        {
            this.setForm(this.rootForm);
        }

        for (int i = 0; i < this.list.size(); i++)
        {
            if (this.list.get(i).part == moved)
            {
                this.setIndex(i);

                break;
            }
        }

        if (this.reorderCallback != null)
        {
            this.reorderCallback.run();
        }
    }

    /** Moves the selected parts that share the parent of the target to the place of the target, keeping their order, and selects them again */
    private void handleMultiSwap(int to)
    {
        FormEntry toEntry = this.list.get(to);

        if (toEntry.part == null)
        {
            return;
        }

        BodyPartManager manager = toEntry.part.getManager();
        List<Integer> indices = new ArrayList<>(this.current);
        List<BodyPart> moving = new ArrayList<>();

        Collections.sort(indices);

        for (int index : indices)
        {
            if (this.exists(index))
            {
                FormEntry entry = this.list.get(index);

                if (entry.part != null && entry.part.getManager() == manager)
                {
                    moving.add(entry.part);
                }
            }
        }

        int targetIndex = manager.getAllTyped().indexOf(toEntry.part);

        if (moving.isEmpty() || targetIndex < 0)
        {
            return;
        }

        for (BodyPart part : moving)
        {
            if (manager.getAllTyped().indexOf(part) < targetIndex)
            {
                targetIndex -= 1;
            }
        }

        int first = targetIndex;

        KeptTargets.keep(this.rootForm, () ->
        {
            for (int i = 0; i < moving.size(); i++)
            {
                manager.moveBodyPart(moving.get(i), first + i);
            }
        });

        if (this.rootForm != null)
        {
            this.setForm(this.rootForm);
        }

        this.current.clear();

        for (int i = 0; i < this.list.size(); i++)
        {
            if (moving.contains(this.list.get(i).part))
            {
                this.addIndex(i);
            }
        }

        if (this.reorderCallback != null)
        {
            this.reorderCallback.run();
        }
    }

    /** Only body parts can be picked up: the root form stays where it is */
    @Override
    protected boolean canStartDrag()
    {
        if (this.current.isEmpty())
        {
            return false;
        }

        for (int index : this.current)
        {
            if (!this.exists(index) || this.list.get(index).part == null)
            {
                return false;
            }
        }

        return true;
    }

    /** Shift selects the range of body parts: the root form is left out of it */
    @Override
    protected void applySelectionOnClick(int index)
    {
        if (!this.multi || !Window.isShiftPressed() || !this.isSelected())
        {
            super.applySelectionOnClick(index);

            return;
        }

        int first = this.current.get(0);

        this.current.clear();

        for (int i = Math.min(first, index); i <= Math.max(first, index); i++)
        {
            if (this.list.get(i).part != null)
            {
                this.addIndex(i);
            }
        }

        if (this.current.isEmpty())
        {
            this.setIndex(index);
        }
    }

    @Override
    protected void renderElementPart(UIContext context, FormEntry element, int i, int x, int y, boolean hover, boolean selected)
    {
        super.renderElementPart(context, element, i, x, y, hover, selected);

        Form form = element.getForm();

        if (form != null)
        {
            x += this.area.w - 40;

            context.batcher.clip(x, y, 40, 20, context);

            y -= 10;

            FormUtilsClient.renderUI(form, context, x, y, x + 40, y + 40);

            context.batcher.unclip(context);
        }
    }

    @Override
    protected String elementToString(UIContext context, int i, FormEntry element)
    {
        return StringUtils.repeat("  ", element.depth * 2) + element.toString();
    }

    public static class FormEntry
    {
        public Form form;
        public BodyPart part;
        public int depth;

        public FormEntry(Form form, BodyPart part, int depth)
        {
            this.form = form;
            this.part = part;
            this.depth = depth;
        }

        public Form getForm()
        {
            return this.part == null ? this.form : this.part.getForm();
        }

        @Override
        public boolean equals(Object obj)
        {
            if (super.equals(obj))
            {
                return true;
            }

            if (obj instanceof FormEntry)
            {
                FormEntry entry = (FormEntry) obj;

                return Objects.equals(this.form, entry.form)
                    && Objects.equals(this.part, entry.part)
                    && this.depth == entry.depth;
            }

            return false;
        }

        @Override
        public String toString()
        {
            if (this.part == null)
            {
                return this.form.getDisplayName();
            }
            else if (this.part.getForm() == null)
            {
                return "-";
            }

            return this.part.getForm().getDisplayName();
        }
    }
}
