package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.l10n.keys.IKey;

import net.minecraft.client.MinecraftClient;

import org.lwjgl.util.tinyfd.TinyFileDialogs;

import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/** Opens a native folder dialog without blocking the client render thread. */
public final class NativeFolderPicker
{
    public static void select(IKey title, File initial, Consumer<File> callback)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        String dialogTitle = title.get();
        String initialPath = initial.getAbsolutePath();

        CompletableFuture.supplyAsync(() -> TinyFileDialogs.tinyfd_selectFolderDialog(dialogTitle, initialPath))
            .whenComplete((selected, error) -> client.execute(() ->
            {
                if (error != null)
                {
                    LoggerFactory.getLogger(NativeFolderPicker.class).warn("Unable to open folder picker", error);
                }

                callback.accept(error != null || selected == null ? null : new File(selected));
            }));
    }

    private NativeFolderPicker()
    {}
}
