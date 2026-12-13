package mchorse.bbs_mod.ui.news;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.news.AboutManifest;
import mchorse.bbs_mod.news.AddonCatalogManifest;
import mchorse.bbs_mod.news.NewsArticle;
import mchorse.bbs_mod.news.NewsCatalog;
import mchorse.bbs_mod.news.PriorityAnnouncement;
import mchorse.bbs_mod.resources.Link;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.client.MinecraftClient;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/** Dashboard-owned session. Published state and preferences stay on the client thread. */
public final class NewsService
{
    private static final Logger LOGGER = LoggerFactory.getLogger(NewsService.class);
    private static final String NEWS_FOLDER = "textures/banners/news";
    private static final String ABOUT_FOLDER = "textures/banners/about";
    private static final String ADDONS_FOLDER = "textures/banners/addons";
    private final Path newsAssets = BBSMod.getAssetsFolder().toPath().resolve(NEWS_FOLDER);
    private final Path aboutAssets = BBSMod.getAssetsFolder().toPath().resolve(ABOUT_FOLDER);
    private final Path addonsAssets = BBSMod.getAssetsFolder().toPath().resolve(ADDONS_FOLDER);
    private final NewsSource source = new NewsSource(BBSMod.getLocalPath("cache/news").toPath(), this.newsAssets);
    private final int majorVersion = Integer.parseInt(FabricLoader.getInstance().getModContainer(BBSMod.MOD_ID)
        .orElseThrow().getMetadata().getVersion().getFriendlyString().split("\\.")[0]);
    private final GradualImageDownloader imageLoader = new GradualImageDownloader(this.source, LOGGER);
    private List<NewsArticle> entries = List.of();
    private PriorityAnnouncement priority;
    private AboutManifest about = AboutManifest.empty();
    private boolean aboutLoading;
    private boolean aboutSynced;
    private int aboutGeneration;
    private long aboutRefreshAt;
    private AddonCatalogManifest addons = AddonCatalogManifest.defaults();
    private boolean addonsLoading;
    private boolean addonsSynced;
    private int addonsGeneration;
    private long addonsRefreshAt;
    private String addonsLanguage = "";
    private String language = "";
    private int generation;
    private int revision;
    private long refreshAt;

    private static List<String> candidates(String locale)
    {
        if (locale == null || locale.isBlank() || "en_us".equals(locale))
        {
            return List.of("");
        }

        List<String> list = new ArrayList<>();
        list.add(locale);

        int underscore = locale.indexOf('_');

        if (underscore > 0)
        {
            String language = locale.substring(0, underscore);
            String fallback = language + "_" + language;

            if (!fallback.equals(locale))
            {
                list.add(fallback);
            }
        }

        return list;
    }

    public List<NewsArticle> entries()
    {
        return this.entries;
    }

    public int revision()
    {
        return this.revision;
    }

    public void refresh(String locale)
    {
        this.refreshAbout(false);
        this.refreshAddons(locale, false);

        if (this.language.equals(locale) && System.currentTimeMillis() < this.refreshAt)
        {
            return;
        }

        String normalized = locale == null ? "en_us" : locale.toLowerCase(Locale.ROOT);

        if (!normalized.matches("[a-z]{2,3}_[a-z]{2,3}"))
        {
            normalized = "en_us";
        }

        boolean changed = !this.language.equals(normalized);

        if (!changed && System.currentTimeMillis() < this.refreshAt)
        {
            return;
        }

        this.language = normalized;
        this.refreshAt = System.currentTimeMillis() + 300_000L;
        int request = ++this.generation;
        String selectedLanguage = normalized;

        if (changed)
        {
            this.publish(request, new Snapshot(List.of(), null));
        }

        CompletableFuture.runAsync(() ->
        {
            Snapshot cached = this.load(selectedLanguage, false);
            MinecraftClient.getInstance().execute(() ->
            {
                if (!cached.articles().isEmpty() || cached.priority() != null)
                {
                    this.publish(request, cached);
                }
            });

            Snapshot fetched = this.load(selectedLanguage, true);
            MinecraftClient.getInstance().execute(() -> this.publish(request, fetched));
        });
    }

    private Snapshot load(String locale, boolean online)
    {
        List<NewsArticle> base = this.read("", online);
        List<NewsArticle> articles = "en_us".equals(locale) ? base : NewsCatalog.merge(base, this.read(locale, online));
        PriorityAnnouncement priority = this.readPriority("", online);

        if (!"en_us".equals(locale))
        {
            PriorityAnnouncement localized = this.readPriority(locale, online);

            if (localized != null)
            {
                priority = priority != null && priority.id().equals(localized.id())
                    ? priority.localize(localized)
                    : localized;
            }
        }

        return new Snapshot(articles, priority);
    }

