package mchorse.bbs_mod.collab.presence;

import mchorse.bbs_mod.collab.locks.UIPlayerFaceRenderer;
import mchorse.bbs_mod.collab.network.CollabFilmClientNetwork;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.ui.film.UIClips;
import mchorse.bbs_mod.ui.film.UIClipsPanel;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.UIKeyframeDopeSheet;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.MinecraftClient;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Renders live collaborator cursors, playheads, player heads, and remote keyframe
 * selection highlights inside clip timelines, keyframe dope sheets, replay rows, and film lists.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class CollabTimelineCursorRenderer
{
    public static final int EDITOR_CAMERA = 0;
    public static final int EDITOR_REPLAY = 1;
    public static final int EDITOR_ACTION = 2;
    public static final int EDITOR_CAMERA_KEYFRAMES = 10;
    public static final int EDITOR_REPLAY_CATEGORY_BASE = 20;

    public static int resolveEditorType(UIFilmPanel panel)
    {
        if (panel == null)
        {
            return -1;
        }

        if (isEmbeddedCameraKeyframesOpen(panel))
        {
            return EDITOR_CAMERA_KEYFRAMES;
        }

        if (panel.cameraEditor != null && panel.cameraEditor.isVisible())
        {
            return EDITOR_CAMERA;
        }

        if (panel.replayEditor != null && panel.replayEditor.isVisible())
        {
            return EDITOR_REPLAY_CATEGORY_BASE + panel.replayEditor.getCategory().ordinal();
        }

        if (panel.actionEditor != null && panel.actionEditor.isVisible())
        {
            return EDITOR_ACTION;
        }

        return -1;
    }

    public static boolean isEmbeddedCameraKeyframesOpen(UIFilmPanel panel)
    {
        return getEmbeddedCameraKeyframes(panel) != null;
    }

    public static UIKeyframeEditor getEmbeddedCameraKeyframes(UIFilmPanel panel)
    {
        if (panel == null || panel.cameraEditor == null || panel.cameraEditor.clips == null)
        {
            return null;
        }

        UIElement embedded = panel.cameraEditor.clips.getEmbeddedView();

        if (embedded instanceof UIKeyframeEditor keyframeEditor && keyframeEditor.isVisible())
        {
            return keyframeEditor;
        }

        return null;
    }

    public static void renderClipTimelinePresence(UIClips clips, UIClipsPanel clipsPanel, UIContext context)
    {
        if (!CollabFilmClientNetwork.isConnected() || clips == null || clipsPanel == null || clipsPanel.filmPanel == null)
        {
            return;
        }

        UIFilmPanel filmPanel = clipsPanel.filmPanel;
        int editorType = clipsPanel == filmPanel.actionEditor ? EDITOR_ACTION : EDITOR_CAMERA;

        if (editorType == EDITOR_CAMERA && isEmbeddedCameraKeyframesOpen(filmPanel))
        {
            return;
        }

        Area area = clips.area;
        UUID localId = localUuid();
        Film film = filmPanel.getData();
        String filmId = film == null ? null : film.getId();

        for (Map.Entry<UUID, CollabPresenceTypes.CursorPosition> entry : CollabPresenceClient.getCursors().entrySet())
        {
            UUID uuid = entry.getKey();

            if (localId != null && localId.equals(uuid))
            {
                continue;
            }

            if (filmId != null && !CollabPresenceClient.getPlayersInFilm(filmId).contains(uuid))
            {
                continue;
            }

            CollabPresenceTypes.CursorPosition cp = entry.getValue();

            if (cp.editorType != editorType)
            {
                continue;
            }

            int color = CollabPresenceClient.getPlayerColor(uuid);

            if (cp.playheadTick >= 0)
            {
                int px = clips.toGraphX(cp.playheadTick);

                if (px >= area.x && px <= area.ex())
                {
                    context.batcher.box(px, area.y, px + 1, area.ey(), Colors.setA(color, 0.7F));
                }
            }

            if (cp.currentTick < 0F || cp.currentRow < 0F)
            {
                continue;
            }

            int cx = (int) clips.scale.to(cp.currentTick);
            int cy = clips.toLayerY(Math.round(cp.currentRow)) + clips.getLayerHeight() / 2;

            if (area.isInside(cx, cy))
            {
                drawCursorMarker(context, uuid, color, cx, cy);
            }
        }
    }

    public static void renderKeyframeSheetPresence(UIKeyframeDopeSheet dopeSheet, UIFilmPanel filmPanel, UIContext context)
    {
        if (!CollabFilmClientNetwork.isConnected() || dopeSheet == null || filmPanel == null || filmPanel.getData() == null)
        {
            if (dopeSheet != null)
            {
                dopeSheet.setExternalHighlights(Collections.emptyMap());
            }

            return;
        }

        UIKeyframes keyframes = dopeSheet.getKeyframes();

        if (keyframes == null)
        {
            return;
        }

        int localEditorType = isEmbeddedCameraKeyframesOpen(filmPanel)
            ? EDITOR_CAMERA_KEYFRAMES
            : EDITOR_REPLAY_CATEGORY_BASE + filmPanel.replayEditor.getCategory().ordinal();
        Film film = filmPanel.getData();
        String filmId = film.getId();
        UUID localId = localUuid();
        int currentReplayIdx = CollabPresenceClient.getCurrentReplayIndex(filmPanel, film);
        List<UUID> onSameReplay = currentReplayIdx >= 0 ? CollabPresenceClient.getPlayersOnReplay(filmId, currentReplayIdx) : Collections.emptyList();
        Set<UUID> sameReplaySet = new HashSet<>(onSameReplay);
        Map<String, Map<Integer, Integer>> highlights = new HashMap<>();
        List<UIKeyframeSheet> sheets = dopeSheet.getSheets();
        Area area = keyframes.area;

        for (Map.Entry<UUID, CollabPresenceTypes.CursorPosition> entry : CollabPresenceClient.getCursors().entrySet())
        {
            UUID uuid = entry.getKey();

            if (localId != null && localId.equals(uuid))
            {
                continue;
            }

            CollabPresenceTypes.CursorPosition cp = entry.getValue();

            if (cp.editorType != localEditorType)
            {
                continue;
            }

            if (localEditorType != EDITOR_CAMERA_KEYFRAMES && !sameReplaySet.isEmpty() && !sameReplaySet.contains(uuid))
            {
                continue;
            }

            int color = CollabPresenceClient.getPlayerColor(uuid);

            if (cp.playheadTick >= 0)
            {
                int px = keyframes.toGraphX(cp.playheadTick);

                if (px >= area.x && px <= area.ex())
                {
                    context.batcher.box(px, area.y, px + 1, area.ey(), Colors.setA(color, 0.7F));
                }
            }

            for (int encoded : cp.selectedIndices)
            {
                int sheetIdx = encoded >> 16;
                int keyIdx = encoded & 0xFFFF;

                if (sheetIdx >= 0 && sheetIdx < sheets.size())
                {
                    highlights.computeIfAbsent(sheets.get(sheetIdx).id, (k) -> new HashMap<>()).put(keyIdx, color);
                }
            }

            if (cp.currentTick < 0F || cp.currentRow < 0F)
            {
                continue;
            }

            int cx = keyframes.toGraphX(cp.currentTick);
            int cy = dopeSheet.getCollabRowY(cp.currentRow);

            if (area.isInside(cx, cy))
            {
                drawCursorMarker(context, uuid, color, cx, cy);
            }
        }

        dopeSheet.setExternalHighlights(highlights);
    }

    public static void renderFilmBrowserPresence(UIContext context, String filmId, int x, int y)
    {
        if (!CollabFilmClientNetwork.isConnected() || filmId == null || filmId.isEmpty())
        {
            return;
        }

        List<UUID> players = CollabPresenceClient.getPlayersInFilm(filmId);

        if (players.isEmpty())
        {
            return;
        }

        int drawX = x;

        for (UUID uuid : players)
        {
            drawFramedFace(context, uuid, drawX, y, 10);
            drawX += 12;
        }
    }

    public static void renderReplayRowPresence(UIContext context, String filmId, int replayIndex, int rightX, int y, int itemHeight)
    {
        if (!CollabFilmClientNetwork.isConnected() || filmId == null || replayIndex < 0)
        {
            return;
        }

        List<UUID> players = CollabPresenceClient.getPlayersOnReplay(filmId, replayIndex);

        if (players.isEmpty())
        {
            return;
        }

        int drawX = rightX - 12;
        int drawY = y + Math.max(0, (itemHeight - 10) / 2);

        for (UUID uuid : players)
        {
            drawFramedFace(context, uuid, drawX, drawY, 10);
            drawX -= 12;
        }
    }

    private static void drawCursorMarker(UIContext context, UUID uuid, int color, int cx, int cy)
    {
        int full = color | Colors.A100;

        context.batcher.box(cx - 4, cy, cx + 5, cy + 1, full);
        context.batcher.box(cx, cy - 4, cx + 1, cy + 5, full);
        drawFramedFace(context, uuid, cx + 5, cy + 5, 10);
    }

    private static void drawFramedFace(UIContext context, UUID uuid, int x, int y, int size)
    {
        int border = CollabPresenceClient.getPlayerColor(uuid) | Colors.A100;

        context.batcher.box(x - 1, y - 1, x + size + 1, y + size + 1, border);
        UIPlayerFaceRenderer.draw(context.batcher, "", uuid, x, y, size);
    }

    private static UUID localUuid()
    {
        MinecraftClient mc = MinecraftClient.getInstance();

        return mc.player == null ? null : mc.player.getUuid();
    }

    private CollabTimelineCursorRenderer()
    {}
}
