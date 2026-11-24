import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineTextGrid;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineTextGrid.Quad;

import java.util.List;

/**
 * Checks the silhouette of a text made from the quads of its glyphs and a fake atlas, without a graphics context: the cells follow the opaque texels, a sheared (italic) quad
 * keeps them, two quads (bold) make their union, a finer texture gives finer cells, and nothing gives no grid.
 */
public class OutlineTextGridCheck
{
    private static int failures;

    private static void check(boolean condition, String name)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAIL " + name);
        }
    }

    /** An atlas of one texture, 16 x 16 texels (or {@code size}), where the texels given are opaque. */
    private record Atlas(int size, boolean[] opaque) implements OutlineTextGrid.Texels
    {
        @Override
        public int width(int texture)
        {
            return texture == 1 ? this.size : 0;
        }

        @Override
        public int height(int texture)
        {
            return texture == 1 ? this.size : 0;
        }

        @Override
        public boolean opaque(int texture, int x, int y)
        {
            return texture == 1 && this.opaque[y * this.size + x];
        }
    }

    /** The letter L in the 8 x 8 texels at the top left of a 16 x 16 atlas: a column at x = 1 from y = 0 to 6 and a row at y = 6 from x = 1 to 5. */
    private static Atlas letterL()
    {
        boolean[] opaque = new boolean[16 * 16];

        for (int y = 0; y <= 6; y++)
        {
            opaque[y * 16 + 1] = true;
        }

        for (int x = 1; x <= 5; x++)
        {
            opaque[6 * 16 + x] = true;
        }

        return new Atlas(16, opaque);
    }

    /** The quad of the glyph: its top left at (x, y), 8 x 8 pixels, the top edge moved by {@code shear}, cut from the 8 x 8 texels at the top left of the atlas. */
    private static Quad glyph(float x, float y, float shear)
    {
        return new Quad(new float[] {x + shear, x, x + 8F, x + 8F + shear}, new float[] {y, y + 8F, y + 8F, y}, new float[] {0F, 0F, 0.5F, 0.5F}, new float[] {0F, 0.5F, 0.5F, 0F}, 1);
    }

    public static void main(String[] args)
    {
        Atlas atlas = letterL();

        /* A glyph: 7 cells of the column plus 4 more of the row (the corner is shared), at the place of its quad */
        OutlineTextGrid grid = OutlineTextGrid.build(List.of(glyph(10F, 5F, 0F)), atlas);

        check(grid != null, "a glyph has a grid");
        check(grid != null && grid.cell == 1F, "one texel is one pixel here");
        check(grid != null && grid.originX == 10F && grid.originY == 5F, "the grid starts at the corner of the quad");
        check(grid != null && grid.width == 8 && grid.height == 8, "the grid is the size of the quad");
        check(grid != null && grid.count() == 7 + 4, "the cells are the opaque texels: " + (grid == null ? -1 : grid.count()));
        check(grid != null && grid.opaqueAt(1, 0) && grid.opaqueAt(1, 6) && grid.opaqueAt(5, 6), "the column and the row are there");
        check(grid != null && !grid.opaqueAt(0, 0) && !grid.opaqueAt(2, 3) && !grid.opaqueAt(6, 6), "the rest is empty");

        /* Italic: the top moves two pixels to the right, so the grid is two wider and the cells of the top rows move with it */
        OutlineTextGrid italic = OutlineTextGrid.build(List.of(glyph(10F, 5F, 2F)), atlas);

        check(italic != null && italic.width == 10, "a sheared glyph is wider by the shear: " + (italic == null ? -1 : italic.width));
        check(italic != null && italic.opaqueAt(3, 0) && !italic.opaqueAt(1, 0), "the top of an italic glyph is moved to the right");
        check(italic != null && italic.opaqueAt(1, 6), "the bottom stays");

        /* Bold: the glyph twice, a pixel apart: the union (the column twice, the row with one more cell) */
        OutlineTextGrid bold = OutlineTextGrid.build(List.of(glyph(10F, 5F, 0F), glyph(11F, 5F, 0F)), atlas);

        check(bold != null && bold.width == 9, "two glyphs a pixel apart are one wider: " + (bold == null ? -1 : bold.width));
        check(bold != null && bold.opaqueAt(1, 0) && bold.opaqueAt(2, 0) && !bold.opaqueAt(3, 0), "the column is two cells wide");
        check(bold != null && bold.count() == 14 + 4, "the union has the column twice and the row with the cells the column does not cover: " + (bold == null ? -1 : bold.count()));

        /* A finer texture: the same 8 pixels over 16 texels, so the cell is half a pixel */
        boolean[] fine = new boolean[16 * 16];

        for (int y = 0; y < 16; y++)
        {
            fine[y * 16 + 2] = true;
            fine[y * 16 + 3] = true;
        }

        Quad wide = new Quad(new float[] {0F, 0F, 8F, 8F}, new float[] {0F, 8F, 8F, 0F}, new float[] {0F, 0F, 1F, 1F}, new float[] {0F, 1F, 1F, 0F}, 1);
        OutlineTextGrid finer = OutlineTextGrid.build(List.of(wide), new Atlas(16, fine));

        check(finer != null && finer.cell == 0.5F && finer.width == 16, "a texture with twice the texels has cells of half a pixel");
        check(finer != null && finer.opaqueAt(2, 7) && finer.opaqueAt(3, 7) && !finer.opaqueAt(4, 7), "the column of two texels is two cells");

        /* Nothing, or too much */
        check(OutlineTextGrid.build(List.of(), atlas) == null, "no quads, no grid");
        check(OutlineTextGrid.build(List.of(glyph(0F, 0F, 0F), glyph(1000000F, 0F, 0F)), atlas) == null, "a text that would need too many cells has no grid");

        /* A texture the atlas does not know has no texels: the grid exists and is empty */
        Quad unknown = new Quad(new float[] {0F, 0F, 8F, 8F}, new float[] {0F, 8F, 8F, 0F}, new float[] {0F, 0F, 1F, 1F}, new float[] {0F, 1F, 1F, 0F}, 7);
        OutlineTextGrid none = OutlineTextGrid.build(List.of(unknown), atlas);

        check(none != null && none.count() == 0, "a quad of an unknown texture adds nothing");

        if (failures > 0)
        {
            System.out.println(failures + " failed");
            System.exit(1);
        }

        System.out.println("OutlineTextGridCheck OK");
    }
}