    private PriorityAnnouncement readPriority(String locale, boolean online)
    {
        for (String candidate : candidates(locale))
        {
            try
            {
                PriorityAnnouncement announcement = this.source.readPriority(candidate, online);

                if (announcement != null)
                {
                    return announcement;
                }
            }
            catch (Exception exception)
            {
                LOGGER.debug("Unable to load priority announcement for {} (online={})", candidate, online, exception);

                if (online)
                {
                    PriorityAnnouncement cached = this.readPriority(candidate, false);

                    if (cached != null)
                    {
                        return cached;
                    }
                }
            }
        }

        return null;
    }

    private List<NewsArticle> read(String locale, boolean online)
    {
        for (String candidate : candidates(locale))
        {
            try
            {
                List<NewsArticle> articles = this.source.read(candidate, online);

                if (!articles.isEmpty())
                {
                    return articles;
                }
            }
            catch (Exception exception)
            {
                LOGGER.debug("Unable to load news feed for {} (online={})", candidate, online, exception);

                if (online)
                {
                    List<NewsArticle> cached = this.read(candidate, false);

                    if (!cached.isEmpty())
                    {
                        return cached;
                    }
                }
            }
        }

        return List.of();
    }

    private void publish(int request, Snapshot loaded)
    {
        if (request == this.generation)
        {
            this.entries = List.copyOf(loaded.articles());
            this.priority = loaded.priority();
            this.revision++;
        }
    }

    public PriorityAnnouncement priority()
    {
        return this.priority != null && this.priority.eligible(this.majorVersion, Instant.now()) ? this.priority : null;
    }

    public AboutManifest about()
    {
        return this.about;
    }

    public boolean aboutLoading()
    {
        return this.aboutLoading;
    }

    public boolean aboutSynced()
    {
        return this.aboutSynced;
    }

    public void refreshAbout(boolean force)
    {
        long now = System.currentTimeMillis();

        if (!force && (this.aboutLoading || now < this.aboutRefreshAt))
        {
            return;
        }

        if (force)
        {
            this.imageLoader.resetRetries();
        }

        this.aboutRefreshAt = now + 300_000L;
        this.aboutLoading = true;
        this.revision++;
        int request = ++this.aboutGeneration;

        CompletableFuture.runAsync(() ->
        {
            AboutManifest cached = this.readAboutSafe(false);

            if (cached != null)
            {
                MinecraftClient.getInstance().execute(() ->
                {
                    if (request == this.aboutGeneration)
                    {
                        this.about = cached;
                        this.revision++;
                    }
                });
            }

            AboutManifest fetched = this.readAboutSafe(true);
            AboutManifest resolved = fetched != null ? fetched : cached;

            MinecraftClient.getInstance().execute(() ->
            {
                if (request == this.aboutGeneration)
                {
                    if (resolved != null)
                    {
                        this.about = resolved;
                    }

                    this.aboutSynced = fetched != null;
                    this.aboutLoading = false;
                    this.revision++;
                }
            });
        });
    }

    public AddonCatalogManifest addons()
    {
        return this.addons;
    }

    public boolean addonsLoading()
    {
        return this.addonsLoading;
    }

    public boolean addonsSynced()
    {
        return this.addonsSynced;
    }

    public void refreshAddons(boolean force)
    {
        this.refreshAddons(this.language.isEmpty() ? BBSSettings.language.get() : this.language, force);
    }

