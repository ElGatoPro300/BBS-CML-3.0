package mchorse.bbs_mod.api;

/** Shared boundary between recoverable addon failures and fatal JVM conditions. */
public final class AddonFailures
{
    private AddonFailures()
    {}

    @SuppressWarnings("removal")
    public static void rethrowFatal(Throwable cause)
    {
        if (cause instanceof VirtualMachineError fatal)
        {
            throw fatal;
        }

        if (cause instanceof ThreadDeath fatal)
        {
            throw fatal;
        }
    }
}
