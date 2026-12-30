package mchorse.bbs_mod.api.client.editor;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.editor.FilmEditorException.Reason;
import mchorse.bbs_mod.api.client.events.FilmEditorDocumentEvent;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.projects.ProjectTrail;
import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.tabs.DataTab;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIScreen;

import net.minecraft.client.MinecraftClient;

import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/** The films of the world as an addon sees them: which there are, what is in them, and bringing one to the editor. */
final class FilmDocuments
{
    private static final long TIMEOUT_SECONDS = 20L;
    /** Folders and a name that every system can store, and that cannot leave the folder of the films */
    private static final Pattern ID = Pattern.compile("[^\\\\/:*?\"<>|\\p{Cntrl}]*[^\\\\/:*?\"<>|\\p{Cntrl}. ](/[^\\\\/:*?\"<>|\\p{Cntrl}]*[^\\\\/:*?\"<>|\\p{Cntrl}. ])*");

    static CompletableFuture<List<String>> list()
    {
        CompletableFuture<List<String>> future = createRequest();

        ContentType.FILMS.getRepository().requestKeys((keys) ->
            future.complete(keys.stream().filter((key) -> !key.endsWith("/")).sorted(String.CASE_INSENSITIVE_ORDER).toList()));

        return future;
    }

    static CompletableFuture<Film> read(String id)
    {
        CompletableFuture<Film> future = createRequest();

        whenListed(id, future, (exists) ->
        {
            if (!exists)
            {
                future.completeExceptionally(new FilmEditorException(Reason.NOT_FOUND, "There is no film " + id));

                return;
            }

            ContentType.FILMS.getRepository().load(id, (data) ->
            {
                if (data instanceof Film film)
                {
                    future.complete(film);
                }
                else
                {
                    future.completeExceptionally(new FilmEditorException(Reason.NOT_FOUND, "Could not load the film " + id));
                }
            });
        });

        return future;
    }

    static CompletableFuture<Film> open(String id)
    {
        CompletableFuture<Film> future = createRequest();

        whenListed(id, future, (exists) ->
        {
            if (!exists)
            {
                future.completeExceptionally(new FilmEditorException(Reason.NOT_FOUND, "There is no film " + id));

                return;
            }

            UIDashboard dashboard = show();
            UIFilmPanel panel = dashboard.getPanel(UIFilmPanel.class);

            requireReplaceable(panel, id);

            OpenRequest request = new OpenRequest(id, future);

            BBSMod.events.register(request);
            future.whenComplete((film, error) -> BBSMod.events.unregister(request));
            dashboard.openProject(ContentType.FILMS, id);

            if (panel.getData() != null && id.equals(panel.getData().getId()))
            {
                future.complete(panel.getData());
            }
        });

        return future;
    }

    static CompletableFuture<Film> create(String id)
    {
        CompletableFuture<Film> future = createRequest();

        if (!ID.matcher(id).matches())
        {
            future.completeExceptionally(new FilmEditorException(Reason.INVALID_ID, "Not a valid film id: " + id));

            return future;
        }

        whenKeysArrive(future, (keys) ->
        {
            if (keys.contains(id))
            {
                future.completeExceptionally(new FilmEditorException(Reason.ALREADY_EXISTS, "There is already a film " + id));

                return;
            }

            UIFilmPanel panel = show().getPanel(UIFilmPanel.class);

            requireReplaceable(panel, id);
            FilmEditorApi.requireEditable(panel, id);

            String folder = id.substring(0, id.lastIndexOf('/') + 1);

            if (folder.isEmpty() || keys.stream().anyMatch((key) -> key.startsWith(folder)))
            {
                createIn(panel, id, future);

                return;
            }

            /* Saving into a folder that is not there fails without telling anyone */
            ContentType.FILMS.getRepository().addFolder(folder, (added) -> answer(future, () ->
            {
                if (!added)
                {
                    throw new FilmEditorException(Reason.READ_ONLY, "Could not create the folder " + folder);
                }

                requireReplaceable(panel, id);
                createIn(panel, id, future);
            }));
        });

        return future;
    }

    static CompletableFuture<Void> rename(String id, String to)
    {
        CompletableFuture<Void> future = createRequest();

        if (!ID.matcher(to).matches())
        {
            future.completeExceptionally(new FilmEditorException(Reason.INVALID_ID, "Not a valid film id: " + to));

            return future;
        }

        whenKeysArrive(future, (keys) ->
        {
            UIFilmPanel panel = requireChangeable(keys, id);
            String folder = to.substring(0, to.lastIndexOf('/') + 1);

            if (keys.contains(to))
            {
                throw new FilmEditorException(Reason.ALREADY_EXISTS, "There is already a film " + to);
            }

            if (folder.isEmpty() || keys.stream().anyMatch((key) -> key.startsWith(folder)))
            {
                renameNow(panel, id, to);
                future.complete(null);

                return;
            }

            ContentType.FILMS.getRepository().addFolder(folder, (added) -> answer(future, () ->
            {
                if (!added)
                {
                    throw new FilmEditorException(Reason.READ_ONLY, "Could not create the folder " + folder);
                }

                renameNow(panel, id, to);
                future.complete(null);
            }));
        });

        return future;
    }

