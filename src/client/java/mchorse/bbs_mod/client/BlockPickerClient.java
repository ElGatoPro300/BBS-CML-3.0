package mchorse.bbs_mod.client;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.items.BlockPickerItem;
import mchorse.bbs_mod.items.BlockPickerMode;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIMessageOverlayPanel;
import mchorse.bbs_mod.ui.items.UIBlockPickerModeOverlayPanel;
import mchorse.bbs_mod.ui.items.UIInGameOverlay;

import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;

import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.ActionResult;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import org.joml.Vector3d;

/**
 * The client side of the block picker: the mode the player picked, the import of a block to the open film, and the two ways to reach
 * them (use on a block imports in the import mode, and use in the air while sneaking opens the panel to pick the mode).
 */
public final class BlockPickerClient
{
    private static BlockPickerMode mode = BlockPickerMode.MODEL_BLOCK;

    private BlockPickerClient()
    {}

    public static void register()
    {
        syncFromSettings();
        BBSSettings.blockPickerDefaultMode.postCallback((v, f) -> syncFromSettings());

        UseBlockCallback.EVENT.register((player, world, hand, hit) ->
        {
            if (!world.isClient || !player.getStackInHand(hand).isOf(BBSMod.BLOCK_PICKER_ITEM) || mode != BlockPickerMode.IMPORT_TO_FILM)
            {
                return ActionResult.PASS;
            }

            importBlock(hit.getBlockPos());

            return ActionResult.SUCCESS;
        });

        UseItemCallback.EVENT.register((player, world, hand) ->
        {
            if (world.isClient && player.isSneaking() && player.getStackInHand(hand).isOf(BBSMod.BLOCK_PICKER_ITEM))
            {
                UIInGameOverlay.open(new UIBlockPickerModeOverlayPanel(), 240, 96);

                return TypedActionResult.success(player.getStackInHand(hand));
            }

            return TypedActionResult.pass(player.getStackInHand(hand));
        });
    }

    public static void syncFromSettings()
    {
        setMode(BlockPickerMode.fromIndex(BBSSettings.blockPickerDefaultMode.get()));
    }

    public static BlockPickerMode getMode()
    {
        return mode;
    }

    /** Takes the mode and tells the server, which has to know whether a use of the item is its work or not. */
    public static void setMode(BlockPickerMode mode)
    {
        BlockPickerClient.mode = mode;

        ClientNetwork.sendBlockPickerMode(mode.index);
    }

    /** Adds the block as a replay of the open film, at the place of the block, as a form of that block. */
    public static void importBlock(BlockPos pos)
    {
        /* Not getDashboard(): a dashboard created here would never close and its film camera would stay on */
        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
        UIFilmPanel panel = dashboard == null ? null : dashboard.getPanel(UIFilmPanel.class);
        World world = MinecraftClient.getInstance().world;

        if (panel == null || panel.getData() == null)
        {
            UIInGameOverlay.open(new UIMessageOverlayPanel(UIKeys.GENERAL_ERROR, UIKeys.BLOCK_PICKER_NO_OPEN_FILM), 260, 120);

            return;
        }

        BlockState state = world == null ? null : world.getBlockState(pos);

        if (state == null || state.isAir() || state.isOf(BBSMod.MODEL_BLOCK))
        {
            return;
        }

        if (world.getBlockEntity(pos) instanceof ModelBlockEntity)
        {
            return;
        }

        BlockForm form = BlockPickerItem.createBlockForm(world, pos, state);

        panel.replayEditor.replaysList.replays.importForm(form, new Vector3d(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D));
    }
}
