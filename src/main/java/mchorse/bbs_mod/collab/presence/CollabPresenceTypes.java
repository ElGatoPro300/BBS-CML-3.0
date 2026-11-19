package mchorse.bbs_mod.collab.presence;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Pure domain types, editor identifiers, collaborator color palette, and cursor interpolation
 * math for live multi-user presence inside the film editor.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class CollabPresenceTypes
{
    public static final int EDITOR_NONE = 0;
    public static final int EDITOR_CAMERA_TIMELINE = 1;
    public static final int EDITOR_REPLAY_KEYFRAMES = 2;
    public static final int EDITOR_CAMERA_CLIP_KEYFRAMES = 3;
    public static final int EDITOR_ACTION_CLIP_KEYFRAMES = 4;

    private static final int[] PLAYER_COLOR_PALETTE = {
        0xFF5555, 0x55FF55, 0x55AAFF, 0xFFFF55,
        0xFF55FF, 0x55FFFF, 0xFFAA00, 0xAA55FF,
        0xFF77AA, 0x77FFAA, 0x00DDDD, 0xFF8855
    };

    private static final double INTERP_RATE = 12D;

    public static int pickAvailableColor(Set<Integer> usedColors, int seedIndex)
    {
        if (usedColors != null)
        {
            for (int candidate : PLAYER_COLOR_PALETTE)
            {
                if (!usedColors.contains(candidate))
                {
                    return candidate;
                }
            }
        }

        return PLAYER_COLOR_PALETTE[Math.floorMod(seedIndex, PLAYER_COLOR_PALETTE.length)];
    }

    private CollabPresenceTypes()
    {}

    /**
     * Mutable client-side smoothed cursor/playhead snapshot for a remote collaborator.
     */
    public static final class CursorPosition
    {
        public int editorType;
        public float currentTick;
        public float currentRow;
        public float targetTick;
        public float targetRow;
        public int playheadTick = -1;
        public List<Integer> selectedIndices = Collections.emptyList();
        public long lastUpdateTime = System.currentTimeMillis();

        public CursorPosition()
        {}

        public CursorPosition(int editorType, float tick, float row, List<Integer> selectedIndices, int playheadTick)
        {
            this.editorType = editorType;
            this.currentTick = tick;
            this.currentRow = row;
            this.targetTick = tick;
            this.targetRow = row;
            this.playheadTick = playheadTick;
            this.selectedIndices = selectedIndices == null ? Collections.emptyList() : new ArrayList<>(selectedIndices);
            this.lastUpdateTime = System.currentTimeMillis();
        }

        public void updateTarget(int editorType, float tick, float row, List<Integer> selectedIndices, int playheadTick)
        {
            boolean editorChanged = this.editorType != editorType;
            boolean invalidTarget = tick < 0F || row < 0F;

            this.editorType = editorType;
            this.targetTick = tick;
            this.targetRow = row;
            this.playheadTick = playheadTick;
            this.selectedIndices = selectedIndices == null ? Collections.emptyList() : new ArrayList<>(selectedIndices);

            if (editorChanged || invalidTarget || this.currentTick < 0F || this.currentRow < 0F)
            {
                this.currentTick = tick;
                this.currentRow = row;
            }
        }

        public void stepInterpolation(long nowMs)
        {
            long elapsedMs = Math.max(0L, nowMs - this.lastUpdateTime);

            this.lastUpdateTime = nowMs;

            if (this.targetTick < 0F || this.targetRow < 0F)
            {
                this.currentTick = this.targetTick;
                this.currentRow = this.targetRow;

                return;
            }

            if (this.currentTick < 0F || this.currentRow < 0F)
            {
                this.currentTick = this.targetTick;
                this.currentRow = this.targetRow;

                return;
            }

            double dt = Math.min(0.1D, elapsedMs / 1000D);
            double factor = 1D - Math.exp(-dt * INTERP_RATE);

            this.currentTick += (float) ((this.targetTick - this.currentTick) * factor);
            this.currentRow += (float) ((this.targetRow - this.currentRow) * factor);
        }
    }

    /**
     * Authoritative server-side presence record for one player inside a film.
     */
    public static final class ServerCursorState
    {
        public String filmId = "";
        public int editorType;
        public float tick = -1F;
        public float row = -1F;
        public List<Integer> selectedIndices = Collections.emptyList();
        public int playheadTick = -1;
    }
}
