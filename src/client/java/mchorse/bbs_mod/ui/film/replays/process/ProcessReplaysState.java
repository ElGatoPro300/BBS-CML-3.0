package mchorse.bbs_mod.ui.film.replays.process;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Session prefs for the process-replays overlay (remembered across opens).
 */
final class ProcessReplaysState
{
    static final ProcessReplaysState INSTANCE = new ProcessReplaysState();

    String expression = "v";
    List<String> properties = new ArrayList<>(Arrays.asList("x"));
    boolean advanced;
    boolean fill = false;
    int lookAtTarget = -1;

    NormalOperation operation = NormalOperation.RANDOM;
    double randomMin = -1;
    double randomMax = 1;
    double lineOffset = 1;
    double size = 3;
    double shift = 1;

    private ProcessReplaysState()
    {}
}
