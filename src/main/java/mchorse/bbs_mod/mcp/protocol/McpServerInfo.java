package mchorse.bbs_mod.mcp.protocol;

/**
 * How the server presents itself.
 *
 * @param instructions what the model is told about using the tools together
 */
public record McpServerInfo(String name, String version, String instructions)
{}