    public void refreshAddons(String locale, boolean force)
    {
        String normalized = locale == null ? "en_us" : locale.toLowerCase(Locale.ROOT);

        if (!normalized.matches("[a-z]{2,3}_[a-z]{2,3}"))
        {
            normalized = "en_us";
        }

        long now = System.currentTimeMillis();
        boolean languageChanged = !this.addonsLanguage.equals(normalized);

        if (!force && !languageChanged && (this.addonsLoading || now < this.addonsRefreshAt))
        {
            return;
        }

        if (force)
        {
            this.imageLoader.resetRetries();
        }

        this.addonsLanguage = normalized;
        this.addonsRefreshAt = now + 300_000L;
        this.addonsLoading = true;
        this.revision++;
        int request = ++this.addonsGeneration;
        String selectedLanguage = normalized;

        CompletableFuture.runAsync(() ->
        {
            AddonCatalogManifest cached = this.loadAddonsSafe(selectedLanguage, false);

            if (cached != null && !cached.addons().isEmpty())
            {
                MinecraftClient.getInstance().execute(() ->
                {
                    if (request == this.addonsGeneration)
                    {
                        this.addons = cached;
                        this.revision++;
                    }
                });
            }

            AddonCatalogManifest fetched = this.loadAddonsSafe(selectedLanguage, true);
            AddonCatalogManifest resolved = fetched != null && !fetched.addons().isEmpty()
                ? fetched
                : (cached != null && !cached.addons().isEmpty() ? cached : AddonCatalogManifest.defaults());

            MinecraftClient.getInstance().execute(() ->
            {
                if (request == this.addonsGeneration)
                {
                    this.addons = resolved;
                    this.addonsSynced = fetched != null && !fetched.addons().isEmpty();
                    this.addonsLoading = false;
                    this.revision++;
                }
            });
        });
    }

    private AddonCatalogManifest loadAddonsSafe(String locale, boolean online)
    {
        AddonCatalogManifest base = this.readAddonsSingle("", online);

        if (base == null && online)
        {
            base = this.readAddonsSingle("", false);
        }

        if (base == null)
        {
            return null;
        }

        if (!"en_us".equals(locale))
        {
            for (String candidate : candidates(locale))
            {
                AddonCatalogManifest localized = this.readAddonsSingle(candidate, online);

                if (localized == null && online)
                {
                    localized = this.readAddonsSingle(candidate, false);
                }

                if (localized != null && !localized.addons().isEmpty())
                {
                    return AddonCatalogManifest.merge(base, localized);
                }
            }
        }

        return base;
    }

    private AddonCatalogManifest readAddonsSingle(String locale, boolean online)
    {
        try
        {
            return this.source.readAddons(locale, online);
        }
        catch (Exception exception)
        {
            LOGGER.debug("Unable to load Addons manifest for {} (online={})", locale, online, exception);

            return null;
        }
    }

    private AboutManifest readAboutSafe(boolean online)
    {
        try
        {
            return this.source.readAbout(online);
        }
        catch (Exception exception)
        {
            LOGGER.debug("Unable to load About manifest (online={})", online, exception);

            return null;
        }
    }

    public boolean hasNews()
    {
        return !this.entries.isEmpty() || this.priority() != null;
    }

    public boolean hasUnread()
    {
        PriorityAnnouncement priority = this.priority();

        return priority != null && this.unread(priority.article()) || this.entries.stream().anyMatch(this::unread);
    }

    public boolean wasShown(PriorityAnnouncement announcement)
    {
        return BBSSettings.shownPriorityAnnouncements.get().contains(announcement.key());
    }

    public void markShown(PriorityAnnouncement announcement)
    {
        Set<String> shown = new HashSet<>(BBSSettings.shownPriorityAnnouncements.get());
        shown.add(announcement.key());
        BBSSettings.shownPriorityAnnouncements.set(shown);
    }

    public boolean unread(NewsArticle article)
    {
        return !BBSSettings.readNews.get().contains(article.id());
    }

    public void markRead(NewsArticle article)
    {
        if (this.unread(article))
        {
            Set<String> read = new HashSet<>(BBSSettings.readNews.get());
            read.add(article.id());
            BBSSettings.readNews.set(read);
        }
    }

    /** Requests only images actually rendered by a card or reader, drained gradually. */
    public Link image(String url)
    {
        return this.image(url, "");
    }

    public Link image(String url, String label)
    {
        return this.imageLoader.request(url, label, NEWS_FOLDER, this.newsAssets);
    }

    public Link aboutImage(String url, String label)
    {
        return this.imageLoader.request(url, label, ABOUT_FOLDER, this.aboutAssets);
    }

    public Link addonImage(String url, String label)
    {
        return this.imageLoader.request(url, label, ADDONS_FOLDER, this.addonsAssets);
    }

    public boolean isImageDownloading(String url)
    {
        return this.imageLoader.isDownloading(url, NEWS_FOLDER);
    }

    public boolean isAboutImageDownloading(String url)
    {
        return this.imageLoader.isDownloading(url, ABOUT_FOLDER);
    }

    public boolean isAddonImageDownloading(String url)
    {
        return this.imageLoader.isDownloading(url, ADDONS_FOLDER);
    }

    public GradualImageDownloader.Status imageStatus()
    {
        return this.imageLoader.getStatus();
    }

    private record Snapshot(List<NewsArticle> articles, PriorityAnnouncement priority)
    {}
}
