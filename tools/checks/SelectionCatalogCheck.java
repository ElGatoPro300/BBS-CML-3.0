import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.dashboard.panels.selection.SelectionProjectCatalog;
import mchorse.bbs_mod.utils.repos.IRepository;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Client regression: nonblocking scans, refresh bursts, stale results and failure recovery. */
public final class SelectionCatalogCheck implements BBSAddonMod
{
    private final SelectionProjectCatalog catalog = new SelectionProjectCatalog();
    private final ConcurrentLinkedQueue<Consumer<Collection<String>>> scans = new ConcurrentLinkedQueue<>();
    private final AtomicInteger modelReads = new AtomicInteger();
    private final AtomicInteger audioReads = new AtomicInteger();
    private Thread clientThread;
    private Field manager;
    private Object originalModels;
    private Object originalAudio;
    private ContentType remote;
    private int remoteReads;
    private int published;
    private int failures;
    private int stage;
    private long deadline;
    private volatile boolean fail;

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }

    private static IRepository<ValueGroup> repository(Consumer<Consumer<Collection<String>>> read)
    {
        return (IRepository<ValueGroup>) Proxy.newProxyInstance(IRepository.class.getClassLoader(), new Class<?>[] {IRepository.class},
            (proxy, method, args) ->
            {
                if (!method.getName().equals("requestKeys"))
                {
                    throw new AssertionError("Unexpected repository call: " + method.getName());
                }
                read.accept((Consumer<Collection<String>>) args[0]);
                return null;
            });
    }

    private void initialize() throws Exception
    {
        checkActorSample(null);
        checkActorSample(new Film());
        this.clientThread = Thread.currentThread();
        this.deadline = System.nanoTime() + 30_000_000_000L;
        this.manager = ContentType.class.getDeclaredField("manager");
        this.manager.setAccessible(true);
        this.originalModels = this.manager.get(ContentType.MODELS);
        this.originalAudio = this.manager.get(ContentType.AUDIOS);
        this.manager.set(ContentType.MODELS, (Supplier<IRepository<?>>) () -> repository(callback ->
        {
            require(Thread.currentThread() != this.clientThread, "Model scan blocked the client");
            this.modelReads.incrementAndGet();
            if (this.fail)
            {
                throw new IllegalStateException("Expected scan failure");
            }
            this.scans.add(callback);
        }));
        this.manager.set(ContentType.AUDIOS, (Supplier<IRepository<?>>) () -> repository(callback ->
        {
            require(Thread.currentThread() != this.clientThread, "Audio scan blocked the client");
            this.audioReads.incrementAndGet();
            callback.accept(List.of("sound.wav"));
        }));
        this.remote = new ContentType("fixture", () -> repository(callback ->
        {
            require(Thread.currentThread() == this.clientThread, "Remote request left the client thread");
            this.remoteReads++;
            callback.accept(List.of("shared", "film", "folder/"));
        }), dashboard -> null);
    }

    private static void checkActorSample(Film film)
    {
        BaseFilmController controller = new BaseFilmController(film)
        {
            @Override
            public Map<String, Integer> getActors()
            {
                return Map.of("replay", 42);
            }

            @Override
            public int getTick()
            {
                return 0;
            }
        };

        require(controller.getActorSample(null, 0F) == null,
            "Home or an empty film must allow normal actor rendering");
        System.out.println("PASS: actor lookup with " + (film == null ? "no loaded film" : "an empty film"));
    }

    private void update()
    {
        this.catalog.update(List.of(this.remote, ContentType.MODELS, ContentType.AUDIOS), owners ->
        {
            require(Thread.currentThread() == this.clientThread, "Result applied off the client thread");
            require(owners.containsKey("new") && !owners.containsKey("old"), "Stale result published");
            require(owners.get("shared") == this.remote && !owners.containsKey("folder/"), "Routing changed");
            this.published++;
        }, error -> this.failures++);
    }

    private boolean frame() throws Exception
    {
        require(System.nanoTime() < this.deadline, "Catalog fixture timed out");
        if (this.stage == 0)
        {
            for (int i = 0; i < 10; i++) this.catalog.request();
            this.update();
            this.stage = 1;
        }
        else if (this.stage == 1 && !this.scans.isEmpty() && this.audioReads.get() == 1)
        {
            for (int i = 0; i < 10; i++)
            {
                this.catalog.request();
                this.update();
            }
            require(this.modelReads.get() == 1 && this.remoteReads == 1 && this.published == 0,
                "Refresh burst started duplicate scans or waited for I/O");
            this.scans.remove().accept(List.of("old"));
            this.stage = 2;
        }
        else if (this.stage == 2)
        {
            this.update();
            if (!this.scans.isEmpty())
            {
                this.scans.remove().accept(List.of("new", "shared"));
                this.stage = 3;
            }
        }
        else if (this.stage == 3)
        {
            this.update();
            if (this.published == 1)
            {
                require(this.modelReads.get() == 2 && this.remoteReads == 2, "Queued refresh was lost");
                this.fail = true;
                this.catalog.request();
                this.stage = 4;
            }
        }
        else if (this.stage == 4)
        {
            this.update();
            if (this.failures == 1)
            {
                this.fail = false;
                this.catalog.request();
                this.stage = 5;
            }
        }
        else if (this.stage == 5)
        {
            this.update();
            Consumer<Collection<String>> scan = this.scans.poll();
            if (scan != null) scan.accept(List.of("new", "shared"));
            if (this.published == 2)
            {
                require(this.failures == 1, "Failure repeated after recovery");
                System.out.println("PASS: home scans off client thread, coalescing, stale-result rejection, routing and failure recovery");
                return true;
            }
        }
        return false;
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) ->
            ScreenEvents.afterRender(screen).register((current, draw, x, y, delta) ->
            {
                if (client.getOverlay() != null || this.stage == 6) return;
                try
                {
                    if (this.clientThread == null) this.initialize();
                    if (!this.frame()) return;
                    this.manager.set(ContentType.MODELS, this.originalModels);
                    this.manager.set(ContentType.AUDIOS, this.originalAudio);
                    this.stage = 6;
                    client.scheduleStop();
                }
                catch (Throwable error)
                {
                    error.printStackTrace();
                    System.exit(1);
                }
            }));
    }
}
