import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.utils.manager.BaseManager;
import mchorse.bbs_mod.utils.manager.DeferredWriter;
import mchorse.bbs_mod.utils.manager.storage.CompressedDataStorage;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Pure-Java checks for the deferred film writer: ordering, coalescing, waiting readers, atomic files. */
public final class DeferredWriterCheck
{
    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }

    private static MapType map(int value)
    {
        MapType map = new MapType();

        map.putInt("v", value);

        return map;
    }

    /** A manager over a folder, saving through the real compressed, atomic storage. */
    private static final class TestManager extends BaseManager<ValueGroup>
    {
        private TestManager(File folder)
        {
            super(() -> folder);

            this.storage = new CompressedDataStorage();
        }

        @Override
        protected ValueGroup createData(String id, MapType mapType)
        {
            ValueGroup group = new ValueGroup(id);

            return group;
        }

        @Override
        protected String getExtension()
        {
            return ".dat";
        }
    }

    public static void main(String[] args) throws Exception
    {
        DeferredWriter writer = DeferredWriter.get();
        File folder = Files.createTempDirectory("deferred-writer-check").toFile();

        /* Writes to one file run in order, and a save still waiting is replaced by the newer one */
        File file = new File(folder, "a.dat");
        List<Integer> written = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch firstStarted = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);

        writer.submit(file, map(1), (f, data) ->
        {
            firstStarted.countDown();
            require(releaseFirst.await(5, TimeUnit.SECONDS), "First write was never released");
            written.add(data.getInt("v"));
        });
        require(firstStarted.await(5, TimeUnit.SECONDS), "Writer did not start");

        /* While the first write is running, queue two more: only the newest must be written */
        writer.submit(file, map(2), (f, data) -> written.add(data.getInt("v")));
        writer.submit(file, map(3), (f, data) -> written.add(data.getInt("v")));

        /* A waiter blocks until the newest queued write is done, never returning on a stale one */
        Thread waiter = new Thread(() -> writer.await(file));
        waiter.start();
        Thread.sleep(100);
        require(waiter.isAlive(), "await returned while a write was in flight");
        releaseFirst.countDown();
        waiter.join(5000);
        require(!waiter.isAlive(), "await never returned");
        require(written.equals(List.of(1, 3)), "Writes were reordered or not coalesced: " + written);

        /* Different files are independent and awaitAll covers all of them */
        List<String> done = Collections.synchronizedList(new ArrayList<>());

        for (String name : List.of("b", "c", "d"))
        {
            writer.submit(new File(folder, name + ".dat"), map(0), (f, data) ->
            {
                Thread.sleep(30);
                done.add(name);
            });
        }

        writer.awaitAll();
        require(done.size() == 3, "awaitAll returned before every write finished: " + done);

        /* A failing write is reported and does not wedge the queue or its waiters */
        File broken = new File(folder, "broken.dat");

        writer.submit(broken, map(0), (f, data) ->
        {
            throw new IllegalStateException("expected failure in the check");
        });
        writer.await(broken);
        require(!writer.submit(broken, map(0), (f, data) ->
        {
            throw new IllegalStateException("expected failure in the check");
        }).get(5, TimeUnit.SECONDS), "A failed write was told as written");
        require(writer.submit(broken, map(9), (f, data) -> done.add("after-failure")).get(5, TimeUnit.SECONDS), "A write was told as failed");
        writer.await(broken);
        require(done.contains("after-failure"), "Queue stalled after a failed write");

        /* Through a real manager: a deferred save is on disk and readable once load returns */
        TestManager manager = new TestManager(folder);
        MapType data = map(42);

        require(manager.saveDeferred("film", data), "Deferred save was refused");
        require(manager.exists("film"), "exists() did not wait for the deferred save");
        require(manager.load("film") != null, "load() did not see the deferred save");

        File saved = manager.getFile("film");

        require(saved.isFile() && saved.length() > 0, "Deferred save did not reach the disk");
        require(!new File(saved.getParentFile(), saved.getName() + ".tmp").exists(), "Temporary file was left behind");

        /* The one who saves through a manager is told how it ended: the target of this one is a folder with something in it */
        CompletableFuture<Boolean> good = new CompletableFuture<>();
        CompletableFuture<Boolean> bad = new CompletableFuture<>();

        require(new File(manager.getFile("blocked"), "child").mkdirs(), "The folder in the way was not made");
        manager.saveDeferred("film", map(43), good::complete);
        manager.saveDeferred("blocked", map(1), bad::complete);
        require(good.get(10, TimeUnit.SECONDS), "A good save was told as failed");
        require(!bad.get(10, TimeUnit.SECONDS), "A save that was not written was told as written");

        /* Replacing an existing file never exposes a half-written one to a reader */
        for (int i = 0; i < 20; i++)
        {
            manager.saveDeferred("film", map(i));
            require(manager.load("film") != null, "Reader saw a missing or corrupt file on save " + i);
        }

        /* rename and delete wait for a pending write of that file */
        manager.saveDeferred("old", map(1));
        require(manager.rename("old", "new"), "rename did not find the pending save");
        require(manager.exists("new") && !manager.exists("old"), "rename left the wrong files");
        manager.saveDeferred("new", map(2));
        require(manager.delete("new") && !manager.exists("new"), "delete raced a pending save");
        writer.awaitAll();
        require(!manager.getFile("new").exists(), "A deleted film came back from a pending save");

        System.out.println("PASS: deferred writer orders, coalesces, waits readers and keeps files whole");
    }
}
