package mchorse.bbs_mod.eastereggs;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure domain session tracker for interactive easter egg and achievement counters.
 * Owned per-dashboard session (zero mutable static state).
 */
public class EasterEggSessionTracker
{
    /* Standard GLFW keycodes: UP, UP, DOWN, DOWN, LEFT, RIGHT, LEFT, RIGHT, B, A */
    private static final int[] KONAMI_SEQUENCE = { 265, 265, 264, 264, 263, 262, 263, 262, 66, 65 };

    private static final int POKE_TARGET = 15;
    private static final long POKE_RESET_MS = 2500L;

    private static final int RAPID_SAVE_TARGET = 5;
    private static final long RAPID_SAVE_WINDOW_MS = 3000L;

    private static final int COLOR_CHANGE_TARGET = 10;
    private static final int UNDO_TARGET = 50;
    private static final int FILM_CLIPS_TARGET = 10;
    private static final int FILM_KEYFRAMES_TARGET = 100;
    private static final int FILM_REPLAYS_TARGET = 10;
    private static final int CHAOS_PANELS_TARGET = 5;

    private int konamiIndex;
    private int pokeCount;
    private long lastPokeMs;
    private final Deque<Long> saveTimestamps = new ArrayDeque<>();
    private int colorChangeCount;
    private int undoCount;
    private final Set<String> visitedPanels = new HashSet<>();

    /**
     * Advances the Konami code detector.
     *
     * @return {@code true} when the full 10-key sequence completes.
     */
    public boolean recordKey(int keyCode)
    {
        if (keyCode == KONAMI_SEQUENCE[this.konamiIndex])
        {
            this.konamiIndex += 1;

            if (this.konamiIndex >= KONAMI_SEQUENCE.length)
            {
                this.konamiIndex = 0;

                return true;
            }

            return false;
        }

        this.konamiIndex = (keyCode == KONAMI_SEQUENCE[0]) ? 1 : 0;

        return false;
    }

    /**
     * Tracks rapid consecutive clicks on the BBS brand menu item.
     */
    public boolean recordBrandPoke(long nowMs)
    {
        if (nowMs - this.lastPokeMs > POKE_RESET_MS)
        {
            this.pokeCount = 0;
        }

        this.lastPokeMs = nowMs;
        this.pokeCount += 1;

        if (this.pokeCount >= POKE_TARGET)
        {
            this.pokeCount = 0;

            return true;
        }

        return false;
    }

    /**
     * Tracks Ctrl+S / save invocations within a 3-second sliding window.
     */
    public boolean recordSave(long nowMs)
    {
        this.saveTimestamps.addLast(nowMs);

        while (!this.saveTimestamps.isEmpty() && nowMs - this.saveTimestamps.peekFirst() > RAPID_SAVE_WINDOW_MS)
        {
            this.saveTimestamps.removeFirst();
        }

        if (this.saveTimestamps.size() >= RAPID_SAVE_TARGET)
        {
            this.saveTimestamps.clear();

            return true;
        }

        return false;
    }

    public boolean recordPrimaryColorChange()
    {
        this.colorChangeCount += 1;

        return this.colorChangeCount >= COLOR_CHANGE_TARGET;
    }

    public boolean recordUndo()
    {
        this.undoCount += 1;

        return this.undoCount >= UNDO_TARGET;
    }

    public boolean recordPanelVisit(String panelKey)
    {
        if (panelKey == null || panelKey.isEmpty())
        {
            return false;
        }

        this.visitedPanels.add(panelKey);

        return this.visitedPanels.size() >= CHAOS_PANELS_TARGET;
    }

    /**
     * Evaluates film milestones on save (Film Director & Clone Army).
     */
    public List<String> evaluateFilmMilestones(Film film)
    {
        List<String> unlocked = new ArrayList<>();

        if (film == null)
        {
            return unlocked;
        }

        int clips = film.camera.get().size();
        int replays = film.replays.getList().size();

        if (clips >= FILM_CLIPS_TARGET || countFilmKeyframes(film) >= FILM_KEYFRAMES_TARGET)
        {
            unlocked.add(EasterEggRegistry.ID_FILM_DIRECTOR);
        }

        if (replays >= FILM_REPLAYS_TARGET)
        {
            unlocked.add(EasterEggRegistry.ID_CLONE_ARMY);
        }

        return unlocked;
    }

    public static int countFilmKeyframes(Film film)
    {
        int total = 0;

        for (Replay replay : film.replays.getList())
        {
            total += countKeyframesInValue(replay.keyframes);
            total += countKeyframesInValue(replay.properties);

            if (total >= FILM_KEYFRAMES_TARGET)
            {
                return total;
            }
        }

        return total;
    }

    private static int countKeyframesInValue(BaseValue value)
    {
        if (value instanceof KeyframeChannel<?> channel)
        {
            return channel.getKeyframes().size();
        }

        if (value instanceof ValueGroup group)
        {
            int sum = 0;

            for (BaseValue child : group.getAll())
            {
                sum += countKeyframesInValue(child);
            }

            return sum;
        }

        return 0;
    }
}
