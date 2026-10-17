import mchorse.bbs_mod.data.DataStorageContext;
import mchorse.bbs_mod.data.types.IntArrayType;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.resources.LinkPaths;
import mchorse.bbs_mod.textures.PixelOperations;
import mchorse.bbs_mod.textures.PixelRegion;
import mchorse.bbs_mod.textures.TextureAnimationOperations;
import mchorse.bbs_mod.textures.TextureBrush;
import mchorse.bbs_mod.textures.TextureHistory;
import mchorse.bbs_mod.textures.TextureLayerOperations;
import mchorse.bbs_mod.textures.TexturePixelActions;
import mchorse.bbs_mod.textures.TextureProject;
import mchorse.bbs_mod.utils.resources.FloodFill;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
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
        try
        {
            new IntArrayType().read(new DataStorageContext(
                new DataInputStream(new ByteArrayInputStream(new byte[] {0, 0, 0, 2, 1, 2}))));
            throw new AssertionError("Truncated pixel array was accepted");
        }
        catch (EOFException expected)
        {}
        catch (IOException unexpected)
        {
            throw new AssertionError(unexpected);
        }
        System.out.println("PASS: fill, path boundaries, layered document roundtrip, resize/paint history, save points, branching, mirrors, alpha lock, animation, pixel budgets");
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
        TextureProject project = new TextureProject();
        int[] pixels = {0x00123456, 0x80112233, 0xffabcdef, 0};
        project.initialize(2, 2, pixels.clone(), "test");
        TextureHistory history = new TextureHistory(project);
        byte[] original = TextureHistory.snapshot(project);
        history.begin();
        require(!history.commit() && !history.isDirty(), "No-op created an undo");
        history.begin();
        project.resize(4, 4, true, 0, 0);
        history.commit();
        history.begin();
        project.layer().pixels.get()[15] = 0xff00ff00;
        history.commit();
        require(history.undo() && project.width.get() == 4 && project.layer().pixels.get()[15] == 0, "Paint undo after resize failed");
        require(history.undo() && Arrays.equals(project.layer().pixels.get(), pixels), "Resize undo lost RGBA");
        require(!history.isDirty(), "Undo to initial save point remained dirty");
        require(history.redo() && project.width.get() == 4, "Resize redo failed");
        require(history.redo() && project.layer().pixels.get()[15] == 0xff00ff00, "Paint redo failed");
        history.markSaved();
        require(!history.isDirty(), "Save point remained dirty");
        history.undo();
        require(history.isDirty(), "Undo away from save point was clean");
        history.redo();
        require(!history.isDirty(), "Redo to save point remained dirty");
        history.undo();
        history.begin();
        project.layer().name.set("new branch");
        history.commit();
        require(history.isDirty() && !history.canRedo(), "Branch reused saved revision");
        TextureHistory.restore(project, original);
        require(Arrays.equals(project.layer().pixels.get(), pixels), "Project restore changed RGBA");
        TextureLayerOperations.duplicate(project, "copy");
        project.layer().pixels.get()[0] = 0xff0000ff;
        require(project.layers.getList().getFirst().pixels.get()[0] == pixels[0], "Duplicate shared pixel array");
        project.layer().visible.set(false);
        require(project.composite(1) == pixels[1], "Hidden layer was composited");
        TextureLayerOperations.remove(project);
        require(project.layers.getList().size() == 1 && project.valid(), "Layer removal broke project");
        TextureBrush brush = new TextureBrush();
        brush.alphaLock = true;
        TexturePixelActions.fill(project, new PixelRegion(0, 0, 2, 2), 0, 0, 0xffff0000, false, brush);
        require(project.layer().pixels.get()[0] == pixels[0], "Alpha lock filled transparent pixels");
        brush.alphaLock = false;
        brush.mirrorX = true;
        brush.stamp(project, 0, 1, 0xffff0000, false, new PixelRegion(0, 0, 2, 2));
        require(project.layer().pixels.get()[2] == 0xffff0000 && project.layer().pixels.get()[3] == 0xffff0000, "Mirrored stamp missed pixel");
        TextureAnimationOperations.enable(project, 2, 1);
        require(project.frameOrder.get().length == 2 && project.valid(), "Frame grid invalid");
        TextureAnimationOperations.append(project, 0, true);
        require(project.height.get() == 3 && project.frameOrder.get().length == 3 && project.valid(), "Frame duplication invalid");
        TextureAnimationOperations.move(project, 0, 1);
        TextureAnimationOperations.remove(project, 0);
        require(project.frameOrder.get().length == 2 && project.valid(), "Frame sequence editing invalid");
        byte[] animation = TextureHistory.snapshot(project);
        TextureProject restored = new TextureProject();
        TextureHistory.restore(restored, animation);
        require(Arrays.equals(restored.frameOrder.get(), project.frameOrder.get()), "Animation order was not persisted");
        require(Arrays.equals(restored.flatten(), project.flatten()), "Layer composite changed after reload");
        require(PixelOperations.blend(0xff000000, 0xffffffff, 0.5F, false, false) == 0xff808080, "Opacity blending incorrect");
        require((PixelOperations.blend(0x80112233, 0xffffffff, 1F, false, true) >>> 24) == 128, "Alpha lock changed alpha");
        history.begin();
        int[] before = project.flatten();
        try
        {
            project.resize(4096, 16384, true, 0, 0);
            throw new AssertionError("Oversize image accepted");
        }
        catch (IllegalArgumentException expected)
        {
            history.cancel();
        }
        require(Arrays.equals(project.flatten(), before), "Failed operation lost pixels");
    }

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }
}
