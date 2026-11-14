package mchorse.bbs_mod.forms.renderers.outline.geometry;

import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;

/** TEMP-DIAG: a line of the log at most once a second for each key. Remove with the loggers that use it when the outline of the recorded forms is confirmed. */
final class OutlineDiag
{
    private static final Map<String, Long> LAST = new HashMap<>();

    private OutlineDiag()
    {}

    static void log(String key, String format, Object... arguments)
    {
        long now = System.currentTimeMillis();
        Long last = LAST.get(key);

        if (last != null && now - last < 1000L)
        {
            return;
        }

        LAST.put(key, now);
        LoggerFactory.getLogger("BBS/Diag" + key).info("TEMP-DIAG " + key + ": " + format, arguments);
    }
}
