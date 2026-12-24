package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.resources.LinkPaths;
import mchorse.bbs_mod.textures.browser.BrowserFileOperations;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;

import net.minecraft.util.Util;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/** Serial batch runner. Prompts and document identity stay on the UI thread. */
public final class TextureBrowserTransfers
{
    private final UITextureBrowser browser;
    private final ArrayDeque<Request> requests = new ArrayDeque<>();
    private final AtomicLong files = new AtomicLong();
    private final AtomicBoolean cancelled = new AtomicBoolean();
    private CompletableFuture<Link> pending;
    private Request active;
    private Conflict policy;
    private boolean waiting;
    private int completed;
    private int total;

    public TextureBrowserTransfers(UITextureBrowser browser)
    {
        this.browser = browser;
    }

    public boolean isBusy()
    {
        return this.pending != null || this.waiting || !this.requests.isEmpty();
    }

    public String status()
    {
        return UIKeys.TEXTURES_BROWSER_PROGRESS.format(this.completed, this.total, this.files.get()).get();
    }

    public void cancel()
    {
        this.cancelled.set(true);
        this.requests.clear();
    }

    public void transfer(List<Link> sources, Link target, boolean move)
    {
        if (this.isBusy() || TextureFiles.isReadOnly(target))
        {
            return;
        }

        List<Link> roots = sources.stream().distinct().filter(link -> sources.stream()
            .noneMatch(parent -> !parent.equals(link) && LinkPaths.contains(parent, link))).toList();

        for (Link source : roots)
        {
            if (move && TextureEntry.folderLink(source.parent()).equals(TextureEntry.folderLink(target)))
            {
                continue;
            }

            String name = TextureEntry.of(source).name();
            this.requests.add(new Request(source, TextureEntry.folderLink(target).combine(name), move));
        }

        this.start();
    }

    public void duplicate(List<Link> sources)
    {
        if (this.isBusy())
        {
            return;
        }

        for (Link source : sources)
        {
            if (TextureFiles.canModify(source))
            {
                File file = TextureFiles.file(source);
                Path unique = BrowserFileOperations.unique(file.toPath());
                this.requests.add(new Request(source, TextureEntry.folderLink(source.parent()).combine(unique.getFileName().toString()), false));
            }
        }

        this.start();
    }

    public void rename(Link source, String name)
    {
        if (this.isBusy() || !BrowserFileOperations.validName(name) || !TextureFiles.canModify(source))
        {
            this.browser.getContext().notifyError(UIKeys.GENERAL_ERROR);
            return;
        }

        this.requests.add(new Request(source, TextureEntry.folderLink(source.parent()).combine(name), true));
        this.start();
    }

    private void start()
    {
        this.completed = 0;
        this.total = this.requests.size();
        this.files.set(0L);
        this.cancelled.set(false);
        this.policy = null;
        this.next();
    }

    private void next()
    {
        if (this.cancelled.get() || this.requests.isEmpty())
        {
            this.requests.clear();
            this.browser.reload();
            return;
        }

        this.active = this.requests.removeFirst();
        File target = TextureFiles.file(this.active.target);

        if (target == null)
        {
            this.browser.getContext().notifyError(UIKeys.GENERAL_ERROR);
            this.completed++;
            this.next();
            return;
        }

        if (BrowserFileOperations.collides(target.toPath()))
        {
            if (this.policy != null)
            {
                this.decide(this.policy);
                return;
            }

            this.waiting = true;
            UIOverlay.addOverlay(this.browser.getContext(), new UITextureConflictPanel(this.active.target.toString(), (conflict, all) ->
            {
                this.waiting = false;

                if (all)
                {
                    this.policy = conflict;
                }

                this.decide(conflict);
            }), 480, 180);
        }
        else
        {
            this.run(this.active, false);
        }
    }

    private void decide(Conflict conflict)
    {
        if (conflict == Conflict.CANCEL)
        {
            this.cancel();
            this.next();
        }
        else if (conflict == Conflict.SKIP)
        {
            this.completed++;
            this.next();
        }
        else if (conflict == Conflict.KEEP_BOTH)
        {
            File target = TextureFiles.file(this.active.target);
            Path unique = BrowserFileOperations.unique(target.toPath());
            Link link = TextureEntry.folderLink(this.active.target.parent()).combine(unique.getFileName().toString());
            this.run(new Request(this.active.source, link, this.active.move), false);
        }
        else
        {
            this.waiting = true;
            this.browser.closeAffectedDocuments(List.of(TextureEntry.folderLink(this.active.target), this.active.target), () ->
            {
                this.waiting = false;
                this.run(this.active, true);
            }, () ->
            {
                this.waiting = false;
                this.cancel();
                this.next();
            });
        }
    }

    private void run(Request request, boolean replace)
    {
        this.active = request;
        this.pending = CompletableFuture.supplyAsync(() ->
        {
            try
            {
                File source = TextureFiles.file(request.source);
                Path target = TextureFiles.file(request.target).toPath();
                Path root = BBSMod.getAssetsFolder().toPath();

                if ((source == null || !source.exists()) && !request.move && TextureFiles.isTexture(request.source))
                {
                    BrowserFileOperations.validate(root, target);
                    Files.createDirectories(target.getParent());
                    Path stage = Files.createTempFile(target.getParent(), ".bbs-write-import-", ".tmp");

                    try
                    {
                        try (InputStream stream = BBSMod.getProvider().getAsset(request.source))
                        {
                            Files.copy(stream, stage, StandardCopyOption.REPLACE_EXISTING);
                        }

                        BrowserFileOperations.transfer(root, stage, target, true, replace, this.cancelled::get, this.files::addAndGet);
                    }
                    finally
                    {
                        Files.deleteIfExists(stage);
                    }
                }
                else
                {
                    BrowserFileOperations.transfer(root, source.toPath(), target, request.move, replace, this.cancelled::get, this.files::addAndGet);
                }

                return TextureFiles.isFolder(request.source) || request.source.path.endsWith("/") ? TextureEntry.folderLink(request.target) : request.target;
            }
            catch (Exception exception)
            {
                throw new CompletionException(exception);
            }
        }, Util.getIoWorkerExecutor());
    }

    public void poll()
    {
        if (this.pending == null || !this.pending.isDone())
        {
            return;
        }

        CompletableFuture<Link> completed = this.pending;
        this.pending = null;

        try
        {
            Link target = completed.join();

            if (this.active.move)
            {
                this.browser.relocateDocuments(this.active.source, target);
            }
        }
        catch (Exception exception)
        {
            if (!this.cancelled.get())
            {
                this.browser.getContext().notifyError(UIKeys.TEXTURES_BROWSER_OPERATION_FAILED.format(this.active.source.toString()));
            }
        }

        this.completed++;
        this.next();
    }

    public enum Conflict
    {
        REPLACE, SKIP, KEEP_BOTH, CANCEL
    }

    private record Request(Link source, Link target, boolean move)
    {}
}
