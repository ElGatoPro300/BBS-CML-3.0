import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.resources.LinkPaths;
import mchorse.bbs_mod.ui.dashboard.textures.undo.ImageSnapshot;
import mchorse.bbs_mod.ui.dashboard.textures.undo.ImageSnapshotUndo;
import mchorse.bbs_mod.ui.dashboard.textures.undo.PixelsUndo;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.resources.FloodFill;
import mchorse.bbs_mod.utils.resources.Pixels;
import mchorse.bbs_mod.utils.undo.UndoManager;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.Random;

/** Native pixel/history checks without a Minecraft client or OpenGL context. */
public class TextureEditingCheck
{
    public static void main(String[] args)
    {
        checkFill();
        checkPaths();
        checkSnapshots();
        System.out.println("PASS: large fill, 300 randomized connected regions, path boundaries, RGBA snapshots, resize/paint undo and redo");
    }

    private static void checkFill()
    {
        int[] large = new int[2048 * 2048];
        FloodFill.fill(2048, 2048, 1024, 1024, (index) -> large[index], (index) -> large[index] = 1);
        require(Arrays.stream(large).allMatch((value) -> value == 1), "Large fill missed pixels");
        FloodFill.fill(2048, 2048, -1, 0, (index) -> large[index], (index) ->
        {
            throw new AssertionError("Out-of-bounds seed wrote pixels");
        });

        Random random = new Random(9071L);

        for (int sample = 0; sample < 300; sample++)
        {
            int width = 1 + random.nextInt(64);
            int height = 1 + random.nextInt(64);
            int[] actual = random.ints(width * height, 0, 3).toArray();
            int[] expected = actual.clone();
            int seed = random.nextInt(actual.length);
            int target = expected[seed];
            Deque<Integer> queue = new ArrayDeque<>();
            queue.add(seed);
            expected[seed] = 9;

            while (!queue.isEmpty())
            {
                int index = queue.remove();
                int x = index % width;
                int y = index / width;

                for (int next : new int[] {x > 0 ? index - 1 : -1, x + 1 < width ? index + 1 : -1,
                    y > 0 ? index - width : -1, y + 1 < height ? index + width : -1})
                {
                    if (next >= 0 && expected[next] == target)
                    {
                        expected[next] = 9;
                        queue.add(next);
                    }
                }
            }

            FloodFill.fill(width, height, seed % width, seed / width,
                (index) -> actual[index], (index) -> actual[index] = 9);
            require(Arrays.equals(actual, expected), "Fill crossed a disconnected region");
        }
    }

    private static void checkPaths()
    {
        Link oldFolder = Link.assets("models/a/");
        Link newFolder = Link.assets("models/b/");

        require(LinkPaths.relocate(Link.assets("models/a/skin.png"), oldFolder, newFolder)
            .equals(Link.assets("models/b/skin.png")), "Folder rename lost child texture");
        require(!LinkPaths.contains(oldFolder, Link.assets("models/ab/skin.png")), "Prefix matched sibling folder");
        require(!LinkPaths.contains(oldFolder, new Link("minecraft", "models/a/skin.png")), "Prefix crossed sources");
        require(LinkPaths.relocate(null, oldFolder, newFolder) == null, "Null selection was changed");
    }

    private static void checkSnapshots()
    {
        Pixels[] active = {Pixels.fromSize(2, 2)};

        try
        {
            active[0].setColor(0, 0, new Color().set(0x00123456, true));
            active[0].setColor(1, 0, new Color().set(0x80112233, true));
            active[0].setColor(0, 1, new Color().set(0xffabcdef, true));
            ImageSnapshot original = new ImageSnapshot(active[0]);
            Pixels restored = original.restore();

            try
            {
                require(original.matches(restored), "Snapshot changed RGBA pixels");
                require(restored.getColor(0, 0).getARGBColor() == 0x00123456, "Transparent RGB was lost");
            }
            finally
            {
                restored.delete();
            }

            Pixels resized = Pixels.fromSize(4, 4);
            resized.drawPixels(active[0], 0, 0, 4, 4, 0, 0, 2, 2);
            ImageSnapshot larger = new ImageSnapshot(resized);
            UndoManager<Pixels> history = new UndoManager<>();
            history.pushUndo(new ImageSnapshotUndo(original, larger, (pixels) ->
            {
                active[0].delete();
                active[0] = pixels;
            }));
            active[0].delete();
            active[0] = resized;

            PixelsUndo paint = new PixelsUndo();
            paint.setColor(active[0], 3, 3, new Color().set(0xff00ff00, true));
            history.pushUndo(paint);
            require(history.undo(active[0]) && larger.matches(active[0]), "Undo after resizing failed");
            require(history.undo(active[0]) && original.matches(active[0]), "Resize undo failed");
            require(history.redo(active[0]) && larger.matches(active[0]), "Resize redo failed");
            require(history.redo(active[0]) && active[0].getColor(3, 3).getARGBColor() == 0xff00ff00,
                "Paint redo after resizing failed");
            require(!original.matches(active[0]), "Saved state comparison ignored dimensions");
        }
        finally
        {
            active[0].delete();
        }
    }

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }
}
