package mchorse.bbs_mod.api.client.editor;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.api.Experimental;
import mchorse.bbs_mod.api.client.editor.FilmEditorException.Reason;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.collab.locks.AssetLockClient;
import mchorse.bbs_mod.collab.locks.AssetLockManager;
import mchorse.bbs_mod.collab.locks.AssetLockType;
import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.collab.permissions.BbsOpDomain;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.forms.UIFormPalette;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.model_blocks.UIModelBlockPanel;

import net.minecraft.core.BlockPos;

import java.util.Comparator;
import java.util.List;

/**
 * Reads and changes the model blocks around the player through their editor, under its permissions, locks and history.
 * Like {@link FilmEditorApi}, it belongs to the client thread and refuses with a {@link FilmEditorException}.
 */
@Experimental
public final class ModelBlockEditorApi
{
    /** @return the positions of the model blocks that are loaded */
    public static List<BlockPos> list()
    {
        FilmEditorApi.requireThread();

        return BBSRendering.capturedModelBlocks.stream().map(ModelBlockEntity::getBlockPos)
            .sorted(Comparator.<BlockPos>comparingInt((pos) -> pos.getX()).thenComparingInt((pos) -> pos.getY()).thenComparingInt((pos) -> pos.getZ())).toList();
    }

    /** @return a copy of the properties of the block, as they are saved */
    public static MapType read(BlockPos pos)
    {
        return (MapType) find(pos).getProperties().toData().copy();
    }

    public static boolean canEdit(BlockPos pos)
    {
        ModelBlockEntity block = find(pos);

        return BbsOpClientState.canEdit(BbsOpDomain.MODEL_BLOCKS)
            && AssetLockClient.canEdit(AssetLockType.MODEL_BLOCK, AssetLockManager.modelBlockId(block.getLevel(), block.getBlockPos()));
    }

    /**
     * Gives the block these properties as one step of the history of its editor, which is brought to the screen with the
     * block picked, and sends them to the server.
     */
    public static void write(BlockPos pos, MapType data)
    {
        ModelBlockEntity block = find(pos);

        if (!canEdit(pos))
        {
            throw new FilmEditorException(Reason.READ_ONLY, "The model block cannot be edited by this player");
        }

        show().edit(block, data);
    }

    public static void undo()
    {
        requireShowing().undo();
    }

    public static void redo()
    {
        requireShowing().redo();
    }

    private static ModelBlockEntity find(BlockPos pos)
    {
        FilmEditorApi.requireThread();

        for (ModelBlockEntity block : BBSRendering.capturedModelBlocks)
        {
            if (!block.isRemoved() && block.getBlockPos().equals(pos))
            {
                return block;
            }
        }

        throw new FilmEditorException(Reason.NOT_FOUND, "There is no model block loaded at " + pos.toShortString());
    }

    private static UIModelBlockPanel show()
    {
        UIDashboard dashboard = BBSModClient.getDashboard();
        UIModelBlockPanel panel = dashboard.getPanel(UIModelBlockPanel.class);

        if (UIScreen.getCurrentMenu() != dashboard)
        {
            UIScreen.open(dashboard);
        }

        if (dashboard.getPanels().panel != panel)
        {
            dashboard.setPanel(panel);
        }

        requireIdle(panel);

        return panel;
    }

    private static UIModelBlockPanel requireShowing()
    {
        FilmEditorApi.requireThread();

        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();

        if (dashboard == null || UIScreen.getCurrentMenu() != dashboard || !(dashboard.getPanels().panel instanceof UIModelBlockPanel panel))
        {
            throw new FilmEditorException(Reason.EDITOR_CLOSED, "The editor of model blocks is not on screen");
        }

        requireIdle(panel);

        return panel;
    }

    /** The form editor works on the form it was opened with, which would not be the one of the block any more */
    private static void requireIdle(UIModelBlockPanel panel)
    {
        if (!panel.getChildren(UIFormPalette.class).isEmpty())
        {
            throw new FilmEditorException(Reason.BUSY, "The user is picking or editing the form of a model block");
        }
    }

    private ModelBlockEditorApi()
    {}
}
