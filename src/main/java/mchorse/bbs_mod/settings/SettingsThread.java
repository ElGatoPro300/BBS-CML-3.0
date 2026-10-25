package mchorse.bbs_mod.settings;

import java.util.LinkedHashMap;
import java.util.Map;

/** Debounced immutable snapshots; shutdown flushes pending connection/preferences. */
public final class SettingsThread implements Runnable
{
    private static SettingsThread instance;

    private final Map<Settings, String> pending = new LinkedHashMap<>();
    private long deadline;

    public static synchronized void add(Settings settings)
    {
        if (instance == null)
        {
            instance = new SettingsThread();
            Thread worker = new Thread(instance, "BBS settings");
            worker.setDaemon(true);
            worker.start();
        }

        instance.pending.put(settings, settings.toJson());
        instance.deadline = System.nanoTime() + 2000000000L;
    }

    public static synchronized void flush()
    {
        if (instance != null)
        {
            instance.write();
            instance = null;
        }
    }

    private void write()
    {
        for (Map.Entry<Settings, String> entry : this.pending.entrySet())
        {
            entry.getKey().saveJson(entry.getKey().file, entry.getValue());
        }

        this.pending.clear();
    }

    @Override
    public void run()
    {
        while (true)
        {
            synchronized (SettingsThread.class)
            {
                if (instance != this)
                {
                    return;
                }

                if (System.nanoTime() >= this.deadline)
                {
                    flush();
                    return;
                }
            }

            try
            {
                Thread.sleep(100L);
            }
            catch (InterruptedException exception)
            {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }
}
