package mchorse.bbs_mod.collab.locks;

import mchorse.bbs_mod.collab.ui.UICollabPlayerPicker;
import mchorse.bbs_mod.collab.utils.CollabPlayerCatalog.Entry;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.platform.Players;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIWindowOverlayPanel;
import mchorse.bbs_mod.ui.utils.UI;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * CML 3.0 multi-select player picker used by asset-lock context menus and the model block
 * lock section, sharing {@link UICollabPlayerPicker} with Co-op invitations.
 */
public class UIAssetLockPlayersPanel extends UIWindowOverlayPanel
{
    private static final int PADDING = 8;
    private static final int FOOTER_H = 22;

    private final UICollabPlayerPicker picker;
    private final Consumer<Map<UUID, String>> callback;

    public UIAssetLockPlayersPanel(IKey title, Map<UUID, String> initial, Consumer<Map<UUID, String>> callback)
    {
        super(title);

        this.resizable(320, 280);
        this.callback = callback;

        UIButton save = new UIButton(UIKeys.COLLAB_LOCKS_PICKER_SAVE, (b) -> this.save());
        UIButton cancel = new UIButton(UIKeys.COLLAB_LOCKS_PICKER_CANCEL, (b) -> this.close());
        UIElement buttons = UI.row(6, save, cancel);
        buttons.relative(this.content).x(PADDING).y(1F, -(PADDING + FOOTER_H)).w(1F, -PADDING * 2).h(FOOTER_H);

        this.picker = new UICollabPlayerPicker(UIKeys.COLLAB_LOCKS_PICKER_EMPTY, null);
        this.picker.relative(this.content).xy(PADDING, PADDING).w(1F, -PADDING * 2).h(1F, -(PADDING * 2 + FOOTER_H + 6));

        this.content.add(this.picker, buttons);
        this.populatePlayers(initial);
    }

    public int getPreferredWidth()
    {
        return 360;
    }

    @Override
    protected void onAdd(UIElement parent)
    {
        super.onAdd(parent);

        this.getContext().focus(this.picker.search);
    }

    private void populatePlayers(Map<UUID, String> initial)
    {
        Map<UUID, String> known = new LinkedHashMap<>();
        Set<UUID> preselected = new HashSet<>();
        Set<UUID> online = new HashSet<>();

        if (initial != null)
        {
            for (Map.Entry<UUID, String> entry : initial.entrySet())
            {
                if (entry.getKey() != null)
                {
                    known.put(entry.getKey(), entry.getValue() == null ? "" : entry.getValue());
                    preselected.add(entry.getKey());
                }
            }
        }

        Minecraft mc = Minecraft.getInstance();
        UUID self = mc == null || mc.player == null ? null : mc.player.getUUID();

        if (mc != null && mc.getConnection() != null)
        {
            for (PlayerInfo entry : mc.getConnection().getOnlinePlayers())
            {
                if (entry.getProfile() != null)
                {
                    UUID id = Players.id(entry.getProfile());
                    String name = Players.name(entry.getProfile());

                    if (id != null && name != null && !name.isEmpty())
                    {
                        known.put(id, name);
                        online.add(id);
                    }
                }
            }
        }

        for (Map.Entry<UUID, String> entry : AssetLockClient.getKnownPlayers().entrySet())
        {
            if (entry.getKey() != null && entry.getValue() != null && !entry.getValue().isEmpty())
            {
                known.putIfAbsent(entry.getKey(), entry.getValue());
            }
        }

        List<Entry> entries = new ArrayList<>();

        for (Map.Entry<UUID, String> entry : known.entrySet())
        {
            UUID id = entry.getKey();

            if (id != null && !id.equals(self))
            {
                entries.add(new Entry(id, entry.getValue(), online.contains(id), ""));
            }
        }

        this.picker.setEntries(entries, preselected);
    }

    private void save()
    {
        if (this.callback != null)
        {
            this.callback.accept(this.picker.getSelectedMap());
        }

        this.close();
    }
}
