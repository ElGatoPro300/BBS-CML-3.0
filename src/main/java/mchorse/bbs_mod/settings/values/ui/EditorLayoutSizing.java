package mchorse.bbs_mod.settings.values.ui;

/** Computes viewport constraints without modifying the saved editor layout. */
public final class EditorLayoutSizing
{
    private EditorLayoutSizing()
    {}

    public static EditorLayoutNode fit(EditorLayoutNode node, float width, float height)
    {
        if (!(node instanceof EditorLayoutNode.SplitterNode splitter))
        {
            return node;
        }

        float ratio = ratio(splitter, splitter.isHorizontal() ? height : width);
        float firstWidth = splitter.isHorizontal() ? width : width * ratio;
        float firstHeight = splitter.isHorizontal() ? height * ratio : height;
        float secondWidth = splitter.isHorizontal() ? width : width - firstWidth;
        float secondHeight = splitter.isHorizontal() ? height - firstHeight : height;

        return new EditorLayoutNode.SplitterNode(splitter.isHorizontal(), ratio,
            fit(splitter.getFirst(), firstWidth, firstHeight), fit(splitter.getSecond(), secondWidth, secondHeight));
    }

    public static float ratio(EditorLayoutNode.SplitterNode splitter, float pixels)
    {
        if (pixels <= 0F)
        {
            return splitter.getRatio();
        }

        boolean horizontal = splitter.isHorizontal();
        int first = minimum(splitter.getFirst(), horizontal);
        int second = minimum(splitter.getSecond(), horizontal);

        if (pixels < first + second)
        {
            return first / (float) (first + second);
        }

        return Math.max(first / pixels, Math.min(1F - second / pixels, splitter.getRatio()));
    }

    private static int minimum(EditorLayoutNode node, boolean horizontal)
    {
        if (node instanceof EditorLayoutNode.SplitterNode splitter)
        {
            int first = minimum(splitter.getFirst(), horizontal);
            int second = minimum(splitter.getSecond(), horizontal);

            return splitter.isHorizontal() == horizontal ? first + second : Math.max(first, second);
        }

        return horizontal ? 80 : 160;
    }
}
