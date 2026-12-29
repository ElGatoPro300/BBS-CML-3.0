package mchorse.bbs_mod.api.client.editor;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.api.Experimental;
import mchorse.bbs_mod.api.client.editor.FilmEditorException.Reason;
import mchorse.bbs_mod.collab.locks.AssetLockClient;
import mchorse.bbs_mod.collab.locks.AssetLockType;
import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.particles.ParticleScheme;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.UIDataDashboardPanel;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.model.UIModelSettingsPanel;
import mchorse.bbs_mod.ui.particles.UIParticleSchemePanel;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Reads and changes particle effects and the settings of models through their editors, under their permissions and
 * history. Like {@link FilmEditorApi}, it belongs to the client thread and refuses with a {@link FilmEditorException}.
 */
@Experimental
public final class DocumentEditorApi
{
    public static CompletableFuture<List<String>> list(Kind kind)
    {
        FilmEditorApi.requireThread();

        CompletableFuture<List<String>> future = new CompletableFuture<>();

        kind.type().getRepository().requestKeys((keys) ->
            future.complete(keys.stream().filter((key) -> !key.endsWith("/")).sorted(String.CASE_INSENSITIVE_ORDER).toList()));

        return future;
    }

    /** Brings a document that exists to the screen. It can arrive some time later: see {@link #getOpenId(Kind)}. */
    public static void open(Kind kind, String id)
    {
        FilmEditorApi.requireThread();

        UIDashboard dashboard = BBSModClient.getDashboard();

        if (UIScreen.getCurrentMenu() != dashboard)
        {
            UIScreen.open(dashboard);
        }

        dashboard.openProject(kind.type(), id);
    }

    /** @return the id of the document of this kind that is on screen, or null */
    public static String getOpenId(Kind kind)
    {
        FilmEditorApi.requireThread();

        UIDataDashboardPanel<?> panel = findPanel(kind);

        return panel == null || panel.getData() == null ? null : panel.getData().getId();
    }

    /** @return a copy of the open document as it is saved, with the changes that are not saved yet */
    public static MapType read(Kind kind)
    {
        return toData(requirePanel(kind).getData());
    }

    /** @return the values of the open settings of a model, with the ones that come from their defaults. Do not change it. */
    public static ValueGroup getModelSettings()
    {
        return requirePanel(Kind.MODELS).getData();
    }

    /** Gives the open document these contents, as one step of its history. */
    public static void write(Kind kind, MapType data)
    {
        UIDataDashboardPanel<?> panel = requireEditable(kind);

        if (panel instanceof UIParticleSchemePanel particles)
        {
            if (!particles.edit(data))
            {
                throw new IllegalArgumentException("The data is not a particle effect");
            }
        }
        else if (panel instanceof UIModelSettingsPanel models)
        {
            models.change(() -> models.getData().fromData(data.copy()));
            models.refill();
        }
    }

    public static void undo(Kind kind)
    {
        history(kind, false);
    }

    public static void redo(Kind kind)
    {
        history(kind, true);
    }

    public static void save(Kind kind)
    {
        UIDataDashboardPanel<?> panel = requireEditable(kind);

        panel.save();

        if (panel.hasUnsavedChanges())
        {
            throw new FilmEditorException(Reason.CONFLICT, "The document could not be saved");
        }
    }

    private static void history(Kind kind, boolean redo)
    {
        UIDataDashboardPanel<?> panel = requireEditable(kind);

        if (panel instanceof UIParticleSchemePanel particles)
        {
            if (redo)
            {
                particles.redo();
            }
            else
            {
                particles.undo();
            }
        }
        else if (panel instanceof UIModelSettingsPanel models)
        {
            models.history(redo);
        }
    }

    private static MapType toData(ValueGroup document)
    {
        return (MapType) (document instanceof ParticleScheme scheme ? ParticleScheme.toData(scheme) : document.toData()).copy();
    }

    private static UIDataDashboardPanel<?> requireEditable(Kind kind)
    {
        UIDataDashboardPanel<?> panel = requirePanel(kind);

        if (!BbsOpClientState.canEditPanel(panel) || (kind == Kind.MODELS && !AssetLockClient.canEdit(AssetLockType.MODEL, panel.getData().getId())))
        {
            throw new FilmEditorException(Reason.READ_ONLY, "This player cannot edit " + panel.getData().getId());
        }

        if (panel.getData().getEditBinding() != null)
        {
            throw new FilmEditorException(Reason.DELEGATED, "Another addon owns the open document");
        }

        return panel;
    }

    private static UIDataDashboardPanel<?> requirePanel(Kind kind)
    {
        FilmEditorApi.requireThread();

        UIDataDashboardPanel<?> panel = findPanel(kind);

        if (panel == null)
        {
            throw new FilmEditorException(Reason.EDITOR_CLOSED, "The editor of " + kind.type().getId() + " is not on screen");
        }

        if (panel.getData() == null)
        {
            throw new FilmEditorException(Reason.NOT_FOUND, "No document is open in the editor of " + kind.type().getId());
        }

        return panel;
    }

    private static UIDataDashboardPanel<?> findPanel(Kind kind)
    {
        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();

        if (dashboard == null || UIScreen.getCurrentMenu() != dashboard)
        {
            return null;
        }

        UIDataDashboardPanel<?> panel = kind.type().get(dashboard);

        return dashboard.getPanels().panel == panel ? panel : null;
    }

    private DocumentEditorApi()
    {}

    public enum Kind
    {
        PARTICLES,
        /** The settings of a model, not its geometry */
        MODELS;

        private ContentType type()
        {
            return this == PARTICLES ? ContentType.PARTICLES : ContentType.MODELS;
        }
    }
}
