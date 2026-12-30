package mchorse.bbs_mod.mcp.server;

import mchorse.bbs_mod.api.client.editor.FilmEditorException;
import mchorse.bbs_mod.mcp.tools.McpToolException;

import net.minecraft.client.MinecraftClient;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

/** Takes the work of a tool to the thread of the game and waits for it there, where nothing is blocked by waiting. */
public final class ClientThreadCall
{
    private static final long TIMEOUT_SECONDS = 20L;

    /** Runs on the client thread. @return what it returned */
    public static <T> T run(Supplier<T> action) throws InterruptedException
    {
        return wait(MinecraftClient.getInstance().submit(action));
    }

    public static void run(Runnable action) throws InterruptedException
    {
        run(() ->
        {
            action.run();

            return true;
        });
    }

    /** Runs on the client thread something whose answer comes later, such as a film that a server sends. */
    public static <T> T await(Supplier<CompletableFuture<T>> action) throws InterruptedException
    {
        return wait(run(action));
    }

    private static <T> T wait(CompletableFuture<T> future) throws InterruptedException
    {
        try
        {
            return future.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        }
        catch (TimeoutException exception)
        {
            /* What has not started yet must not happen after the model was told that it failed */
            future.cancel(false);

            throw new McpToolException("The game did not answer in time");
        }
        catch (InterruptedException exception)
        {
            future.cancel(false);

            throw exception;
        }
        catch (ExecutionException exception)
        {
            throw translate(exception.getCause());
        }
    }

    private static RuntimeException translate(Throwable cause)
    {
        Throwable failure = cause;

        while (failure instanceof CompletionException && failure.getCause() != null)
        {
            failure = failure.getCause();
        }

        if (failure instanceof FilmEditorException exception)
        {
            return new McpToolException(exception.getReason() + ": " + exception.getMessage(), exception);
        }

        return failure instanceof RuntimeException exception ? exception : new IllegalStateException(failure);
    }

    private ClientThreadCall()
    {}
}
