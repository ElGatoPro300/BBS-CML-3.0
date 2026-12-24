package mchorse.bbs_mod.ui.input;

import java.util.List;

/**
 * Pages of the keyboard on the screen and the key that is picked in it.
 */
public final class ScreenKeyboard
{
    public static final int COLUMNS = 10;
    public static final int ROWS = 4;

    private static final int PAGE_LETTERS = 0;
    private static final int PAGE_SYMBOLS = 1;

    private static final List<String[]> PAGES = List.of(
        new String[] {"1234567890", "qwertyuiop", "asdfghjkl-", "zxcvbnm_./"},
        new String[] {"1234567890", "+-*/=%^<>~", "()[]{}\"'\\|", ".,:;!?@#$&"},
        new String[] {"áàâãäåāąæç", "éèêëēęíìîï", "ñńóòôõöøőœ", "úùûüűýÿśßż"},
        new String[] {"йцукенгшщз", "хъфывапрол", "джэячсмить", "бюёієїґў.-"}
    );

    private int page;
    private int column;
    private int row;
    private boolean shift;

    /** @param numbers whether to start where the numbers and the operators are */
    public void open(boolean numbers)
    {
        this.page = numbers ? PAGE_SYMBOLS : PAGE_LETTERS;
        this.column = numbers ? 0 : 4;
        this.row = numbers ? 0 : 2;
        this.shift = false;
    }

    public void nextPage()
    {
        this.page = (this.page + 1) % PAGES.size();
    }

    public void toggleShift()
    {
        this.shift = !this.shift;
    }

    public boolean isShift()
    {
        return this.shift;
    }

    public int getColumn()
    {
        return this.column;
    }

    public int getRow()
    {
        return this.row;
    }

    /** Goes round the edges. */
    public void move(int dx, int dy)
    {
        this.column = Math.floorMod(this.column + dx, COLUMNS);
        this.row = Math.floorMod(this.row + dy, ROWS);
    }

    public char getKey(int column, int row)
    {
        char key = PAGES.get(this.page)[row].charAt(column);

        return this.shift ? Character.toUpperCase(key) : key;
    }

    /** @return the picked character; a capital letter is only for one key, as on a phone */
    public char type()
    {
        char key = this.getKey(this.column, this.row);

        this.shift = false;

        return key;
    }
}
