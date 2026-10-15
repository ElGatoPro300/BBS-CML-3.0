package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.utils.OS;

import net.minecraft.client.MinecraftClient;

import org.lwjgl.glfw.GLFWNativeWin32;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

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

    private static void select(IKey title, File initial, boolean folders, Consumer<File> callback)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        String dialogTitle = title.get();
        String initialPath = initial.getAbsolutePath();
        long owner = OS.CURRENT == OS.WINDOWS ? GLFWNativeWin32.glfwGetWin32Window(client.getWindow().getHandle()) : 0L;

        CompletableFuture.supplyAsync(() -> OS.CURRENT == OS.WINDOWS
                ? WindowsFolderPicker.select(dialogTitle, initialPath, owner, folders)
                : folders ? TinyFileDialogs.tinyfd_selectFolderDialog(dialogTitle, initialPath)
                    : TinyFileDialogs.tinyfd_openFileDialog(dialogTitle, initialPath, null, null, false), (task) ->
            {
                Thread thread = new Thread(task, "BBS file picker");

                thread.setDaemon(true);
                thread.start();
            })
            .whenComplete((selected, error) -> client.execute(() ->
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
