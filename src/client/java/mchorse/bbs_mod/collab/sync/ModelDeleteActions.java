package mchorse.bbs_mod.collab.sync;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.behaviors.CollabBehaviorClient;
import mchorse.bbs_mod.collab.locks.AssetLockClient;
import mchorse.bbs_mod.collab.locks.AssetLockType;
import mchorse.bbs_mod.collab.network.CollabAssetClientNetwork;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.categories.UIFormCategory;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Context-menu actions for server model deletion requests and local model removal.
 */
public final class ModelDeleteActions
{
    private ModelDeleteActions()
    {}

    public static void addActions(ContextMenuManager menu, UIFormCategory category, Form form)
    {
        if (menu == null || category == null || !(form instanceof ModelForm model))
        {
            return;
        }

        String modelId = model.model.get();

        if (modelId == null || modelId.isEmpty() || !CollabAssetSyncClient.isConnected())
        {
            return;
        }

        boolean localOnly = CollabAssetSyncClient.isLocalOnlyModel(modelId);
        boolean locked = AssetLockClient.isLockedForSelf(AssetLockType.MODEL, modelId);

        if (!localOnly && !locked && !CollabBehaviorClient.hasPendingDeleteRequest(modelId))
        {
            menu.action(Icons.TRASH, UIKeys.COLLAB_MODELS_CONTEXT_REQUEST_DELETE, () -> confirmRequestDelete(category, modelId));
        }

        menu.action(Icons.REMOVE, UIKeys.COLLAB_MODELS_CONTEXT_LOCAL_DELETE, () -> confirmLocalDelete(category, modelId, localOnly));
    }

    private static void confirmRequestDelete(UIFormCategory category, String modelId)
    {
        IKey prompt = UIKeys.COLLAB_MODELS_CONTEXT_REQUEST_CONFIRM.format(modelId);

        category.getContext().replaceContextMenu((confirm) ->
        {
            confirm.action(Icons.TRASH, prompt, Colors.NEGATIVE, () -> CollabAssetClientNetwork.sendModelDeleteRequest(modelId));
            confirm.action(Icons.CLOSE, UIKeys.COLLAB_MODELS_CONTEXT_CANCEL, () ->
            {});
        });
    }

    private static void confirmLocalDelete(UIFormCategory category, String modelId, boolean localOnly)
    {
        IKey prompt = UIKeys.COLLAB_MODELS_CONTEXT_LOCAL_DELETE_CONFIRM.format(modelId);
        boolean autoSyncOn = !localOnly && BBSSettings.assetAutoSync != null && BBSSettings.assetAutoSync.get();

        category.getContext().replaceContextMenu((confirm) ->
        {
            if (autoSyncOn)
            {
                confirm.action(Icons.REMOVE, UIKeys.COLLAB_MODELS_CONTEXT_AUTOSYNC_OFF_DELETE, Colors.NEGATIVE, () ->
                {
                    BBSSettings.assetAutoSync.set(false);
                    CollabAssetSyncClient.deleteLocalModelFolder(modelId);
                });
                confirm.action(Icons.TRASH, UIKeys.COLLAB_MODELS_CONTEXT_LOCAL_DELETE_ONLY, () ->
                {
                    CollabAssetSyncClient.deleteLocalModelFolder(modelId);
                });
            }
            else
            {
                confirm.action(Icons.TRASH, prompt, Colors.NEGATIVE, () ->
                {
                    CollabAssetSyncClient.deleteLocalModelFolder(modelId);
                });
            }

            confirm.action(Icons.CLOSE, UIKeys.COLLAB_MODELS_CONTEXT_CANCEL, () ->
            {});
        });
    }
}
