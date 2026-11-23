package mchorse.bbs_mod.collab.coop;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.coop.CoopSessionClient.Room;
import mchorse.bbs_mod.collab.coop.CoopSessionClient.RoomMember;
import mchorse.bbs_mod.collab.locks.UIPlayerFaceRenderer;
import mchorse.bbs_mod.collab.network.CollabCoopClientNetwork;
import mchorse.bbs_mod.collab.presence.CollabPresenceClient;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Colors;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import net.minecraft.client.MinecraftClient;

import java.util.UUID;

/**
 * Cooperative recording picking room: displays replay slots on the left, online room
 * participants on the right, shared mouse pointers, and the host's start button once
 * every participant has claimed a slot.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
@Environment(EnvType.CLIENT)
public class UICoopRoomPanel extends UIOverlayPanel
{
    private static final int BOX_W = 190;
    private static final int BOX_H = 34;
    private static final int GAP = 26;

    private final RoomView view;
    private final UIButton start;

    public UICoopRoomPanel()
    {
        super(UIKeys.COLLAB_COOP_ROOM_TITLE);

        this.view = new RoomView();
        this.view.relative(this.content).xy(0, 0).w(1F).h(1F, -26);

        this.start = new UIButton(UIKeys.COLLAB_COOP_ROOM_START, (b) ->
        {
            Room room = CoopSessionClient.room;

            if (room != null)
            {
                CollabCoopClientNetwork.sendStart(room.id);
            }
        });

        UIButton leave = new UIButton(UIKeys.COLLAB_COOP_ROOM_LEAVE, (b) ->
        {
            Room room = CoopSessionClient.room;

            if (room != null)
            {
                CollabCoopClientNetwork.sendLeave(room.id);
            }

            CoopSessionClient.room = null;
            CoopSessionClient.closeRoomScreen();
        });

        UIElement buttons = UI.row(4, this.start, leave);

        buttons.relative(this.content).x(0).y(1F, -24).w(1F).h(22);

        this.content.add(this.view, buttons);
    }

    @Override
    public void render(UIContext context)
    {
        super.render(context);

        Room room = CoopSessionClient.room;
        UUID self = MinecraftClient.getInstance().player == null ? null : MinecraftClient.getInstance().player.getUuid();

        if (room == null || self == null)
        {
            return;
        }

        boolean host = self.equals(room.host);
        boolean allPicked = !room.members.isEmpty();

        for (RoomMember member : room.members)
        {
            if (member.pick < 0)
            {
                allPicked = false;

                break;
            }
        }

        this.start.setVisible(host);
        this.start.setEnabled(host && allPicked && !room.isRecording());
    }

    private class RoomView extends UIElement
    {
        @Override
        public void render(UIContext context)
        {
            super.render(context);

            Room room = CoopSessionClient.room;

            if (room == null)
            {
                return;
            }

            UUID self = MinecraftClient.getInstance().player == null ? null : MinecraftClient.getInstance().player.getUuid();

            if (self == null)
            {
                return;
            }

            int screenW = context.menu.width;
            int screenH = context.menu.height;

            CollabCoopClientNetwork.sendMouseThrottled(
                room.id,
                (float) context.mouseX / Math.max(1, screenW),
                (float) context.mouseY / Math.max(1, screenH)
            );

            this.renderReplayBoxes(context, room, self);
            this.renderMembers(context, room);
            this.renderMice(context, room, self);
        }

        private void renderReplayBoxes(UIContext context, Room room, UUID self)
        {
            int primary = 0xFF000000 | BBSSettings.primaryColor.get();
            int x = this.area.x + 10;
            int y = this.area.y + 6;
            int maxBoxBottom = this.area.ey();

            for (int i = 0; i < room.replayLabels.size() && y + BOX_H < maxBoxBottom; i++)
            {
                String label = room.replayLabels.get(i);
                UUID claimer = this.claimerOf(room, i);
                boolean mine = self.equals(claimer);
                int frameColor = claimer != null ? 0xFF2FBF2F : primary;

                context.batcher.box(x, y, x + BOX_W, y + 1, frameColor);
                context.batcher.box(x, y + BOX_H - 1, x + BOX_W, y + BOX_H, frameColor);
                context.batcher.box(x, y, x + 1, y + BOX_H, frameColor);
                context.batcher.box(x + BOX_W - 1, y, x + BOX_W, y + BOX_H, frameColor);

                if (claimer != null)
                {
                    for (RoomMember member : room.members)
                    {
                        if (member.pick == i)
                        {
                            int ax = x + 4;
                            int ay = y - 8;

                            context.batcher.box(ax - 1, ay - 1, ax + 15, ay + 15, 0xFF2FBF2F);
                            UIPlayerFaceRenderer.draw(context.batcher, member.name, member.uuid, ax, ay, 14);
                        }
                    }
                }

                String name = label.isEmpty()
                    ? UIKeys.COLLAB_COOP_ROOM_REPLAY.get().replace("{index}", String.valueOf(i + 1))
                    : label;

                context.batcher.text(name, x + 6, y + (BOX_H - context.batcher.getFont().getHeight()) / 2 + 1,
                    mine ? 0xFF7CFC7C : Colors.LIGHTEST_GRAY, false);

                y += BOX_H + GAP;
            }
        }

        private void renderMembers(UIContext context, Room room)
        {
            int rx = this.area.ex() - 160;
            int ry = this.area.y + 6;

            for (RoomMember member : room.members)
            {
                boolean picked = member.pick >= 0;
                int outline = picked ? 0xFF2FBF2F : Colors.GRAY;

                context.batcher.box(rx - 1, ry - 1, rx + 17, ry + 17, outline);
                UIPlayerFaceRenderer.draw(context.batcher, member.name, member.uuid, rx, ry, 16);

                String label = member.name + (member.uuid.equals(room.host) ? " \u2605" : "");

                context.batcher.text(label, rx + 22, ry + 4, picked ? Colors.WHITE : Colors.GRAY, false);

                ry += 22;
            }
        }

        private void renderMice(UIContext context, Room room, UUID self)
        {
            for (RoomMember member : room.members)
            {
                if (member.uuid.equals(self))
                {
                    continue;
                }

                float[] pos = room.mice.get(member.uuid);

                if (pos == null)
                {
                    continue;
                }

                int color = CollabPresenceClient.getPlayerColor(member.uuid);
                int dot = 0xFF000000 | color;
                int dx = this.area.x + (int) (pos[0] * this.area.w);
                int dy = this.area.y + (int) (pos[1] * this.area.h);

                context.batcher.box(dx - 2, dy - 2, dx + 2, dy + 2, dot);
                context.batcher.box(dx - 1, dy - 1, dx + 1, dy + 1, 0xFFFFFFFF);
            }
        }

        private UUID claimerOf(Room room, int index)
        {
            for (RoomMember member : room.members)
            {
                if (member.pick == index)
                {
                    return member.uuid;
                }
            }

            return null;
        }

        @Override
        public boolean subMouseClicked(UIContext context)
        {
            Room room = CoopSessionClient.room;

            if (room == null || room.isRecording())
            {
                return super.subMouseClicked(context);
            }

            UUID self = MinecraftClient.getInstance().player == null ? null : MinecraftClient.getInstance().player.getUuid();

            if (self == null)
            {
                return super.subMouseClicked(context);
            }

            int x = this.area.x + 10;
            int y = this.area.y + 6;

            for (int i = 0; i < room.replayLabels.size(); i++)
            {
                boolean hit = context.mouseX >= x && context.mouseX < x + BOX_W
                    && context.mouseY >= y - 8 && context.mouseY < y + BOX_H;

                if (hit)
                {
                    UUID claimer = this.claimerOf(room, i);

                    if (context.mouseButton == 0)
                    {
                        if (claimer == null)
                        {
                            CollabCoopClientNetwork.sendPick(room.id, i);
                        }

                        return true;
                    }
                    else if (context.mouseButton == 1 && self.equals(claimer))
                    {
                        CollabCoopClientNetwork.sendPick(room.id, -1);

                        return true;
                    }

                    return true;
                }

                y += BOX_H + GAP;
            }

            return super.subMouseClicked(context);
        }
    }
}
