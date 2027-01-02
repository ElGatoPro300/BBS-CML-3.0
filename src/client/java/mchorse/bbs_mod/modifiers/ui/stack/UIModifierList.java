package mchorse.bbs_mod.modifiers.ui.stack;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.variables.VariableDropZones;
import mchorse.bbs_mod.film.variables.VariableDropZones.Kind;
import mchorse.bbs_mod.film.variables.VariableDropZones.Row;
import mchorse.bbs_mod.film.variables.VariableDropZones.Zone;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.modifiers.ModifiersConstants;
import mchorse.bbs_mod.modifiers.folders.ModifierFolderEditor;
import mchorse.bbs_mod.modifiers.folders.ModifierFolderLayout;
import mchorse.bbs_mod.modifiers.folders.ModifierFolders;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierFamily;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.ui.ModifierFolderNames;
import mchorse.bbs_mod.modifiers.ui.ModifierLabels;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.client.ModifierClientDescriptors;
import mchorse.bbs_mod.modifiers.ui.timeline.ModifierFolderHeader;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIDropZoneOverlay;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The modifiers of a form's {@link ModifierStack} as rows, in evaluation order (the first row is applied first), with the folders the
 * form keeps: a folder is a foldable header row and its modifiers follow it, indented, with a hierarchy line. Clicking the fold arrow of a
 * header folds it (the fold is kept apart from the one of the film timeline); clicking elsewhere on it only selects it (no modifier). A row is dragged to move it: the place it
 * would land is found from the mouse ({@link VariableDropZones}, as in the timelines), drawn as a line indented like its container or
 * as the outline of the folder it would go into, and written when the mouse is released through {@link ModifierFolderEditor}.
 */
public class UIModifierList extends UIList<ModifierListRow>
{
    /** Scope of the fold keys of this list, so folding a folder here does not fold the one of a film timeline. */
    private static final String FOLD_SCOPE = "form";

    private static final int DOT_SIZE = 4;
    private static final int DOT_GAP = 6;
    private static final int ICON_GAP = 4;
    private static final int DISABLED_ICON = 0x66FFFFFF;
    private static final int TEXT_INSET = 4;
    private static final int INDENT = 10;
    private static final int HEADER_ICON_W = 18;

    private final Consumer<List<Modifier>> selection;
    private final ModifierFamily family;

    /** How far the mouse must move, pressed on a row, before it is a drag. */
    private static final int DRAG_THRESHOLD = 4;

    private ModifierStack stack;
    /** The modifiers the rows were made from. */
    private List<Modifier> known = List.of();
    private ModifierFolders folders;
    private Runnable onReordered = () -> {};
    private Runnable beforeReorder = () -> {};

    /* The press that may become a drag */
    private int pressed = -1;
    private int pressX;
    private int pressY;
    private boolean dragActive;
    private Zone zone;

    /** @param callback receives the selected modifier (a list of one), or an empty list when a folder or nothing is selected */
    public UIModifierList(Consumer<List<Modifier>> callback)
    {
        this(null, callback);
    }

    /** @param family the only modifiers and folders that are rows, or {@code null} for all of them */
    public UIModifierList(ModifierFamily family, Consumer<List<Modifier>> callback)
    {
        super(null);

        this.family = family;
        this.selection = callback;
        this.callback = this::onRows;
        this.scroll.scrollItemSize = UIStringList.DEFAULT_HEIGHT;
    }

    /** Runs just before a drag writes, so the owner can make that write its own undo step. */
    public void setBeforeReorder(Runnable beforeReorder)
    {
        this.beforeReorder = beforeReorder == null ? () -> {} : beforeReorder;
    }

    /** Runs after a drag changed the order or the folders, so the owner can rebuild what depends on them. */
    public void setOnReordered(Runnable onReordered)
    {
        this.onReordered = onReordered == null ? () -> {} : onReordered;
    }

    /** A stack with no folders. */
    public void setStack(ModifierStack stack)
    {
        this.setSource(stack, null);
    }

    /**
     * @param folders the folders of the stack, or {@code null} for none
     */
    public void setSource(ModifierStack stack, ModifierFolders folders)
    {
        boolean same = stack == this.stack;

        this.stack = stack;
        this.folders = folders;
        this.refreshFromStack();

        /* Another form starts at the top; the same one keeps where it was scrolled to */
        if (!same)
        {
            this.scroll.setScroll(0D);
        }
    }

    /** Whether the stack has other modifiers than when the rows were made. */
    public boolean isStale()
    {
        List<Modifier> modifiers = this.stack == null ? List.of() : this.stack.getAllTyped();
        boolean stale = modifiers.size() != this.known.size();

        for (int i = 0; !stale && i < modifiers.size(); i++)
        {
            stale = modifiers.get(i) != this.known.get(i);
        }

        return stale;
    }

