package mchorse.bbs_mod.mcp.protocol;

import java.util.function.Supplier;

/**
 * How the server presents itself.
 *
 * @param instructions what the model is told about using the tools together, asked for on each connection
 */
public record McpServerInfo(String name, String version, Supplier<String> instructions)
{}
