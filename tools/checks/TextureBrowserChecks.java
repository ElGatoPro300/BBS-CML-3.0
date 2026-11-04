import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.textures.browser.BrowserFileOperations;
import mchorse.bbs_mod.textures.browser.BrowserGridLayout;
import mchorse.bbs_mod.textures.browser.BrowserSelection;
import mchorse.bbs_mod.textures.browser.TextureBrowserState;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/** Run with assertions enabled after compiling main; all file fixtures stay under build/. */
public final class TextureBrowserChecks
{
    public static void main(String[] arguments) throws Exception
    {
        selection();
        navigation();
        geometry();
        files();
        System.out.println("Texture browser checks passed: selection, history, geometry, bundles, conflicts and rollback.");
    }

    private static void selection()
    {
        BrowserSelection<String> selection = new BrowserSelection<>();
        List<String> order = List.of("a", "b", "c", "d", "e");
        selection.select(order, "b", false, false);
        selection.select(order, "e", false, true);
        assert selection.selected().equals(List.of("b", "c", "d", "e"));
        selection.select(order, "c", false, true);
        assert selection.selected().equals(List.of("b", "c")) : "Shrinking a range must remove its old tail";
        selection.select(order, "b", true, false);
        assert selection.selected().equals(List.of("c"));
        selection.select(order, "e", true, false);
        assert selection.selected().equals(List.of("c", "e"));
        selection.replace(List.of());
        assert selection.focused() == null;
    }

    private static void navigation()
    {
        Link first = Link.assets("one/");
        Link second = Link.assets("two/");
        TextureBrowserState state = new TextureBrowserState(first);
        state.current().query = "ext:png";
        state.current().selected = List.of(Link.assets("one/a.png"), Link.assets("one/b.png"));
        state.current().scroll = 124D;
        state.navigate(second);
        state.move(0);
        assert state.current().query.equals("ext:png");
        assert state.current().selected.size() == 2;
        assert state.current().scroll == 124D;
        TextureBrowserState copy = state.copy();
        copy.current().query = "other";
        assert state.current().query.equals("ext:png") : "Duplicated tabs must own their snapshots";
        state.relocate(first, Link.assets("renamed/"));
        assert state.current().selected.getFirst().path.equals("renamed/a.png");
        state.navigate(Link.assets("three/"));
        assert state.history().size() == 2 : "New navigation drops the forward branch";
        assert !state.move(-1);
        assert !state.move(2);
    }

    private static void geometry()
    {
        for (boolean rows : List.of(false, true))
        {
            BrowserGridLayout layout = new BrowserGridLayout(350, 76, rows, rows);

            for (int i = 0; i < 20; i++)
            {
                assert layout.indexAt(layout.x(i) + 2, layout.y(i) + 2, 20) == i;
                assert layout.intersects(i, layout.x(i), layout.y(i), layout.x(i) + 3, layout.y(i) + 3);
            }

            assert layout.indexAt(-1, 20, 20) == -1;
            assert layout.indexAt(1, 1, 20) == -1;
            assert layout.indexAt(350, 50, 20) == -1;
        }
    }

    private static void files() throws Exception
    {
        Path parent = Path.of("build", "texture-browser-checks").toAbsolutePath().normalize();
        Files.createDirectories(parent);
        Path root = Files.createTempDirectory(parent, "files-");
        Path source = Files.createDirectories(root.resolve("source"));
        Path destination = Files.createDirectories(root.resolve("destination"));
        Path image = Files.writeString(source.resolve("skin.png"), "image");
        Files.writeString(Path.of(image + ".mcmeta"), "animation");
        Files.writeString(Path.of(image + ".bbs-texture.dat"), "layers");
        Path target = destination.resolve("skin.png");
        AtomicLong progress = new AtomicLong();
        BrowserFileOperations.transfer(root, image, target, false, false, () -> false, progress::addAndGet);
        assert Files.readString(target).equals("image");
        assert Files.readString(Path.of(target + ".mcmeta")).equals("animation");
        assert Files.readString(Path.of(target + ".bbs-texture.dat")).equals("layers");
        assert Files.exists(image);
        assert progress.get() == 3L;
        expectFailure(() -> BrowserFileOperations.transfer(root, image, target, false, false, () -> false, count -> {}));
        Path other = BrowserFileOperations.unique(target);
        assert !other.equals(target) && !BrowserFileOperations.collides(other);
        BrowserFileOperations.transfer(root, image, other, true, false, () -> false, count -> {});
        assert !Files.exists(image);
        assert Files.exists(Path.of(other + ".mcmeta"));

        Path plain = Files.writeString(source.resolve("plain.png"), "replacement");
        BrowserFileOperations.transfer(root, plain, target, false, true, () -> false, count -> {});
        assert Files.readString(target).equals("replacement");
        assert !Files.exists(Path.of(target + ".mcmeta")) : "Replacing a static image must remove stale animation metadata";
        assert !Files.exists(Path.of(target + ".bbs-texture.dat"));

        Path folder = Files.createDirectories(source.resolve("folder").resolve("nested"));
        Files.writeString(folder.resolve("texture.png"), "nested");
        Path folderTarget = destination.resolve("folder");
        BrowserFileOperations.transfer(root, folder.getParent(), folderTarget, false, false, () -> false, count -> {});
        assert Files.readString(folderTarget.resolve("nested/texture.png")).equals("nested");
        expectFailure(() -> BrowserFileOperations.transfer(root, folderTarget, folderTarget.resolve("inside"), false, false, () -> false, count -> {}));
        expectFailure(() -> BrowserFileOperations.transfer(root, plain, parent.resolve("escape.png"), true, false, () -> false, count -> {}));
        assert Files.exists(plain);

        AtomicLong cancellationProgress = new AtomicLong();
        expectFailure(() -> BrowserFileOperations.transfer(root, other, destination.resolve("cancelled.png"), true, false,
            () -> cancellationProgress.get() > 0L, cancellationProgress::addAndGet));
        assert Files.exists(other) : "Cancellation must restore the moved source";
        assert Files.exists(Path.of(other + ".mcmeta"));
        assert !Files.exists(destination.resolve("cancelled.png"));

        Path locked = source.resolve("missing.png");
        expectFailure(() -> BrowserFileOperations.transfer(root, locked, target, true, true, () -> false, count -> {}));
        assert Files.readString(target).equals("replacement") : "Failed transfers must retain the existing destination";
        assert !BrowserFileOperations.validName("CON.png");
        assert !BrowserFileOperations.validName("../escape.png");
        assert BrowserFileOperations.validName("skin.png");
    }

    private static void expectFailure(Operation operation) throws Exception
    {
        try
        {
            operation.run();
        }
        catch (IOException expected)
        {
            return;
        }

        throw new AssertionError("Expected an IO failure");
    }

    private interface Operation
    {
        void run() throws Exception;
    }
}
