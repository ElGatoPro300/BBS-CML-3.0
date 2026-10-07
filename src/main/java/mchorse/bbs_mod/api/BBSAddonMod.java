package mchorse.bbs_mod.api;

/**
 * An addon entrypoint marker interface.
 *
 * <p>In {@code fabric.mod.json}, the entrypoints are defined with the {@code bbs-addon}
 * and {@code bbs-client-addon} keys.</p>
 */
public interface BBSAddonMod
{
    default int requiredApiVersion()
    {
        return 1;
    }

    /** Called before subscription. Use registration events to obtain initialized services. */
    default void initialize(AddonContext context)
    {}

    /** Called at process shutdown, once for each successfully loaded entrypoint. */
    default void shutdown(AddonContext context)
    {}
}
