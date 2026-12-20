package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/**
 * A control drawn across the tracks of the header row of a group: arrows that go to the previous and the next of the group's entries, the
 * number of the one that is on (a click on it asks for a number to jump to) and a check box for one option. The group does not know what the
 * entries are; whoever makes the pager says. Drawing and clicks use the same layout.
 */
public final class UIKeyframeGroupPager
{
    /** The smallest row height the control is drawn on. */
    public static final int MIN_HEIGHT = 12;

    private static final int ARROW = 16;
    private static final int GAP = 14;
    private static final int BOX = 10;
    private static final int PAD = 4;

    private final IntSupplier index;
    private final IntSupplier count;
    private final IntConsumer select;
    private final Runnable ask;
    private final BooleanSupplier option;
    private final Runnable toggleOption;
    private final IKey numberLabel;
    private final IKey optionLabel;

    /**
     * @param index the position of the entry that is on, from 0
     * @param count how many entries there are
     * @param select goes to the entry at a position; it holds it inside the entries there are
     * @param ask asks for the number to jump to
     * @param numberLabel the text of the number, with the position from 1 and the count to format in
     */
    public UIKeyframeGroupPager(IntSupplier index, IntSupplier count, IntConsumer select, Runnable ask, BooleanSupplier option,
        Runnable toggleOption, IKey numberLabel, IKey optionLabel)
    {
        this.index = index;
        this.count = count;
        this.select = select;
        this.ask = ask;
        this.option = option;
        this.toggleOption = toggleOption;
        this.numberLabel = numberLabel;
        this.optionLabel = optionLabel;
    }

    private String number()
    {
        return this.numberLabel.format(this.index.getAsInt() + 1, this.count.getAsInt()).get();
    }

    /** @return where each part starts, from {@code x}: the previous arrow, the number, the next arrow, the check box and the end of it all */
    private int[] zones(FontRenderer font, int x)
    {
        int number = x + ARROW;
        int next = number + font.getWidth(this.number()) + PAD * 2;
        int box = next + ARROW + GAP;

        return new int[] {x, number, next, box, box + BOX + PAD + font.getWidth(this.optionLabel.get())};
    }

    /** @return where the control starts to be centered in the span of {@code width} from {@code areaX}; it starts at the edge when it does not fit */
    private int start(FontRenderer font, int areaX, int width)
    {
        int[] zones = this.zones(font, 0);

        return areaX + Math.max(0, (width - zones[4]) / 2);
    }

    /** Draws the control centered in the span of {@code width} that starts at {@code areaX}. */
    public void render(UIContext context, int areaX, int width, int y, int height)
    {
        FontRenderer font = context.batcher.getFont();
        int[] zones = this.zones(font, this.start(font, areaX, width));
        int middle = y + height / 2;
        boolean row = context.mouseY >= y && context.mouseY < y + height;
        int idle = Colors.mulRGB(Colors.WHITE, 0.55F);
        int textY = middle - font.getHeight() / 2;

        context.batcher.icon(Icons.ARROW_LEFT, row && this.inside(context, zones[0], zones[1]) ? Colors.WHITE : idle, zones[0], middle - 8);
        context.batcher.textShadow(this.number(), zones[1] + PAD, textY, row && this.inside(context, zones[1], zones[2]) ? Colors.WHITE : Colors.setA(Colors.WHITE, 0.8F));
        context.batcher.icon(Icons.ARROW_RIGHT, row && this.inside(context, zones[2], zones[2] + ARROW) ? Colors.WHITE : idle, zones[2], middle - 8);

        boolean over = row && this.inside(context, zones[3], zones[4]);
        int color = over ? Colors.WHITE : idle;

        context.batcher.outline(zones[3], middle - BOX / 2, zones[3] + BOX, middle + BOX / 2, color);

        if (this.option.getAsBoolean())
        {
            context.batcher.box(zones[3] + 2, middle - BOX / 2 + 2, zones[3] + BOX - 2, middle + BOX / 2 - 2, color);
        }

        context.batcher.textShadow(this.optionLabel.get(), zones[3] + BOX + PAD, textY, color);
    }

    /** @return whether the click was on a part of the control and was taken */
    public boolean click(UIContext context, int areaX, int width, int y, int height)
    {
        if (context.mouseY < y || context.mouseY >= y + height)
        {
            return false;
        }

        int[] zones = this.zones(context.batcher.getFont(), this.start(context.batcher.getFont(), areaX, width));

        if (this.inside(context, zones[0], zones[1]))
        {
            this.select.accept(this.index.getAsInt() - 1);
        }
        else if (this.inside(context, zones[1], zones[2]))
        {
            this.ask.run();
        }
        else if (this.inside(context, zones[2], zones[2] + ARROW))
        {
            this.select.accept(this.index.getAsInt() + 1);
        }
        else if (this.inside(context, zones[3], zones[4]))
        {
            this.toggleOption.run();
        }
        else
        {
            return false;
        }

        return true;
    }

    private boolean inside(UIContext context, int from, int to)
    {
        return context.mouseX >= from && context.mouseX < to;
    }
}
