package mchorse.bbs_mod.api;

/** Immutable metadata. Services are available only in their documented registration/ready phases. */
public record AddonContext(String id, Side side, int apiVersion)
{
    public enum Side
    {
        COMMON, CLIENT
    }
}
