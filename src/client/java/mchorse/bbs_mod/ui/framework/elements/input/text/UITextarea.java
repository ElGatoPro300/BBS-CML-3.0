package mchorse.bbs_mod.ui.framework.elements.input.text;

import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IFocusedUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UISurfaceControl;
import mchorse.bbs_mod.ui.framework.elements.input.text.undo.TextEditUndo;
import mchorse.bbs_mod.ui.framework.elements.input.text.utils.Cursor;
import mchorse.bbs_mod.ui.framework.elements.input.text.utils.TextLine;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.ITextColoring;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Scroll;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.undo.UndoManager;

import org.joml.Vector2d;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;

public class UITextarea <T extends TextLine> extends UIElement implements IFocusedUIElement, ITextColoring
{
    public Scroll horizontal = new Scroll(new Area());
    public Scroll vertical = new Scroll(this.area);

    public Consumer<String> callback;

    /* Visual properties */
    private boolean background;
    protected int padding = 10;
    protected int lineHeight = 12;
    protected int textColor = Colors.WHITE;
    protected boolean textShadow;
    protected boolean wrapping;

    /* Editing */
    private boolean focused;
    private int dragging;
    protected List<T> text = new ArrayList<>();
    public final Cursor cursor = new Cursor();
    public final Cursor selection = new Cursor(-1, 0);

    /* Last mouse position */
    private int lastMX;
    private int lastMY;
    private long lastClick;

    /* Callback update (to avoid joining a huge array of text every keystroke) */
    private long update;
    private long lastUpdate;

    @SuppressWarnings("rawtypes")
    private UndoManager<UITextarea> undo;

    private int lastW;

    private final TextareaDocumentOps<T> documentOps = new TextareaDocumentOps<>(this);
    private final TextareaLayoutAndCursor<T> layoutAndCursor = new TextareaLayoutAndCursor<>(this);
    private final TextareaRenderer<T> renderer = new TextareaRenderer<>(this);
    private final TextareaKeyHandler<T> keyHandler = new TextareaKeyHandler<>(this);

    public static List<String> splitNewlineString(String string)
    {
        List<String> splits = new ArrayList<>();
        StringBuilder builder = new StringBuilder();

        for (int i = 0, c = string.length(); i < c; i++)
        {
            char character = string.charAt(i);

            if (character == '\n')
            {
                splits.add(builder.toString());
                builder = new StringBuilder();
            }
            else
            {
                builder.append(character);
            }
        }

        splits.add(builder.toString());

        return splits;
    }

    public UITextarea(Consumer<String> callback)
    {
        super();

        this.callback = callback;

        this.horizontal.direction = ScrollDirection.HORIZONTAL;
        this.horizontal.cancelScrollEdge = true;
        this.horizontal.scrollSpeed = this.lineHeight * 2;
        this.vertical.cancelScrollEdge = true;
        this.vertical.scrollSpeed = this.lineHeight * 2;

        this.clear();
    }

    protected FontRenderer getFont()
    {
        return Batcher2D.getDefaultTextRenderer();
    }

    public UITextarea<T> background()
    {
        return this.background(true);
    }

    public UITextarea<T> background(boolean background)
    {
        this.background = background;

        return this;
    }

    public UITextarea<T> padding(int padding)
    {
        this.padding = padding;

        return this;
    }

    public UITextarea<T> lineHeight(int lineHeight)
    {
        this.lineHeight = lineHeight;

        return this;
    }

    public UITextarea<T> wrap()
    {
        return this.wrap(!this.wrapping);
    }

    public UITextarea<T> wrap(boolean wrapping)
    {
        this.wrapping = wrapping;

        return this;
    }

    @Override
    public void setColor(int textColor, boolean textShadow)
    {
        this.textColor = textColor;
        this.textShadow = textShadow;
    }

    @SuppressWarnings("rawtypes")
    public void setText(String text)
    {
        if (!this.text.isEmpty() && this.getText().equals(text))
        {
            return;
        }

        this.text.clear();

        for (String line : text.split("\n"))
        {
            this.text.add(this.createTextLine(line));
        }

        this.cursor.set(0, 0);
        this.selection.set(-1, 0);
        this.horizontal.scrollTo(0);
        this.vertical.scrollTo(0);
        this.undo = new UndoManager<UITextarea>(100).simpleMerge();

        if (this.area.w > 0)
        {
            this.recalculateWrapping();
            this.recalculateSizes();
        }
    }