    /** Rebuilds the rows from the stack and the folders, keeping the scroll (an edit or a fold must not send the list to the top). */
    public void refreshFromStack()
    {
        double scrolled = this.scroll.getScroll();

        this.known = this.stack == null ? List.of() : List.copyOf(this.stack.getAllTyped());
        this.clear();
        this.fill();
        this.scroll.setScroll(scrolled);
    }

    private ModifierFolderEditor folderEditor()
    {
        return new ModifierFolderEditor(this.stack, null, this.folders, null, null, this.family);
    }

    private void fill()
    {
        if (this.stack == null)
        {
            return;
        }

        List<ModifierFolderLayout.Row> layout = this.folderEditor().rows();
        List<ModifierListRow> rows = new ArrayList<>();

        for (int i = 0; i < layout.size(); i++)
        {
            ModifierFolderLayout.Row row = layout.get(i);

            if (row.header())
            {
                int members = 0;

                for (ModifierFolderLayout.Row other : layout)
                {
                    members += !other.header() && other.folder().equals(row.folder()) ? 1 : 0;
                }

                rows.add(new ModifierListRow(null, row.folder(), this.folders == null ? null : this.folders.find(row.folder()), this.isFolded(row.folder()), members, false));

                continue;
            }

            boolean inFolder = !row.folder().isEmpty();

            if (inFolder && this.isFolded(row.folder()))
            {
                continue;
            }

            boolean last = inFolder && (i + 1 >= layout.size() || layout.get(i + 1).header() || !layout.get(i + 1).folder().equals(row.folder()));

            rows.add(new ModifierListRow(row.modifier(), row.folder(), null, false, 0, last));
        }

        this.add(rows);
    }

    /* Selection in terms of modifiers: the rows of the folders are not modifiers */

    /** The selected modifier, or {@code null} when nothing or a folder is selected. */
    public Modifier getSelectedModifier()
    {
        ModifierListRow row = this.getCurrentFirst();

        return row == null ? null : row.modifier();
    }

    /** The place in the stack of the selected modifier, or -1. */
    public int getSelectedStackIndex()
    {
        Modifier selected = this.getSelectedModifier();

        return selected == null ? -1 : this.stackIndexOf(selected);
    }

    /** Selects the modifier at a place of the stack (and tells the callback); {@code false} when it is not a row (folded away). */
    public boolean pickModifier(int stackIndex)
    {
        if (this.stack == null || stackIndex < 0 || stackIndex >= this.stack.size())
        {
            return false;
        }

        Modifier modifier = this.stack.getAllTyped().get(stackIndex);

        for (int i = 0; i < this.list.size(); i++)
        {
            if (this.list.get(i).modifier() == modifier)
            {
                return this.pick(i);
            }
        }

        return false;
    }

    /** Selects a modifier (and tells the callback); {@code false} when it is not a row (folded away). */
    public boolean pickModifier(Modifier modifier)
    {
        for (int i = 0; i < this.list.size(); i++)
        {
            if (this.list.get(i).modifier() == modifier && modifier != null)
            {
                return this.pick(i);
            }
        }

        return false;
    }

    /** The name of the selected folder, or {@code null} when a modifier or nothing is selected. */
    public String getSelectedFolder()
    {
        ModifierListRow row = this.getCurrentFirst();

        return row != null && row.header() ? row.folder() : null;
    }

    /** The row under the mouse, or {@code null}. */
    public ModifierListRow rowAtCursor(UIContext context)
    {
        int index = this.getIndexAtCursor(context);

        return this.exists(index) ? this.list.get(index) : null;
    }

    private int stackIndexOf(Modifier modifier)
    {
        List<Modifier> all = this.stack.getAllTyped();

        for (int i = 0; i < all.size(); i++)
        {
            if (all.get(i) == modifier)
            {
                return i;
            }
        }

        return -1;
    }

    /** A click on a row: a folder folds or unfolds and stays selected, a modifier is selected. */
    private void onRows(List<ModifierListRow> rows)
    {
        ModifierListRow row = rows.isEmpty() ? null : rows.get(0);

        /* A header selects no modifier; it folds only from its arrow (see subMouseReleased) */
        if (row != null && row.header())
        {
            this.selection.accept(new ArrayList<>());

            return;
        }

        List<Modifier> modifiers = new ArrayList<>();

        if (row != null)
        {
            modifiers.add(row.modifier());
        }

        this.selection.accept(modifiers);
    }

    /** Selects the row of a folder without telling the callback; nothing when the folder is not a row. */
    public void selectFolderRow(String folder)
    {
        this.selectFolder(folder);
    }

