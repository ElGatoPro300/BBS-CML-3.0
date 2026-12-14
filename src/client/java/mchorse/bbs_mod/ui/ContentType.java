package mchorse.bbs_mod.ui;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.particles.ParticleScheme;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.storage.ClientServerFilmStorage;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.UIDataDashboardPanel;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.model.ModelSettingsRepository;
import mchorse.bbs_mod.ui.model.UIModelSettingsPanel;
import mchorse.bbs_mod.ui.particles.UIParticleSchemePanel;
import mchorse.bbs_mod.ui.utility.audio.AudioRepository;
import mchorse.bbs_mod.ui.utility.audio.UIAudioEditorPanel;
import mchorse.bbs_mod.utils.repos.FilmRepository;
import mchorse.bbs_mod.utils.repos.FolderManagerRepository;
import mchorse.bbs_mod.utils.repos.IRepository;

import net.minecraft.client.MinecraftClient;

import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Client adapter: content-type id → repository + dashboard panel opener.
 *
 * <p>Domain trail storage uses string ids only ({@link mchorse.bbs_mod.projects.ProjectTrail}).
 * Resolve with {@link #getType(String)} at the UI boundary; do not put this class in
 * {@code src/main}.</p>
 */
public class ContentType
{
    private static final IRepository<ParticleScheme> PARTICLE_REPOSITORY = new FolderManagerRepository<>(BBSModClient.getParticles());
    private static final IRepository<Film> FILMS_REPOSITORY = new FolderManagerRepository<>(BBSMod.getFilms());
    private static final IRepository<Film> FILMS_REMOTE_REPOSITORY = new FilmRepository();

    public static final ContentType PARTICLES = new ContentType("particles", () -> PARTICLE_REPOSITORY, (dashboard) -> dashboard.getPanel(UIParticleSchemePanel.class));
    public static final ContentType FILMS = new ContentType("films", ContentType::getFilmsRepository, (dashboard) -> dashboard.getPanel(UIFilmPanel.class));
    public static final ContentType MODELS = new ContentType("models", ModelSettingsRepository::new, dashboard -> dashboard.getPanel(UIModelSettingsPanel.class));

    public static final ContentType AUDIOS = new ContentType("audio", AudioRepository::new, dashboard -> dashboard.getPanel(UIAudioEditorPanel.class));

    public boolean canCreate()
    {
        return this == FILMS || this == PARTICLES || this == MODELS;
    }

    /** Whether what exists can be renamed and removed from the home. */
    public boolean canModify()
    {
        return this.canCreate();
    }

    /** Copying and pasting go through the data of a project alone, which is not the whole of a model: it also has a folder of files. */
    public boolean canDuplicate()
    {
        return this == FILMS || this == PARTICLES;
    }

    private static IRepository<? extends ValueGroup> getFilmsRepository()
    {
        if (MinecraftClient.getInstance().isIntegratedServerRunning())
        {
            return FILMS_REPOSITORY;
        }

        return ClientNetwork.isIsBBSModOnServer() ? FILMS_REMOTE_REPOSITORY : ClientServerFilmStorage.getRepository();
    }

    private final String id;
    private Supplier<IRepository<? extends ValueGroup>> manager;
    private Function<UIDashboard, UIDataDashboardPanel> dashboardPanel;

    public ContentType(String id, Supplier<IRepository<? extends ValueGroup>> manager, Function<UIDashboard, UIDataDashboardPanel> dashboardPanel)
    {
        this.id = id;
        this.manager = manager;
        this.dashboardPanel = dashboardPanel;
    }

    /** The type with this id, or null if nothing registers it any more. */
    public static ContentType getType(String id)
    {
        if (AUDIOS.id.equals(id))
        {
            return AUDIOS;
        }
        if (MODELS.id.equals(id))
        {
            return MODELS;
        }
        if (FILMS.id.equals(id))
        {
            return FILMS;
        }

        return PARTICLES.id.equals(id) ? PARTICLES : null;
    }

    public String getId()
    {
        return this.id;
    }

    public IRepository<? extends ValueGroup> getRepository()
    {
        return this.manager.get();
    }

    public UIDataDashboardPanel get(UIDashboard dashboard)
    {
        return this.dashboardPanel.apply(dashboard);
    }
}
