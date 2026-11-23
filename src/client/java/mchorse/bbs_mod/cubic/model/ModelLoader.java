package mchorse.bbs_mod.cubic.model;

import java.util.HashSet;
import java.util.LinkedList;
import java.util.Queue;
import java.util.Set;

public class ModelLoader implements Runnable
{
    private ModelManager manager;
    private Thread thread;
    private Queue<String> queue = new LinkedList<>();
    private final Set<String> pending = new HashSet<>();

    public ModelLoader(ModelManager manager)
    {
        this.manager = manager;
    }

    public synchronized void add(String key)
    {
        if (!this.pending.add(key)) return;
        this.queue.offer(key);

        if (this.thread == null)
        {
            this.thread = new Thread(this, "BBS model loader");
            this.thread.start();
        }
    }

    @Override
    public void run()
    {
        while (true)
        {
            String model;
            synchronized (this)
            {
                model = this.queue.poll();
                if (model == null)
                {
                    this.thread = null;
                    return;
                }
            }

            try
            {
                this.manager.loadModel(model);
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
            finally
            {
                synchronized (this) { this.pending.remove(model); }
            }
        }
    }
}
