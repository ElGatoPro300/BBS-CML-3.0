package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import org.joml.Vector2i;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The size of the picture of the secondary views. They are for working on the scene, so it doesn't depend on the one of
 * the video: it is the shape that was picked with the quality as its longest side, or any size.
 */
final class ViewSize
{
    static final int MIN_WIDTH = 160;
    static final int MIN_HEIGHT = 90;
    static final int MAX = 3840;

    private static final String PANEL = "panel";
    private static final String VIDEO = "video";
    private static final String CUSTOM = "custom";
    private static final String[] RATIOS = {"16:9", "21:9", "4:3", "1:1", "9:16"};
    private static final Pattern NUMBERS = Pattern.compile("\\D*(\\d{1,5})\\D+(\\d{1,5})\\D*");

    private ViewSize()
    {}

    /** @param width of the space there is for the picture, same for {@code height} */
    static Vector2i get(int width, int height)
    {
        String shape = BBSSettings.editorFreeViewShape.get();

        if (shape.equals(CUSTOM))
        {
            return new Vector2i(BBSSettings.editorFreeViewWidth.get(), BBSSettings.editorFreeViewHeight.get());
        }

        Vector2i ratio = switch (shape)
        {
            case PANEL -> new Vector2i(width, height);
            case VIDEO -> new Vector2i(BBSRendering.getVideoWidth(), BBSRendering.getVideoHeight());
            default -> parse(shape);
        };

        return scale(ratio == null ? new Vector2i(16, 9) : ratio, BBSSettings.editorFreeViewSize.get());
    }

    /** The size with that shape and longest side. One that is too thin gets as much as the smallest picture needs. */
    private static Vector2i scale(Vector2i ratio, int longest)
    {
        float aspect = (float) Math.max(1, ratio.x) / Math.max(1, ratio.y);
        float w = aspect >= 1F ? longest : longest * aspect;
        float h = aspect >= 1F ? longest / aspect : longest;
        float grow = Math.max(1F, Math.max(MIN_WIDTH / w, MIN_HEIGHT / h));

        return new Vector2i(Math.min(MAX, Math.round(w * grow)), Math.min(MAX, Math.round(h * grow)));
    }

    /** Two numbers with anything in between, or null. */
    private static Vector2i parse(String text)
    {
        Matcher matcher = NUMBERS.matcher(text);

        if (!matcher.matches())
        {
            return null;
        }

        Vector2i size = new Vector2i(Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)));

        return size.x == 0 || size.y == 0 ? null : size;
    }

    static void fill(ContextMenuManager menu, UIContext context)
    {
        option(menu, UIKeys.FILM_FREE_VIEW_SIZE_PANEL, PANEL);
        option(menu, UIKeys.FILM_FREE_VIEW_SIZE_VIDEO, VIDEO);

        for (String ratio : RATIOS)
        {
            option(menu, IKey.constant(ratio), ratio);
        }

        menu.action(Icons.EDIT, UIKeys.FILM_FREE_VIEW_SIZE_CUSTOM.format(BBSSettings.editorFreeViewWidth.get(), BBSSettings.editorFreeViewHeight.get()),
            BBSSettings.editorFreeViewShape.get().equals(CUSTOM), () -> askSize(context));
    }

    private static void option(ContextMenuManager menu, IKey label, String shape)
    {
        menu.action(Icons.FRUSTUM, label, BBSSettings.editorFreeViewShape.get().equals(shape), () -> BBSSettings.editorFreeViewShape.set(shape));
    }

    private static void askSize(UIContext context)
    {
        UIPromptOverlayPanel prompt = new UIPromptOverlayPanel(UIKeys.VIDEO_SETTINGS_RESOLUTION, UIKeys.FILM_FREE_VIEW_SIZE_MESSAGE, (text) ->
        {
            Vector2i size = parse(text);

            if (size == null)
            {
                context.notifyError(UIKeys.FILM_FREE_VIEW_SIZE_MESSAGE);

                return;
            }

            BBSSettings.editorFreeViewWidth.set(size.x);
            BBSSettings.editorFreeViewHeight.set(size.y);
            BBSSettings.editorFreeViewShape.set(CUSTOM);
        });

        prompt.text.setText(BBSSettings.editorFreeViewWidth.get() + " x " + BBSSettings.editorFreeViewHeight.get());
        UIOverlay.addOverlay(context, prompt);
    }
}
