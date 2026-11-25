package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.resources.Link;

import org.apache.commons.io.IOUtils;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Community banners shown on the film home screen.
 *
 * <p>The list lives in the CML-NEWS repository, so adding an entry there is all it
 * takes for the mod to pick it up. Everything happens on one daemon thread, and the
 * banner is only published once its image is on disk, so the render thread never
 * waits on the network.</p>
 *
 * <p>Images are downloaded into the assets folder rather than going through
 * {@code URLSourcePack}, which converts through FFMpeg and would both block the
 * render thread and fail outright when FFMpeg is not set up.</p>
 *
 * <p>Call {@link #ensureLoaded()} from the home/dashboard lifecycle before reading
 * banners — {@link #get()} no longer starts the loader as a side effect.</p>
 */
public class Banners
{
    private static final String MANIFEST = "https://raw.githubusercontent.com/BBSCommunity/CML-NEWS/main/Banners_Panel/banners.json";
    /** The texture picker skips anything under textures/banners, which is what we want. */
    private static final String FOLDER = "textures/banners/online";
    private static final String CACHE = "banners.json";
    private static final int TIMEOUT = 5000;
    private static final long ROTATE_MS = 8000L;
    private static final long FADE_MS = 500L;

    /** Replaced wholesale as downloads land, so readers never see a half built list. */
    private static volatile List<Banner> ready = Collections.emptyList();
    private static final AtomicBoolean STARTED = new AtomicBoolean(false);

    /**
     * Start the background download once. Owned by home/dashboard open — not by
     * incidental {@link #get()} calls during render.
     */
    public static void ensureLoaded()
    {
        if (!STARTED.compareAndSet(false, true))
        {
            return;
        }

        Thread thread = new Thread(Banners::load, "BBS banner panel");

        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY + 1);
        thread.start();
    }

    /** The banner to show right now, or null while the first one is still downloading. */
    public static Banner get()
    {
        return at(0);
    }

    /** The banner being faded out, so the two can be cross faded. */
    public static Banner getPrevious()
    {
        return at(-1);
    }

    /** How far the current banner has faded in, 0 to 1. */
    public static float getFade()
    {
        if (ready.size() < 2)
        {
            return 1F;
        }

        float fade = System.currentTimeMillis() % ROTATE_MS / (float) FADE_MS;

        return fade >= 1F ? 1F : fade;
    }

    private static Banner at(int offset)
    {
        List<Banner> banners = ready;
        int size = banners.size();

        if (size == 0)
        {
            return null;
        }

        /* Which one is up is derived from the clock, so there is no timer to tick */
        int index = (int) (System.currentTimeMillis() / ROTATE_MS % size);

        return banners.get(((index + offset) % size + size) % size);
    }

    private static void load()
    {
        try
        {
            File folder = new File(BBSMod.getAssetsFolder(), FOLDER);

            folder.mkdirs();

            File cache = new File(folder, CACHE);
            String json = fetch(MANIFEST);

            if (json == null)
            {
                /* Offline: fall back to whatever the last successful run saw */
                json = cache.isFile() ? new String(Files.readAllBytes(cache.toPath()), StandardCharsets.UTF_8) : null;
            }
            else
            {
                Files.write(cache.toPath(), json.getBytes(StandardCharsets.UTF_8));
            }

            if (json == null)
            {
                return;
            }

            List<Banner> banners = parse(json);

            /* Shuffled so the rotation is not the same order for everybody */
            Collections.shuffle(banners);

            List<Banner> downloaded = new ArrayList<>();

            for (Banner banner : banners)
            {
                File file = new File(folder, banner.file);

                if (!file.isFile())
                {
                    download(banner.url, file);
                    Thread.yield();
                    Thread.sleep(35L);
                }

                if (file.isFile())
                {
                    downloaded.add(banner);
                }
            }

            /* Published in one go. Growing the list as downloads land would keep
             * changing the modulo behind the rotation, which reads as the banner
             * flicking through images at random on a cold cache. */
            ready = downloaded;
        }
        catch (Exception e)
        {
            /* A missing banner is not worth bothering anybody about */
        }
    }

    /** Manifest is a flat array of {@code {"url": ..., "author": ...}}. */
    private static List<Banner> parse(String json)
    {
        List<Banner> banners = new ArrayList<>();
        BaseType data = DataToString.fromString(json);

        if (!(data instanceof ListType list))
        {
            return banners;
        }

        for (int i = 0; i < list.size(); i++)
        {
            MapType map = list.getMap(i, null);

            if (map == null)
            {
                continue;
            }

            String url = map.getString("url");

            if (url != null && !url.isEmpty())
            {
                banners.add(new Banner(url, map.getString("author")));
            }
        }

        return banners;
    }

    private static String fetch(String url) throws Exception
    {
        URLConnection connection = open(url);

        try (InputStream stream = connection.getInputStream())
        {
            return IOUtils.toString(stream, StandardCharsets.UTF_8);
        }
        catch (Exception e)
        {
            return null;
        }
    }

    private static void download(String url, File file) throws Exception
    {
        URLConnection connection = open(url);

        try (InputStream stream = connection.getInputStream();
             FileOutputStream out = new FileOutputStream(file))
        {
            IOUtils.copy(stream, out);
        }
        catch (Exception e)
        {
            file.delete();
        }
    }

    private static URLConnection open(String url) throws Exception
    {
        URLConnection connection = new URL(url).openConnection();

        connection.setRequestProperty("User-Agent", "curl/8.9.0");
        connection.setRequestProperty("Accept", "*/*");
        connection.setConnectTimeout(TIMEOUT);
        connection.setReadTimeout(TIMEOUT);

        return connection;
    }

    public static class Banner
    {
        public final String url;
        public final String author;
        public final String file;
        public final Link link;

        public Banner(String url, String author)
        {
            this.url = url;
            this.author = author == null ? "" : author;
            this.file = fileName(url);
            this.link = Link.assets(FOLDER + "/" + this.file);
        }

        /** Last path segment, stripped of anything that has no business in a filename. */
        private static String fileName(String url)
        {
            String name = url.substring(url.lastIndexOf('/') + 1).replaceAll("[^A-Za-z0-9._-]", "_");

            return name.isEmpty() ? "banner.png" : name;
        }
    }
}
