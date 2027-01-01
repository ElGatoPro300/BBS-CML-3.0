package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.platform.GameKeys;
import mchorse.bbs_mod.utils.OS;

import net.minecraft.client.Minecraft;

import org.lwjgl.glfw.GLFWNativeWin32;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Opens native file and folder dialogs without blocking the client render thread. */
public final class NativeFolderPicker
{
    public static void select(IKey title, File initial, Consumer<File> callback)
    {
        select(title, initial, true, callback);
    }

    public static void selectFile(IKey title, File initial, Consumer<File> callback)
    {
        select(title, initial, false, callback);
    }

    /**
     * Asks where to save a file.
     *
     * @param initial the name that it offers, whose extension the file always has
     */
    public static void saveFile(IKey title, File initial, Consumer<File> callback)
    {
        String name = initial.getName();
        String extension = name.substring(name.lastIndexOf('.'));
        String dialogTitle = title.get();
        String initialPath = initial.getAbsolutePath();

        open(() -> TinyFileDialogs.tinyfd_saveFileDialog(dialogTitle, initialPath, null, null), (file) ->
            callback.accept(file == null || file.getName().toLowerCase(Locale.ROOT).endsWith(extension) ? file : findFree(file, extension)));
    }

    /** With the extension it is another file, which nobody was asked about if it is there already. */
    private static File findFree(File file, String extension)
    {
        File free = new File(file.getPath() + extension);

        for (int i = 2; free.exists(); i++)
        {
            free = new File(file.getPath() + " " + i + extension);
        }

        return free;
    }

    private static void select(IKey title, File initial, boolean folders, Consumer<File> callback)
    {
        Minecraft client = Minecraft.getInstance();
        String dialogTitle = title.get();
        String initialPath = initial.getAbsolutePath();
        long owner = OS.CURRENT == OS.WINDOWS ? GLFWNativeWin32.glfwGetWin32Window(GameKeys.window()) : 0L;

        open(() -> OS.CURRENT == OS.WINDOWS
            ? WindowsFolderPicker.select(dialogTitle, initialPath, owner, folders)
            : folders ? TinyFileDialogs.tinyfd_selectFolderDialog(dialogTitle, initialPath)
                : TinyFileDialogs.tinyfd_openFileDialog(dialogTitle, initialPath, null, null, false), callback);
    }

    private static void open(Supplier<String> dialog, Consumer<File> callback)
    {
        CompletableFuture.supplyAsync(dialog, (task) ->
            {
                Thread thread = new Thread(task, "BBS file picker");

                thread.setDaemon(true);
                thread.start();
            })
            .whenComplete((selected, error) -> Minecraft.getInstance().execute(() ->
            {
                if (error != null)
                {
                    LoggerFactory.getLogger(NativeFolderPicker.class).warn("Unable to open file picker", error);
                }

                callback.accept(error != null || selected == null ? null : new File(selected));
            }));
    }

    private NativeFolderPicker()
    {}
}
