package mchorse.bbs_mod.collab.coop;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.coop.CoopSessionClient.Room;
import mchorse.bbs_mod.collab.coop.CoopSessionClient.RoomMember;
import mchorse.bbs_mod.collab.locks.UIPlayerFaceRenderer;
import mchorse.bbs_mod.collab.network.CollabCoopClientNetwork;
import mchorse.bbs_mod.collab.presence.CollabPresenceClient;
import mchorse.bbs_mod.collab.ui.UICollabChrome;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIWindowOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Colors;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import net.minecraft.client.MinecraftClient;

import java.util.UUID;

/**
 * CML 3.0 cooperative recording picking room: scrollable replay slot cards on the left,
 * participant readiness roster on the right, named shared mouse pointers, explicit slot
 * release, and the host's start button once every participant has claimed a slot.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
@Environment(EnvType.CLIENT)
public class UICoopRoomPanel extends UIWindowOverlayPanel
{
    private static final int PADDING = 8;
    private static final int GAP = 8;
    private static final int HEADER_H = 26;
    private static final int FOOTER_H = 24;
    private static final int SLOT_H = 40;
    private static final int MEMBER_H = 30;

    private final UIElement headerBar;
    private final UIScrollView slotsScroll;
    private final UIScrollView membersScroll;
    private final UILabel slotsTitle;
    private final UILabel membersTitle;
    private final UIButton start;
    private final UIButton release;

    private int lastLayoutSignature = -1;

    public UICoopRoomPanel()
    {
        super(UIKeys.COLLAB_COOP_ROOM_TITLE);

        this.resizable(480, 320);

        this.headerBar = new HeaderBar();
        this.headerBar.relative(this.content).xy(PADDING, PADDING).w(1F, -PADDING * 2).h(HEADER_H);

        int bodyTop = PADDING + HEADER_H + GAP;
        int bodyBottom = PADDING + FOOTER_H + GAP;

        UIElement leftPane = new UIElement();
        leftPane.relative(this.content).xy(PADDING, bodyTop).w(0.58F, -PADDING - GAP / 2).h(1F, -(bodyTop + bodyBottom));

        UIElement rightPane = new UIElement();
        rightPane.relative(this.content).x(0.58F, GAP / 2).y(bodyTop).w(0.42F, -PADDING - GAP / 2).h(1F, -(bodyTop + bodyBottom));

        this.slotsTitle = UI.label(UIKeys.COLLAB_COOP_ROOM_SLOTS_HEADER).color(Colors.LIGHTER_GRAY);
        this.slotsTitle.relative(leftPane).xy(2, 0).w(1F, -4).h(14);

        this.slotsScroll = new UIScrollView();
        this.slotsScroll.column(4).vertical().stretch().scroll().padding(5);
        this.slotsScroll.relative(leftPane).xy(0, 16).w(1F).h(1F, -16);
        leftPane.add(this.slotsTitle, this.slotsScroll);

        this.membersTitle = UI.label(UIKeys.COLLAB_COOP_ROOM_MEMBERS_HEADER).color(Colors.LIGHTER_GRAY);
        this.membersTitle.relative(rightPane).xy(2, 0).w(1F, -4).h(14);

        this.membersScroll = new UIScrollView();
        this.membersScroll.column(3).vertical().stretch().scroll().padding(5);
        this.membersScroll.relative(rightPane).xy(0, 16).w(1F).h(1F, -16);
        rightPane.add(this.membersTitle, this.membersScroll);

        this.start = new UIButton(UIKeys.COLLAB_COOP_ROOM_START, (b) ->
        {
            Room room = CoopSessionClient.room;

            if (room != null)
            {
                CollabCoopClientNetwork.sendStart(room.id);
            }
        });

        this.release = new UIButton(UIKeys.COLLAB_COOP_ROOM_RELEASE, (b) ->
        {
            Room room = CoopSessionClient.room;

            if (room != null && !room.isRecording())
            {
                CollabCoopClientNetwork.sendPick(room.id, -1);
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

        UIElement footer = UI.row(6, this.start, this.release, leave);
        footer.relative(this.content).x(PADDING).y(1F, -(PADDING + FOOTER_H)).w(1F, -PADDING * 2).h(FOOTER_H);

        this.content.add(this.headerBar, leftPane, rightPane, footer);
    }

    @Override
    protected void renderBackground(UIContext context)
    {
        super.renderBackground(context);

        UICollabChrome.renderPane(context, this.headerBar.area);
        UICollabChrome.renderPane(context, this.slotsScroll.area);
        UICollabChrome.renderPane(context, this.membersScroll.area);
    }

    @Override
    public void render(UIContext context)
    {
        Room room = CoopSessionClient.room;
        UUID self = selfUuid();

        if (room != null && self != null)
        {
            this.syncListsIfNeeded(room);
            this.updateControls(room, self);

            int screenW = Math.max(1, context.menu.width);
            int screenH = Math.max(1, context.menu.height);

            CollabCoopClientNetwork.sendMouseThrottled(
                room.id,
                (float) context.mouseX / screenW,
                (float) context.mouseY / screenH
            );
        }

        super.render(context);

        if (room != null && self != null)
        {
            this.renderSharedMice(context, room, self);
        }
    }

    private void syncListsIfNeeded(Room room)
    {
        int signature = 31 * room.replayLabels.size() + room.members.size();

        if (signature == this.lastLayoutSignature)
        {
            return;
        }

        this.lastLayoutSignature = signature;
        this.slotsScroll.removeAll();

        for (int i = 0; i < room.replayLabels.size(); i++)
        {
            this.slotsScroll.add(new ReplaySlotCard(i));
        }

        this.membersScroll.removeAll();

        for (int i = 0; i < room.members.size(); i++)
        {
            this.membersScroll.add(new MemberRow(i));
        }

        this.slotsScroll.resize();
        this.membersScroll.resize();
    }

    private void updateControls(Room room, UUID self)
    {
        boolean host = self.equals(room.host);
        boolean allPicked = !room.members.isEmpty();
        boolean selfPicked = false;

        for (RoomMember member : room.members)
        {
            if (member.pick < 0)
            {
                allPicked = false;
            }

            if (self.equals(member.uuid) && member.pick >= 0)
            {
                selfPicked = true;
            }
        }

        this.start.setVisible(host);
        this.start.setEnabled(host && allPicked && !room.isRecording());
        this.release.setEnabled(selfPicked && !room.isRecording());
    }

    private void renderSharedMice(UIContext context, Room room, UUID self)
    {
        FontRenderer font = context.batcher.getFont();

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

            int color = 0xff000000 | CollabPresenceClient.getPlayerColor(member.uuid);
            int dx = this.content.area.x + Math.round(pos[0] * this.content.area.w);
            int dy = this.content.area.y + Math.round(pos[1] * this.content.area.h);

            context.batcher.box(dx - 3, dy - 3, dx + 3, dy + 3, color);
            context.batcher.box(dx - 1, dy - 1, dx + 1, dy + 1, Colors.WHITE);

            if (member.name != null && !member.name.isEmpty())
            {
                int tw = font.getWidth(member.name);

                context.batcher.box(dx + 5, dy - 5, dx + tw + 11, dy + font.getHeight() - 1, 0xcc0d1118);
                context.batcher.outline(dx + 5, dy - 5, dx + tw + 11, dy + font.getHeight() - 1, color);
                context.batcher.textShadow(member.name, dx + 8, dy - 3, Colors.WHITE);
            }
        }
    }

    private static UUID selfUuid()
    {
        MinecraftClient mc = MinecraftClient.getInstance();

        return mc == null || mc.player == null ? null : mc.player.getUuid();
    }

    private static RoomMember claimerOf(Room room, int index)
    {
        for (RoomMember member : room.members)
        {
            if (member.pick == index)
            {
                return member;
            }
        }

        return null;
    }

    private final class HeaderBar extends UIElement
    {
        @Override
        public void render(UIContext context)
        {
            Room room = CoopSessionClient.room;

            if (room == null)
            {
                return;
            }

            FontRenderer font = context.batcher.getFont();
            int ready = 0;

            for (RoomMember member : room.members)
            {
                if (member.pick >= 0)
                {
                    ready += 1;
                }
            }

            String filmText = UIKeys.COLLAB_COOP_ROOM_FILM.format(room.filmId).get();
            String readyText = UIKeys.COLLAB_COOP_ROOM_READY_COUNT.format(ready, room.members.size()).get();
            int pillColor = ready == room.members.size() && !room.members.isEmpty()
                ? UICollabChrome.ONLINE_COLOR
                : UICollabChrome.WARN_COLOR;
            int pillW = font.getWidth(readyText) + 12;

            context.batcher.textShadow(
                font.limitToWidth(filmText, Math.max(40, this.area.w - pillW - 22)),
                this.area.x + 8,
                this.area.my() - font.getHeight() / 2,
                Colors.WHITE
            );

            UICollabChrome.renderPill(context, this.area.ex() - pillW - 6, this.area.my() - 7, readyText, pillColor);
        }
    }

    private final class ReplaySlotCard extends UIElement
    {
        private final int slotIndex;

        private ReplaySlotCard(int slotIndex)
        {
            this.slotIndex = slotIndex;
            this.h(SLOT_H);
        }

        @Override
        public boolean subMouseClicked(UIContext context)
        {
            Room room = CoopSessionClient.room;
            UUID self = selfUuid();

            if (!this.area.isInside(context) || room == null || self == null || room.isRecording())
            {
                return super.subMouseClicked(context);
            }

            RoomMember claimer = claimerOf(room, this.slotIndex);

            if (context.mouseButton == 0 && claimer == null)
            {
                CollabCoopClientNetwork.sendPick(room.id, this.slotIndex);

                return true;
            }

            if (context.mouseButton == 1 && claimer != null && self.equals(claimer.uuid))
            {
                CollabCoopClientNetwork.sendPick(room.id, -1);

                return true;
            }

            return super.subMouseClicked(context);
        }

        @Override
        public void render(UIContext context)
        {
            Room room = CoopSessionClient.room;

            if (room == null || this.slotIndex >= room.replayLabels.size())
            {
                return;
            }

            UUID self = selfUuid();
            RoomMember claimer = claimerOf(room, this.slotIndex);
            boolean mine = claimer != null && self != null && self.equals(claimer.uuid);
            boolean hover = this.area.isInside(context);
            int accent = mine ? UICollabChrome.ONLINE_COLOR
                : (claimer != null ? 0xff4fa8ff : (Colors.A100 | BBSSettings.primaryColor.get()));

            int bg = mine ? Colors.setA(UICollabChrome.ONLINE_COLOR, 0.18F)
                : (claimer != null ? 0x264fa8ff : (hover ? 0x2a000000 : 0x1c000000));
            int border = (claimer != null || hover) ? Colors.setA(accent, 0.75F) : Colors.A25;

            this.area.render(context.batcher, bg);
            context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), border);
            context.batcher.box(this.area.x, this.area.y, this.area.x + 3, this.area.ey(), claimer != null ? accent : Colors.A25);

            FontRenderer font = context.batcher.getFont();
            String rawLabel = room.replayLabels.get(this.slotIndex);
            String title = rawLabel.isEmpty()
                ? UIKeys.COLLAB_COOP_ROOM_REPLAY.get().replace("{index}", String.valueOf(this.slotIndex + 1))
                : rawLabel;

            int textX = this.area.x + 10;

            if (claimer != null)
            {
                int avatarY = this.area.my() - 8;

                UIPlayerFaceRenderer.draw(context.batcher, claimer.name, claimer.uuid, textX, avatarY, 16);
                textX += 22;
            }

            int maxW = Math.max(30, this.area.ex() - textX - 10);

            context.batcher.textShadow(font.limitToWidth(title, maxW), textX, this.area.y + 7, mine ? 0xff9dffb5 : Colors.WHITE);

            String sub = claimer != null
                ? claimer.name
                : UIKeys.COLLAB_COOP_ROOM_CLICK_CLAIM.get();

            context.batcher.textShadow(font.limitToWidth(sub, maxW), textX, this.area.y + 21, claimer != null ? Colors.LIGHTER_GRAY : Colors.GRAY);
        }
    }

    private final class MemberRow extends UIElement
    {
        private final int memberIndex;

        private MemberRow(int memberIndex)
        {
            this.memberIndex = memberIndex;
            this.h(MEMBER_H);
        }

        @Override
        public void render(UIContext context)
        {
            Room room = CoopSessionClient.room;

            if (room == null || this.memberIndex >= room.members.size())
            {
                return;
            }

            RoomMember member = room.members.get(this.memberIndex);
            boolean picked = member.pick >= 0;
            boolean isHost = member.uuid.equals(room.host);

            this.area.render(context.batcher, 0x1a000000);
            context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), Colors.A25);

            int faceX = this.area.x + 6;
            int faceY = this.area.my() - 8;

            UIPlayerFaceRenderer.draw(context.batcher, member.name, member.uuid, faceX, faceY, 16);

            FontRenderer font = context.batcher.getFont();
            String status = picked
                ? "#" + (member.pick + 1)
                : UIKeys.COLLAB_COOP_ROOM_WAITING.get();
            int statusW = font.getWidth(status) + 12;
            String label = member.name + (isHost ? " \u2605" : "");
            int maxNameW = Math.max(20, this.area.w - 32 - statusW);

            context.batcher.textShadow(
                font.limitToWidth(label, maxNameW),
                faceX + 22,
                this.area.my() - font.getHeight() / 2,
                picked ? Colors.WHITE : Colors.LIGHTER_GRAY
            );

            UICollabChrome.renderPill(
                context,
                this.area.ex() - statusW - 5,
                this.area.my() - 7,
                status,
                picked ? UICollabChrome.ONLINE_COLOR : UICollabChrome.WARN_COLOR
            );
        }
    }
}
