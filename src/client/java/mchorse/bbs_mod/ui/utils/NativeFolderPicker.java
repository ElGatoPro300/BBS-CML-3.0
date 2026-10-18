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
            SDL_DialogFileCallback cb = SDL_DialogFileCallback.create((userdata, filelist, filter) ->
            {
                String selected = null;

                if (filelist != 0L)
                {
                    long pathPtr = MemoryUtil.memGetAddress(filelist);

                    if (pathPtr != 0L)
                    {
                        selected = MemoryUtil.memUTF8(pathPtr);
                    }
                }

                String finalSelected = selected;
                client.execute(() -> callback.accept(finalSelected == null ? null : new File(finalSelected)));
            });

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
