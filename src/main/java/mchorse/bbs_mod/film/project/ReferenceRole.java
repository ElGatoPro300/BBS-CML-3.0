package mchorse.bbs_mod.film.project;

/** What a string of a document points at. */
public enum ReferenceRole
{
    /** A link to an asset file or folder ({@code assets:textures/a.png}). */
    ASSET,
    /** A model folder, by its path inside {@code models/}. */
    MODEL,
    /** A particle effect, by its path inside {@code particles/} without extension. */
    PARTICLE,
    /** A structure id: {@code assets:house} is a file of {@code structures/}, any other namespace is of the world or the game. */
    STRUCTURE,
    /** The path of a structure file, as documents of 2.2 saved it. */
    STRUCTURE_FILE,
    /** A font file of {@code fonts/}, by its name without extension. */
    FONT,
    /** Text of an asset document that could be a path next to it. */
    RELATIVE
}