    private void selectFolder(String folder)
    {
        for (int i = 0; i < this.list.size(); i++)
        {
            if (this.list.get(i).header() && this.list.get(i).folder().equals(folder))
            {
                this.setIndex(i);

                return;
            }
        }
    }

    /* Fold */

    private boolean isFolded(String folder)
    {
        return BBSSettings.editorLayoutSettings != null
            && BBSSettings.editorLayoutSettings.isModifierTrackFolded(ModifiersConstants.modifierFolderFoldKey(FOLD_SCOPE, folder), false);
    }

    private void toggleFold(String folder, boolean folded)
    {
        if (BBSSettings.editorLayoutSettings != null)
        {
            BBSSettings.editorLayoutSettings.setModifierTrackFolded(ModifiersConstants.modifierFolderFoldKey(FOLD_SCOPE, folder), folded);
        }
    }

    /* Dragging */

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        boolean handled = super.subMouseClicked(context);

        /* The press on the scrollbar scrolls; it is not the press of a row */
        if (context.mouseButton == 0 && this.area.isInside(context) && !this.scroll.dragging)
        {
            this.pressed = this.getIndexAtCursor(context);
            this.pressX = context.mouseX;
            this.pressY = context.mouseY;
            this.dragActive = false;
            this.zone = null;
        }

