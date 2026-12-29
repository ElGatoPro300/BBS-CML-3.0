package mchorse.bbs_mod.film.converter.domain.mineimator;

/** The ids of the pictures an object wears: its colors, its material and its normals. */
public record MineimatorPictures(String texture, String material, String normal)
{
    private static final String SEPARATOR = "\n";
    /** What a project writes for a picture that is left out. */
    private static final String NONE = "none";

    /** @param text what {@link #toText()} gave */
    public static MineimatorPictures parse(String text)
    {
        String[] parts = text.split(SEPARATOR, -1);

        return new MineimatorPictures(parts[0], parts.length < 3 ? "" : parts[1], parts.length < 3 ? "" : parts[2]);
    }

    /** What a template says when it has no picture. */
    private static String clean(String id)
    {
        return id.equals(NONE) || id.equals("null") || id.equals("default") ? "" : id;
    }

    public String toText()
    {
        return this.material.isEmpty() && this.normal.isEmpty() ? this.texture : this.texture + SEPARATOR + this.material + SEPARATOR + this.normal;
    }

    /** The same with the material and the normals of a template where nothing says them. */
    public MineimatorPictures complete(String material, String normal)
    {
        return new MineimatorPictures(this.texture, clean(this.material.isEmpty() ? material : this.material), clean(this.normal.isEmpty() ? normal : this.normal));
    }

    public boolean isPlain()
    {
        return this.material.isEmpty() && this.normal.isEmpty();
    }
}
