package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.utils.OS;

import net.minecraft.client.Minecraft;

import org.lwjgl.sdl.SDLDialog;
import org.lwjgl.sdl.SDLProperties;
import org.lwjgl.sdl.SDLVideo;
import org.lwjgl.sdl.SDL_DialogFileCallback;
import org.lwjgl.system.MemoryUtil;

import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.Locale;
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

        long window = Minecraft.getInstance().getWindow().handle();

        SDLDialog.SDL_ShowSaveFileDialog(listen((file) ->
            callback.accept(file == null || file.getName().toLowerCase(Locale.ROOT).endsWith(extension) ? file : findFree(file, extension))), 0L, window, null, initialPath);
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

    /** @param callback what is told the file that was chosen, or {@code null}, in the thread of the game */
    private static SDL_DialogFileCallback listen(Consumer<File> callback)
    {
        return SDL_DialogFileCallback.create((userdata, filelist, filter) ->
        {
            long path = filelist == 0L ? 0L : MemoryUtil.memGetAddress(filelist);
            String selected = path == 0L ? null : MemoryUtil.memUTF8(path);

            Minecraft.getInstance().execute(() -> callback.accept(selected == null ? null : new File(selected)));
        });
    }

    private static void select(IKey title, File initial, boolean folders, Consumer<File> callback)
    {
        Minecraft client = Minecraft.getInstance();
        String dialogTitle = title.get();
        String initialPath = initial.getAbsolutePath();
        long window = client.getWindow().handle();

        if (OS.CURRENT == OS.WINDOWS)
        {
            long owner = 0L;

            if (window != 0L)
            {
                int props = SDLVideo.SDL_GetWindowProperties(window);
                owner = SDLProperties.SDL_GetPointerProperty(props, SDLVideo.SDL_PROP_WINDOW_WIN32_HWND_POINTER, 0L);
            }

            long finalOwner = owner;

            CompletableFuture.supplyAsync(() -> WindowsFolderPicker.select(dialogTitle, initialPath, finalOwner, folders), (task) ->
            {
                Thread thread = new Thread(task, "BBS file picker");

                thread.setDaemon(true);
                thread.start();
            }).whenComplete((selected, error) -> client.execute(() ->
            {
                if (error != null)
                {
                    LoggerFactory.getLogger(NativeFolderPicker.class).warn("Unable to open file picker", error);
                }

                callback.accept(error != null || selected == null ? null : new File(selected));
            }));
        }
        else
        {
            SDL_DialogFileCallback cb = listen(callback);

            if (folders)
            {
                SDLDialog.SDL_ShowOpenFolderDialog(cb, 0L, window, initialPath, false);
            }
            else
            {
                SDLDialog.SDL_ShowOpenFileDialog(cb, 0L, window, null, initialPath, false);
            }
        }
    }

    private NativeFolderPicker()
    {}
}