    @SuppressWarnings("unchecked")
    protected T createTextLine(String line)
    {
        return (T) new TextLine(line);
    }

    public String getText()
    {
        return this.text.stream().map(t -> t.text).collect(Collectors.joining("\n"));
    }

    public List<T> getLines()
    {
        return this.text;
    }

    public int getWrappedWidth()
    {
        return this.area.w - this.padding * 3 - this.getShiftX();
    }

    /* Selection API */

    public boolean isSelected()
    {
        return !this.selection.isEmpty();
    }

    public void startSelecting()
    {
        this.selection.copy(this.cursor);
    }

    public void deselect()
    {
        this.selection.set(-1, 0);
    }

    public void swapSelection()
    {
        if (this.isSelected())
        {
            Cursor temp = new Cursor();

            temp.copy(this.selection);
            this.selection.copy(this.cursor);
            this.cursor.copy(temp);
        }
    }

    public void selectAll()
    {
        this.cursor.set(0, 0);

        this.startSelecting();
        this.cursor.line = this.text.size() - 1;
        this.moveCursorToLineEnd();
    }

    public String getSelectedText()
    {
        if (!this.isSelected())
        {
            return "";
        }

        return this.getText(this.cursor, this.selection);
    }

    public String getText(Cursor a, Cursor b)
    {
        return this.documentOps.getText(a, b);
    }

    public boolean selectGroup(int direction, boolean select)
    {
        return this.documentOps.selectGroup(direction, select);
    }

    public int measureGroup(int direction, Cursor cursor)
    {
        return this.documentOps.measureGroup(direction, cursor);
    }

    public Pair<Cursor, Cursor> findGroup(int direction, Cursor cursor)
    {
        return this.documentOps.findGroup(direction, cursor);
    }

    public boolean selectTextful(String text, boolean reverse)
    {
        return this.documentOps.selectTextful(text, reverse);
    }

    public void checkSelection(boolean selecting)
    {
        if (selecting && !this.isSelected())
        {
            this.startSelecting();
        }
        else if (!selecting && this.isSelected())
        {
            this.deselect();
        }
    }

    /* Writing API */

    public void clear()
    {
        this.setText("");
    }

    protected void changedLine(int i)
    {
        this.calculateWrappedLine(this.text.get(i));
        this.recalculateSizes();
    }

    protected void changedLineAfter(int i)
    {
        while (i < this.text.size())
        {
            this.calculateWrappedLine(this.text.get(i));

            i += 1;
        }

        this.recalculateSizes();
    }

    public void writeNewLine()
    {
        this.documentOps.writeNewLine();
    }

    public void writeCharacter(String character)
    {
        this.documentOps.writeCharacter(character);
    }

    public void writeString(String string)
    {
        this.documentOps.writeString(string);
    }

    public void pasteText(String text)
    {
        TextEditUndo undo = new TextEditUndo(this);

        this.deleteSelection();
        this.writeString(text);

        undo.ready().post(text, this.cursor, this.selection);
        this.undo.pushUndo(undo);
    }

    public String deleteCharacter()
    {
        return this.documentOps.deleteCharacter();
    }

    public void deleteSelection()
    {
        this.documentOps.deleteSelection();
    }

    public boolean hasLine(int line)
    {
        return line >= 0 && line < this.text.size();
    }

    public Cursor getMin()
    {
        return this.selection.isThisLessTo(this.cursor) ? this.selection : this.cursor;
    }

    public Cursor getMax()
    {
        return this.selection.isThisLessTo(this.cursor) ? this.cursor : this.selection;
    }

    /** Where a cursor is in the whole text. */
    public int getIndex(Cursor cursor)
    {
        int index = 0;

        for (int i = 0; i < Math.min(cursor.line, this.text.size()); i++)
        {
            index += this.text.get(i).text.length() + 1;
        }

        return index + (this.hasLine(cursor.line) ? cursor.getOffset(this.text.get(cursor.line).text) : 0);
    }

