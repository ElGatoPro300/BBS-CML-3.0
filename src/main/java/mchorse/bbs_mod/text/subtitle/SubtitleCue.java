package mchorse.bbs_mod.text.subtitle;

import mchorse.bbs_mod.text.style.TextSpans;

/**
 * A subtitle of a file.
 *
 * @param start when it appears, in milliseconds, and {@code end} when it goes
 * @param text as a subtitle clip has it, with its brackets escaped
 * @param spans the looks that the file gives to its letters
 */
public record SubtitleCue(long start, long end, String text, TextSpans spans)
{}
