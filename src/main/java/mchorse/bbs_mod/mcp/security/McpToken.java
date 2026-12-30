package mchorse.bbs_mod.mcp.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/** The secret that a client has to send. It is never written to the log: {@link #toString()} hides it. */
public final class McpToken
{
    private static final int BYTES = 32;

    private final String value;

    public static McpToken generate()
    {
        byte[] bytes = new byte[BYTES];

        new SecureRandom().nextBytes(bytes);

        return new McpToken(Base64.getUrlEncoder().withoutPadding().encodeToString(bytes));
    }

    /** @return the token that was saved, or null when the text is too short to be one */
    public static McpToken parse(String value)
    {
        String trimmed = value == null ? "" : value.trim();

        return trimmed.length() < BYTES ? null : new McpToken(trimmed);
    }

    private McpToken(String value)
    {
        this.value = value;
    }

    public String reveal()
    {
        return this.value;
    }

    /** Takes the same time wherever the first difference is */
    public boolean matches(String candidate)
    {
        return candidate != null && MessageDigest.isEqual(this.value.getBytes(StandardCharsets.UTF_8), candidate.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public String toString()
    {
        return "McpToken[hidden]";
    }
}
