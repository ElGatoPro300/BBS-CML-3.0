package mchorse.bbs_mod.mcp.server;

import mchorse.bbs_mod.mcp.protocol.McpDispatcher;
import mchorse.bbs_mod.mcp.protocol.McpRequest;
import mchorse.bbs_mod.mcp.protocol.McpResponse;
import mchorse.bbs_mod.mcp.security.McpRequestGuard;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/** The port that clients of this computer connect to. It opens when it is created and never listens on the network. */
final class McpHttpServer
{
    static final String PATH = "/mcp";

    /** As many calls as can wait for the game at once */
    private static final int THREADS = 4;

    private final McpDispatcher dispatcher;
    private final McpRequestGuard guard;
    private final HttpServer server;
    private final ExecutorService threads;

    McpHttpServer(int port, McpRequestGuard guard, McpDispatcher dispatcher) throws IOException
    {
        this.guard = guard;
        this.dispatcher = dispatcher;
        this.server = HttpServer.create(new InetSocketAddress(InetAddress.getByAddress(new byte[] {127, 0, 0, 1}), port), 0);
        this.threads = Executors.newFixedThreadPool(THREADS, (runnable) ->
        {
            Thread thread = new Thread(runnable, "BBS MCP");

            thread.setDaemon(true);

            return thread;
        });

        this.server.setExecutor(this.threads);
        this.server.createContext(PATH, this::handle);
        this.server.start();
    }

    void stop()
    {
        this.server.stop(0);
        this.threads.shutdownNow();
    }

    private void handle(HttpExchange exchange) throws IOException
    {
        try (exchange)
        {
            send(exchange, this.answer(exchange));
        }
    }

    private McpResponse answer(HttpExchange exchange) throws IOException
    {
        Map<String, String> headers = new HashMap<>();

        /* A header that comes twice is joined, so it matches nothing that is expected */
        exchange.getRequestHeaders().forEach((name, values) -> headers.put(name, String.join(",", values)));

        McpResponse refusal = this.guard.check(new McpRequest(exchange.getRequestMethod(), headers, ""));

        if (refusal != null)
        {
            return refusal;
        }

        if (!exchange.getRequestURI().getPath().equals(PATH))
        {
            return McpResponse.empty(404);
        }

        byte[] body = exchange.getRequestBody().readNBytes(McpRequestGuard.MAX_BODY + 1);

        if (body.length > McpRequestGuard.MAX_BODY)
        {
            return McpResponse.empty(413);
        }

        return this.dispatcher.handle(new McpRequest(exchange.getRequestMethod(), headers, new String(body, StandardCharsets.UTF_8)));
    }

    private static void send(HttpExchange exchange, McpResponse response) throws IOException
    {
        byte[] body = response.body().getBytes(StandardCharsets.UTF_8);

        response.headers().forEach(exchange.getResponseHeaders()::set);

        if (body.length == 0)
        {
            exchange.sendResponseHeaders(response.status(), -1L);

            return;
        }

        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(response.status(), body.length);
        exchange.getResponseBody().write(body);
    }
}
