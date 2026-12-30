package mchorse.bbs_mod.mcp.tools;

/** A tool that could not do what it was asked. The message goes to the model, so it can correct itself. */
public class McpToolException extends RuntimeException
{
    public McpToolException(String message)
    {
        super(message);
    }

    public McpToolException(String message, Throwable cause)
    {
        super(message, cause);
    }
}
