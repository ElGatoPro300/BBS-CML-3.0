import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.graphics.window.Window;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.function.BooleanSupplier;

/** Checks actual GLFW clipboard reads and restores the previous clipboard text. */
public final class ClipboardClientCheck implements BBSAddonMod
{
    private boolean tested;

    private static void require(boolean condition, String message)
    {
        if (!condition) throw new AssertionError(message);
    }

    private static void awaitClipboard(BooleanSupplier condition, String message) throws InterruptedException
    {
        for (int i = 0; i < 30; i++)
        {
            if (condition.getAsBoolean()) return;
            Thread.sleep(10L);
        }
        throw new AssertionError(message);
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) ->
            ScreenEvents.afterRender(screen).register((current, draw, x, y, delta) ->
            {
                if (this.tested || client.getOverlay() != null) return;
                this.tested = true;
                try
                {
                    this.check();
                    System.out.println("PASS: repeated invalid clipboard probes are silent; valid maps, lists and verification keys still work");
                }
                catch (Throwable error)
                {
                    System.err.println("FAIL: clipboard probes");
                    error.printStackTrace();
                }
                client.scheduleStop();
            }));
    }

    private void check() throws InterruptedException
    {
        String previous = Window.getClipboard();
        PrintStream originalError = System.err;
        ByteArrayOutputStream errors = new ByteArrayOutputStream();
        try (PrintStream capture = new PrintStream(errors))
        {
            System.setErr(capture);
            for (String text : new String[] {"", "plain clipboard text", "{", "[", "[22:09:54] [IO-Worker-6/ERROR] Film project operation failed\njava.nio.file.InvalidPathException", "{\"broken\": [}"})
            {
                Window.setClipboard(text);
                for (int i = 0; i < 3; i++)
                {
                    require(Window.getClipboardMap() == null, "Invalid text was accepted as a map");
                    require(Window.getClipboardMap("replay") == null, "Invalid text passed verification");
                    require(Window.getClipboardList() == null, "Invalid text was accepted as a list");
                }
            }
            Window.setClipboard("{\"replay\":true,\"value\":42}");
            awaitClipboard(() -> Window.getClipboardMap() != null && Window.getClipboardMap().getInt("value") == 42, "Valid map was lost");
            awaitClipboard(() -> Window.getClipboardMap("replay") != null, "Valid verification key was rejected");
            require(Window.getClipboardMap("missing") == null, "Missing verification key was accepted");
            require(Window.getClipboardList() == null, "Map was accepted as a list");
            Window.setClipboard("[1, 2, 3]");
            awaitClipboard(() -> Window.getClipboardList() != null && Window.getClipboardList().size() == 3, "Valid list was lost");
            require(Window.getClipboardMap() == null, "List was accepted as a map");
            require(errors.size() == 0, "Clipboard probes wrote errors: " + errors);
        }
        finally
        {
            System.setErr(originalError);
            Window.setClipboard(previous);
        }
    }
}
