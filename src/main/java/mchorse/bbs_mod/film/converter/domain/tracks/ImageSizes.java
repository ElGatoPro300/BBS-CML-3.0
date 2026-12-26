package mchorse.bbs_mod.film.converter.domain.tracks;

/** The size in pixels of the images a film uses, which BBS FS draws them by; 3.0 keeps the size on the screen instead. */
public interface ImageSizes
{
    ImageSizes UNKNOWN = (link) -> null;

    /** @return width and height, or null when the image cannot be read */
    int[] get(String link);
}
