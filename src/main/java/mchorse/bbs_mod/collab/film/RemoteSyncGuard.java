package mchorse.bbs_mod.collab.film;

/**
 * Guards local edit listeners and undo recording while incoming remote film sync packets are
 * being applied to the active {@code Film} instance.
 *
 * <p>Domain-safe pure Java utility using a {@link ThreadLocal} re-entrancy counter and an
 * optional client hook to seal open undo frames before applying remote mutations.</p>
 */
public final class RemoteSyncGuard
{
    private static final ThreadLocal<Integer> APPLY_DEPTH = ThreadLocal.withInitial(() -> 0);

    private static volatile Runnable preApplyHook;

    public static void setPreApplyHook(Runnable hook)
    {
        preApplyHook = hook;
    }

    public static boolean isApplyingRemoteSync()
    {
        Integer depth = APPLY_DEPTH.get();

        return depth != null && depth > 0;
    }

    public static void beforeRemoteApply()
    {
        Runnable hook = preApplyHook;

        if (hook != null)
        {
            hook.run();
        }
    }

    public static Scope enter()
    {
        int current = APPLY_DEPTH.get();

        if (current == 0)
        {
            beforeRemoteApply();
        }

        APPLY_DEPTH.set(current + 1);

        return new Scope();
    }

    private RemoteSyncGuard()
    {}

    public static final class Scope implements AutoCloseable
    {
        private boolean closed;

        private Scope()
        {}

        @Override
        public void close()
        {
            if (this.closed)
            {
                return;
            }

            this.closed = true;

            int next = APPLY_DEPTH.get() - 1;

            if (next <= 0)
            {
                APPLY_DEPTH.remove();
            }
            else
            {
                APPLY_DEPTH.set(next);
            }
        }
    }
}