    /* Moving cursor API */

    public void moveCursor(int x, int y)
    {
        this.moveCursor(x, y, true);
    }

    public void moveCursor(int x, int y, boolean jumpLine)
    {
        this.documentOps.moveCursor(x, y, jumpLine);
    }

    public void moveCursorToLineStart()
    {
        this.cursor.offset = 0;
    }

    public void moveCursorToLineEnd()
    {
        if (this.hasLine(this.cursor.line))
        {
            this.cursor.offset = this.text.get(this.cursor.line).text.length();
        }
    }

    public void moveCursorTo(FontRenderer font, Cursor cursor, int x, int y)
    {
        this.layoutAndCursor.moveCursorTo(font, cursor, x, y);
    }

    public void moveViewportToCursor()
    {
        this.layoutAndCursor.moveViewportToCursor();
    }

    /* Focusable */

    @Override
    public boolean isFocused()
    {
        return this.focused;
    }

    @Override
    public void focus(UIContext context)
    {
        this.focused = true;
    }

    @Override
    public void unfocus(UIContext context)
    {
        this.focused = false;
    }

    @Override
    public void selectAll(UIContext context)
    {
        this.selectAll();
    }

    @Override
    public void unselect(UIContext context)
    {
        this.deselect();
    }

    /* GUI input handling */

    @Override
    public void resize()
    {
        super.resize();

        if (this.lastW != this.area.w)
        {
            this.lastW = this.area.w;

            this.recalculateWrapping();
        }

        this.recalculateSizes();
        this.horizontal.clamp();
        this.vertical.clamp();
    }

    public void recalculate()
    {
        for (T textLine : this.text)
        {
            this.calculateWrappedLine(textLine);
        }

        this.recalculateSizes();
    }

    protected void recalculateWrapping()
    {
        if (this.wrapping)
        {
            for (T textLine : this.text)
            {
                this.calculateWrappedLine(textLine);
            }
        }
    }

    protected void calculateWrappedLine(T textLine)
    {
        if (this.wrapping)
        {
            textLine.calculateWrappedLines(this.getFont(), this.getWrappedWidth());
        }
        else
        {
            textLine.resetWrapping();
        }
    }

    protected void recalculateSizes()
    {
        this.layoutAndCursor.recalculateSizes();
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (this.horizontal.mouseClicked(context) || this.vertical.mouseClicked(context))
        {
            return true;
        }

        boolean wasFocused = this.focused;
        boolean shift = Window.isShiftPressed();

        this.focused = this.area.isInside(context);

        if (this.focused)
        {
            if (context.mouseButton == 0)
            {
                if (System.currentTimeMillis() < this.lastClick)
                {
                    this.selectGroup(0, true);
                    this.lastClick -= 500;
                }
                else
                {
                    if (!shift)
                    {
                        this.deselect();

                        this.dragging = 1;
                    }
                    else if (!this.isSelected())
                    {
                        this.startSelecting();
                    }

                    this.moveCursorTo(this.getFont(), this.cursor, context.mouseX, context.mouseY);
                    this.lastClick = System.currentTimeMillis() + 200;
                }
            }
            else if (context.mouseButton == 2)
            {
                this.dragging = 3;
            }

            this.lastMX = context.mouseX;
            this.lastMY = context.mouseY;
        }

        if (wasFocused != this.focused)
        {
            context.focus(wasFocused ? null : this);
        }

        return this.focused && context.mouseButton != 1;
    }

    @Override
    public boolean subMouseScrolled(UIContext context)
    {
        if (Window.isShiftPressed())
        {
            return this.horizontal.mouseScroll(context);
        }

        return this.vertical.scrollSize >= this.area.h && this.vertical.mouseScroll(context);
    }

    @Override
    public boolean subMouseReleased(UIContext context)
    {
        this.horizontal.mouseReleased(context);
        this.vertical.mouseReleased(context);
        this.dragging = 0;

        return super.subMouseReleased(context);
    }