    static CompletableFuture<Void> delete(String id)
    {
        CompletableFuture<Void> future = createRequest();

        whenKeysArrive(future, (keys) ->
        {
            UIFilmPanel panel = requireChangeable(keys, id);

            ContentType.FILMS.getRepository().delete(id);
            panel.onDataRemoved(id);
            ProjectTrail.remove(ContentType.FILMS.getId(), id);
            panel.requestNames();
            future.complete(null);
        });

        return future;
    }

    /** What the project browser does when the user renames a film */
    private static void renameNow(UIFilmPanel panel, String id, String to)
    {
        ContentType.FILMS.getRepository().rename(id, to);
        ProjectTrail.rename(ContentType.FILMS.getId(), id, to);

        if (panel.getData() != null && id.equals(panel.getData().getId()))
        {
            panel.getData().setId(to);
        }

        panel.onDataRenamed(id, to);
        panel.requestNames();
    }

    private static UIFilmPanel requireChangeable(Collection<String> keys, String id)
    {
        if (!keys.contains(id))
        {
            throw new FilmEditorException(Reason.NOT_FOUND, "There is no film " + id);
        }

        UIFilmPanel panel = BBSModClient.getDashboard().getPanel(UIFilmPanel.class);

        if (panel.getData() != null)
        {
            FilmEditorApi.requireIdle(panel);
        }

        FilmEditorApi.requireEditable(panel, id);

        return panel;
    }

    private static void createIn(UIFilmPanel panel, String id, CompletableFuture<Film> future)
    {
        Film film = (Film) ContentType.FILMS.getRepository().create(id);

        useFreeTab(panel);
        panel.fillNewFilm(film);
        panel.save();
        panel.requestNames();
        future.complete(film);
    }

    /** The dashboard on screen with the film editor in front: a film can only be filled into a panel that is showing */
    private static UIDashboard show()
    {
        UIDashboard dashboard = BBSModClient.getDashboard();

        if (UIScreen.getCurrentMenu() != dashboard)
        {
            UIScreen.open(dashboard);
        }

        UIFilmPanel panel = dashboard.getPanel(UIFilmPanel.class);

        if (dashboard.getPanels().panel != panel)
        {
            dashboard.setPanel(panel);
        }

        return dashboard;
    }

    /** A new film goes where the home screen puts it: in its own tab or in a tab of its own */
    private static void useFreeTab(UIFilmPanel panel)
    {
        int home = panel.findHomeTab();

        if (home < 0)
        {
            panel.tabs.add(new DataTab(null));
            home = panel.tabs.size() - 1;
        }

        panel.currentTab = home;
    }

    private static void requireReplaceable(UIFilmPanel panel, String id)
    {
        if (panel.getData() == null || id.equals(panel.getData().getId()))
        {
            return;
        }

        FilmEditorApi.requireIdle(panel);

        if (panel.hasUnsavedChanges())
        {
            throw new FilmEditorException(Reason.UNSAVED_CHANGES, "The film " + panel.getData().getId() + " has unsaved changes");
        }
    }

    private static void whenListed(String id, CompletableFuture<?> future, Consumer<Boolean> callback)
    {
        whenKeysArrive(future, (keys) -> callback.accept(keys.contains(id)));
    }

    private static void whenKeysArrive(CompletableFuture<?> future, Consumer<Collection<String>> callback)
    {
        ContentType.FILMS.getRepository().requestKeys((keys) -> answer(future, () -> callback.accept(keys)));
    }

    private static void answer(CompletableFuture<?> future, Runnable callback)
    {
        /* The answer of a server can come after the time was up: the request is over then */
        if (future.isDone())
        {
            return;
        }

        try
        {
            callback.run();
        }
        catch (RuntimeException exception)
        {
            future.completeExceptionally(exception);
        }
    }

    private static <T> CompletableFuture<T> createRequest()
    {
        MinecraftClient client = MinecraftClient.getInstance();

        if (client.world == null || client.player == null)
        {
            throw new FilmEditorException(Reason.NO_WORLD, "There is no world open");
        }

        CompletableFuture<T> future = new CompletableFuture<>();

        /* A server that does not answer must not leave the addon waiting; the failure comes on the client thread like everything else */
        CompletableFuture.delayedExecutor(TIMEOUT_SECONDS, TimeUnit.SECONDS, client).execute(() ->
            future.completeExceptionally(new FilmEditorException(Reason.TIMEOUT, "The film did not arrive in time")));

        return future;
    }

    private FilmDocuments()
    {}

    /** Waits for the editor to get the film, which on a server happens some time after it was asked for. */
    private static final class OpenRequest
    {
        private final String id;
        private final CompletableFuture<Film> future;

        private OpenRequest(String id, CompletableFuture<Film> future)
        {
            this.id = id;
            this.future = future;
        }

        @Subscribe
        public void onDocument(FilmEditorDocumentEvent event)
        {
            if (event.current() != null && this.id.equals(event.current().getId()))
            {
                this.future.complete(event.current());
            }
        }
    }
}
