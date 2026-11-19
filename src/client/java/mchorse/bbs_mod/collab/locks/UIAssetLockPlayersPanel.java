package mchorse.bbs_mod.collab.locks;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Multi-select player picker used by asset-lock context menus and the model block lock section.
 */
public class UIAssetLockPlayersPanel extends UIOverlayPanel
{
    private static final int ROW_HEIGHT = 22;

    private final Map<UUID, String> known = new LinkedHashMap<>();
    private final Set<UUID> selected = new LinkedHashSet<>();
    private final PlayerList list;
    private final Consumer<Map<UUID, String>> callback;

    public UIAssetLockPlayersPanel(IKey title, Map<UUID, String> initial, Consumer<Map<UUID, String>> callback)
    {
        super(title);

        this.callback = callback;

        if (initial != null)
        {
            for (Map.Entry<UUID, String> entry : initial.entrySet())
            {
                if (entry.getKey() != null)
                {
                    this.known.put(entry.getKey(), entry.getValue() == null ? "" : entry.getValue());
                    this.selected.add(entry.getKey());
                }
            }
        }

        this.list = new PlayerList();
        this.list.relative(this.content).xy(0, 0).w(1F).h(1F, -26);

        UIButton save = new UIButton(UIKeys.COLLAB_LOCKS_PICKER_SAVE, (b) -> this.save());
        UIButton cancel = new UIButton(UIKeys.COLLAB_LOCKS_PICKER_CANCEL, (b) -> this.close());
        UIElement buttons = UI.row(4, save, cancel);

        buttons.relative(this.content).x(0).y(1F, -24).w(1F).h(22);

        this.content.add(this.list, buttons);
        this.list.refresh();
    }

    public int getPreferredWidth()
    {
        return 320;
    }

    private void save()
    {
        Map<UUID, String> result = new LinkedHashMap<>();

        for (UUID id : this.selected)
        {
            result.put(id, this.known.getOrDefault(id, ""));
        }

        this.callback.accept(result);
        this.close();
    }

    private class PlayerList extends UIScrollView
    {
        private PlayerList()
        {
            super();

            this.column(0).vertical().stretch().scroll();
        }

        private void refresh()
        {
            this.removeAll();

            MinecraftClient mc = MinecraftClient.getInstance();
            UUID self = mc.player == null ? null : mc.player.getUuid();

            if (mc.getNetworkHandler() != null)
            {
                for (PlayerListEntry entry : mc.getNetworkHandler().getPlayerList())
                {
                    if (entry.getProfile() != null)
                    {
                        UUID id = entry.getProfile().getId();
                        String name = entry.getProfile().getName();

                        if (id != null && name != null && !name.isEmpty())
                        {
                            UIAssetLockPlayersPanel.this.known.put(id, name);
                        }
                    }
                }
            }

            for (Map.Entry<UUID, String> entry : AssetLockClient.getKnownPlayers().entrySet())
            {
                if (entry.getKey() != null && entry.getValue() != null && !entry.getValue().isEmpty())
                {
                    UIAssetLockPlayersPanel.this.known.putIfAbsent(entry.getKey(), entry.getValue());
                }
            }

            List<Map.Entry<UUID, String>> players = new ArrayList<>();

            for (Map.Entry<UUID, String> entry : UIAssetLockPlayersPanel.this.known.entrySet())
            {
                if (entry.getKey() != null && !entry.getKey().equals(self))
                {
                    players.add(entry);
                }
            }

            players.sort((a, b) -> a.getValue().compareToIgnoreCase(b.getValue()));

            if (players.isEmpty())
            {
                this.add(new EmptyRow());
            }

            for (Map.Entry<UUID, String> player : players)
            {
                this.add(new PlayerRow(player.getKey(), player.getValue()));
            }

            this.resize();
        }
    }

    private static class EmptyRow extends UIElement
    {
        private EmptyRow()
        {
            this.h(20);
        }

        @Override
        public void render(UIContext context)
        {
            super.render(context);

            context.batcher.text(UIKeys.COLLAB_LOCKS_PICKER_EMPTY.get(), this.area.x + 4, this.area.y + 6, Colors.GRAY, false);
        }
    }

    private class PlayerRow extends UIElement
    {
        private final UUID id;
        private final String name;

        private PlayerRow(UUID id, String name)
        {
            this.id = id;
            this.name = name;

            this.h(ROW_HEIGHT);
        }

        private boolean isSelected()
        {
            return UIAssetLockPlayersPanel.this.selected.contains(this.id);
        }

        @Override
        public boolean subMouseClicked(UIContext context)
        {
            if (this.area.isInside(context) && context.mouseButton == 0)
            {
                if (UIAssetLockPlayersPanel.this.selected.contains(this.id))
                {
                    UIAssetLockPlayersPanel.this.selected.remove(this.id);
                }
                else
                {
                    UIAssetLockPlayersPanel.this.selected.add(this.id);
                }

                return true;
            }

            return super.subMouseClicked(context);
        }

        @Override
        public void render(UIContext context)
        {
            super.render(context);

            Batcher2D batcher = context.batcher;
            boolean hover = this.area.isInside(context);
            boolean selected = this.isSelected();
            int primary = Colors.A100 | BBSSettings.primaryColor.get();

            if (selected)
            {
                this.area.render(batcher, (primary & Colors.RGB) | 0x50000000);
            }
            else if (hover)
            {
                this.area.render(batcher, Colors.A25 | Colors.WHITE);
            }

            int face = this.area.y + (this.area.h - 16) / 2;

            UIPlayerFaceRenderer.draw(batcher, this.name, this.id, this.area.x + 4, face, 16);

            batcher.text(
                this.name,
                this.area.x + 26,
                this.area.y + (this.area.h - batcher.getFont().getHeight()) / 2 + 1,
                selected ? Colors.WHITE : Colors.LIGHTEST_GRAY,
                false
            );

            if (selected)
            {
                batcher.icon(Icons.ADD, primary, this.area.ex() - 16, this.area.y + (this.area.h - 16) / 2);
            }
        }
    }
}