        return handled;
    }

    @Override
    public boolean subMouseReleased(UIContext context)
    {
        int pressedRow = this.pressed;
        boolean wasDrag = this.dragActive;
        Zone landed = this.zone;

        this.pressed = -1;
        this.dragActive = false;
        this.zone = null;

        if (pressedRow >= 0 && this.exists(pressedRow) && this.stack != null)
        {
            ModifierListRow row = this.list.get(pressedRow);

            if (wasDrag && landed != null)
            {
                this.drop(row, landed);
            }
            else if (!wasDrag && row.header() && this.getIndexAtCursor(context) == pressedRow && this.onChevron(this.pressX) && this.onChevron(context.mouseX))
            {
                this.toggleFold(row.folder(), !row.collapsed());
                this.refreshFromStack();
                this.selectFolder(row.folder());
            }
        }

        return super.subMouseReleased(context);
    }

    /** Whether an x is over the fold arrow at the right end of a folder row: only there a click folds or unfolds it. */
    private boolean onChevron(int mouseX)
    {
        return mouseX >= this.area.ex() - HEADER_ICON_W - 4;
    }

    private void drop(ModifierListRow row, Zone landed)
    {
        ModifierFolderEditor editor = this.folderEditor();

        this.beforeReorder.run();

        boolean changed = row.header()
            ? editor.moveFolder(row.folder(), landed.gap())
            : editor.moveModifier(row.modifier(), landed.group(), landed.gap());

        if (changed)
        {
            this.onReordered.run();
        }
    }

    /** A long list scrolls while a row is dragged near its top or bottom edge. */
    private void autoScroll(UIContext context)
    {
        int rowH = this.scroll.scrollItemSize;
        int speed = Math.max(2, rowH / 4);

        if (context.mouseY < this.area.y + rowH / 2)
        {
            this.scroll.scrollBy(-speed);
        }
        else if (context.mouseY > this.area.ey() - rowH / 2)
        {
            this.scroll.scrollBy(speed);
        }
    }

    /** Whether a row can be dragged: a locked modifier or a locked folder stays where it is. */
    private boolean draggable(ModifierListRow row)
    {
        return row.header() ? row.definition() == null || !row.definition().locked() : !row.modifier().locked.get();
    }

    /** Where the dragged row would land, found from the mouse over the rows the list shows. */
    private Zone zoneAt(UIContext context, boolean draggingFolder)
    {
        if (!this.area.isInside(context))
        {
            return null;
        }

        int rowH = this.scroll.scrollItemSize;
        List<Row> rows = new ArrayList<>();

        for (int i = 0; i < this.list.size(); i++)
        {
            ModifierListRow row = this.list.get(i);
            int y = this.area.y + i * rowH - (int) this.scroll.getScroll();

            if (row.header())
            {
                rows.add(new Row(Kind.GROUP, row.folder(), y, rowH, row.members(), !row.collapsed()));
            }
            else
            {
                rows.add(new Row(row.folder().isEmpty() ? Kind.ROOT_TRACK : Kind.GROUP_TRACK, row.folder(), y, rowH, 0, false));
            }
        }

        return VariableDropZones.at(rows, context.mouseY, context.mouseX >= this.area.x + INDENT + 8, draggingFolder);
    }

    /* Rendering */

    @Override
    public void render(UIContext context)
    {
        if (this.pressed >= 0 && this.exists(this.pressed) && !this.dragActive && Window.isMouseButtonPressed(0)
            && Math.max(Math.abs(context.mouseX - this.pressX), Math.abs(context.mouseY - this.pressY)) >= DRAG_THRESHOLD)
        {
            this.dragActive = this.stack != null && !this.isFiltering() && this.draggable(this.list.get(this.pressed));
        }

        if (this.dragActive)
        {
            this.zone = this.zoneAt(context, this.list.get(this.pressed).header());
            this.autoScroll(context);
        }

        super.render(context);

        if (this.dragActive)
        {
            UIDropZoneOverlay.render(context, this.area, this.zone, this.scroll.scrollItemSize, 0);
        }
    }

    @Override
    protected void renderElementPart(UIContext context, ModifierListRow row, int i, int x, int y, boolean hover, boolean selected)
    {
        if (row.header())
        {
            this.renderHeader(context, row, x, y, hover);
        }
        else
        {
            this.renderModifier(context, row, x, y, hover);
        }
    }

    private void renderHeader(UIContext context, ModifierListRow row, int x, int y, boolean hover)
    {
        int rowH = this.scroll.scrollItemSize;
        int midY = y + rowH / 2;
        int color = ModifierFolderHeader.colorOf(row.folder(), row.definition() == null ? -1 : row.definition().color());
        int right = this.area.ex();
        int muted = Colors.setA(Colors.WHITE, hover ? 1F : 0.75F);

        /* The colour of the folder: a bar and a soft gradient at the left, as in the context menus */
        context.batcher.box(x, y, x + 2, y + rowH, Colors.A100 | color);
        context.batcher.gradientHBox(x + 2, y, x + 24, y + rowH, Colors.A25 | color, color & Colors.RGB);

        context.batcher.icon(row.collapsed() ? Icons.HORIZONTAL_ARROW : Icons.VERTICAL_ARROW, muted, right - HEADER_ICON_W, midY - 8);
        context.batcher.icon(Icons.FOLDER, muted, right - HEADER_ICON_W * 2, midY - 8);

        if (row.definition() != null && row.definition().locked())
        {
            context.batcher.icon(Icons.LOCKED, muted, right - HEADER_ICON_W * 3, midY - 8);
        }

        String name = context.batcher.getFont().limitToWidth(ModifierFolderNames.getLabel(row.folder()), Math.max(20, this.area.w - TEXT_INSET - 8 - HEADER_ICON_W * 3));

        context.batcher.textShadow(name, x + TEXT_INSET + 4, y + (rowH - context.batcher.getFont().getHeight()) / 2, hover ? Colors.HIGHLIGHT : Colors.WHITE);
    }

    private void renderModifier(UIContext context, ModifierListRow row, int x, int y, boolean hover)
    {
        Modifier element = row.modifier();
        int rowH = this.scroll.scrollItemSize;
        int midY = y + rowH / 2;
        int indent = row.folder().isEmpty() ? 0 : INDENT;
        int left = x + indent;
        boolean enabled = element.enabled.get() && !element.muted.get();
        int dotColor = enabled
            ? (Colors.A100 | BBSSettings.primaryColor.get())
            : Colors.GRAY;

        /* The hierarchy line of a folder: down the left of its modifiers, ending at the last one */
        if (indent > 0)
        {
            int line = Colors.setA(Colors.WHITE, 0.25F);

            context.batcher.box(x + 5, y, x + 6, row.last() ? midY + 1 : y + rowH, line);
            context.batcher.box(x + 5, midY, x + INDENT - 1, midY + 1, line);
        }

        IModifierClientDescriptor descriptor = ModifierClientDescriptors.INSTANCE.get(element.getType());
        Icon icon = descriptor == null ? Icons.MORE : descriptor.getIcon();

        /* The icon of the type starts the row with its own colors (dimmed when the modifier is off), then the dot of its state */
        context.batcher.icon(icon, enabled ? Colors.WHITE : DISABLED_ICON, left + TEXT_INSET, midY - icon.h / 2);

        int dotX = left + TEXT_INSET + icon.w + ICON_GAP;

        context.batcher.box(dotX, midY - DOT_SIZE / 2, dotX + DOT_SIZE, midY + DOT_SIZE / 2, dotColor);

        String type = element.getType().toString();
        String id = element.instanceId.get();
        String shortId = ModifierLabels.shortId(id);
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
    protected String elementToString(UIContext context, int i, ModifierListRow row)
    {
        if (row.header())
        {
            return row.folder();
        }

        String type = row.modifier().getType().toString();
        String id = row.modifier().instanceId.get();
        String shortId = ModifierLabels.shortId(id);

        /* Filter / search still matches type + id; enabled state is visual only. */
        return type + " · " + shortId;
    }
}