    @Override
    public boolean subKeyPressed(UIContext context)
    {
        if (!this.focused)
        {
            return false;
        }

        if (context.isPressed(InputCodes.KEY_ESCAPE))
        {
            context.unfocus();

            return true;
        }

        boolean ctrl = Window.isCtrlPressed();
        boolean shift = Window.isShiftPressed();

        TextEditUndo undo = new TextEditUndo(this);

        if (this.handleKeys(context, undo, ctrl, shift))
        {
            this.moveViewportToCursor();
        }

        if (undo.ready)
        {
            this.undo.pushUndo(undo);
        }

        this.update = context.getTick() + 20;
        this.horizontal.clamp();
        this.vertical.clamp();

        return super.subKeyPressed(context);
    }

    @Override
    public boolean subTextInput(UIContext context)
    {
        if (this.focused)
        {
            TextEditUndo undo = new TextEditUndo(this);
            String character = this.getFromChar(context.getInputCharacter());

            if (!character.isEmpty())
            {
                this.deleteSelection();
                this.deselect();
                this.writeCharacter(character);
                this.moveCursor(1, 0);

                undo.ready().post(character, this.cursor, this.selection);
                this.playSound("input");

                this.moveViewportToCursor();
                this.undo.pushUndo(undo);
            }

            return true;
        }

        return false;
    }

    /**
     * Handle multiline text editor keybinds
     */
    protected boolean handleKeys(UIContext context, TextEditUndo undo, boolean ctrl, boolean shift)
    {
        return this.keyHandler.handleKeys(context, undo, ctrl, shift, this.undo);
    }

    /* Kinda annoying with Minecraft's sound */
    protected void playSound(String event)
    {}

    protected String getFromChar(char typedChar)
    {
        return String.valueOf(typedChar);
    }

    protected void keyNewLine(TextEditUndo undo)
    {
        this.deleteSelection();
        this.deselect();
        this.writeNewLine();

        undo.postText += "\n";
    }

    protected void keyBackspace(TextEditUndo undo, boolean ctrl)
    {
        int measure = ctrl ? Math.max(Math.abs(this.measureGroup(-1, this.cursor)), 1) : 1;

        for (int i = 0; i < measure; i++)
        {
            undo.text = this.deleteCharacter() + undo.text;
        }
    }

    protected void keyTab(boolean shift, TextEditUndo undo)
    {
        undo.ready = false;

        this.getContext().focus(this, shift ? -1 : 1);
    }

    @Override
    public void render(UIContext context)
    {
        this.handleLogic(context);

        if (this.background)
        {
            this.renderBackground(context);
        }

        super.render(context);

        this.renderer.renderContent(context, this.focused);
    }

    protected int getShiftX()
    {
        return 0;
    }

    protected int getHorizontalSize(int w)
    {
        return w + this.padding * 2 + this.getShiftX();
    }

    protected void renderTextLine(UIContext context, String line, int i, int j, int nx, int ny)
    {
        context.batcher.text(line, nx, ny, Colors.WHITE, true);
    }

    protected void renderBackground(UIContext context)
    {
        UISurfaceControl.renderInput(context, this.area, this.focused, this.area.isInside(context));
    }

    protected void renderForeground(FontRenderer font, UIContext context)
    {}

    private void handleLogic(UIContext context)
    {
        if (this.update > this.lastUpdate)
        {
            this.lastUpdate = this.update;

            if (this.callback != null)
            {
                this.callback.accept(this.getText());
            }
        }

        if (this.dragging == 1 && (Math.abs(context.mouseX - this.lastMX) > 4 || Math.abs(context.mouseY - this.lastMY) > 4))
        {
            this.startSelecting();
            this.dragging = 2;
        }

        if (this.focused && this.dragging == 2)
        {
            this.moveCursorTo(this.getFont(), this.cursor, context.mouseX, context.mouseY);
            this.moveViewportToCursor();
        }

        if (this.dragging == 3)
        {
            this.horizontal.scrollBy(this.lastMX - context.mouseX);
            this.vertical.scrollBy(this.lastMY - context.mouseY);

            this.lastMX = context.mouseX;
            this.lastMY = context.mouseY;
        }

        this.horizontal.drag(context);
        this.vertical.drag(context);
    }

    protected Vector2d getCursorPosition(FontRenderer font, Cursor cursor)
    {
        return this.layoutAndCursor.getCursorPosition(font, cursor);
    }
}
