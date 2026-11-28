package mchorse.bbs_mod.ui.framework.elements.buttons;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Shared Surface-themed background and border renderer for interactive button controls
 * ({@link UIButton}, {@link UICirculate}, {@link UIDropdown}, {@link UIToggle}).
 */
public final class UISurfaceControl
{
    private UISurfaceControl()
    {}

    /**
     * Render a dark CML Surface button with a subtle theme wash and a 1px outline
     * that brightens toward the accent color on hover.
     */
    public static void renderButton(
        UIContext context,
        Area area,
        int leftAccent,
        int rightAccent,
        float hover,
        boolean hasRightNeighbor,
        boolean custom
    )
    {
        boolean blur = BBSSettings.isSurfaceBlur();
        int baseBg = blur ? 0x38000000 : BBSSettings.surfaceLight();
        float idleAlphaLeft = custom ? 0.22F : 0.12F;
        float idleAlphaRight = custom ? 0.18F : 0.07F;
        float hoverBoost = custom ? 0.26F : 0.24F;

        int washLeft = Colors.setA(leftAccent, idleAlphaLeft + hoverBoost * hover);
        int washRight = Colors.setA(rightAccent, idleAlphaRight + hoverBoost * 0.75F * hover);

        area.render(context.batcher, baseBg);
        context.batcher.gradientHBox(area.x, area.y, area.ex(), area.ey(), washLeft, washRight);

        int baseOutline = blur ? 0x2cffffff : BBSSettings.outlineFor(BBSSettings.surfaceLight());
        int accentOutline = Colors.A100 | leftAccent;
        int outline = Colors.interpolate(baseOutline, accentOutline, (custom ? 0.35F : 0.15F) + 0.65F * hover);

        renderOutline(context, area, outline, baseOutline, hasRightNeighbor);
    }

    /**
     * Render a toggle track styled with the same CML Surface base and outline,
     * filling with a translucent theme gradient when switched on.
     */
    public static void renderToggleTrack(UIContext context, int x1, int y1, int x2, int y2, float slide, float hover)
    {
        boolean blur = BBSSettings.isSurfaceBlur();
        int baseBg = blur ? 0x42000000 : BBSSettings.surfaceRecessed();

        context.batcher.box(x1, y1, x2, y2, baseBg);

        if (slide > 0.01F)
        {
            int c1 = BBSSettings.primaryColor.get();
            int c2 = BBSSettings.secondaryColor.get();
            float alpha = slide * (0.48F - 0.10F * hover);

            context.batcher.gradientHBox(x1, y1, x2, y2, Colors.setA(c1, alpha), Colors.setA(c2, alpha));
        }

        int offOutline = blur ? 0x2cffffff : BBSSettings.outlineFor(BBSSettings.surfaceRecessed());
        int onOutline = Colors.A100 | BBSSettings.primaryColor.get();
        int outline = Colors.interpolate(offOutline, onOutline, Math.min(1F, slide * 0.75F + hover * 0.25F));

        context.batcher.outline(x1, y1, x2, y2, outline);
    }

    /**
     * Render a live-themed active background and softened accent outline for toggled icon buttons.
     */
    public static void renderActiveIconBackground(UIContext context, Area area, float hover)
    {
        boolean blur = BBSSettings.isSurfaceBlur();
        int primary = BBSSettings.primaryColor.get();
        int secondary = BBSSettings.secondaryColor.get();
        float leftAlpha = 0.34F + 0.12F * hover;
        float rightAlpha = 0.20F + 0.10F * hover;

        context.batcher.gradientHBox(area.x, area.y, area.ex(), area.ey(),
            Colors.setA(primary, leftAlpha), Colors.setA(secondary, rightAlpha));

        int baseOutline = blur ? 0x2cffffff : BBSSettings.outlineFor(BBSSettings.surfaceLight());
        int accentOutline = Colors.A100 | primary;
        int outline = Colors.interpolate(baseOutline, accentOutline, 0.35F + 0.25F * hover);

        context.batcher.outline(area.x, area.y, area.ex(), area.ey(), outline);
    }

    /**
     * Render a recessed CML Surface input box matching the Settings search field.
     */
    public static void renderInput(UIContext context, Area area, boolean focused, boolean hover)
    {
        renderInput(context, area.x, area.y, area.ex(), area.ey(), focused, hover, true);
    }

    /**
     * Render a recessed CML Surface input box with an optional 1px outline.
     */
    public static void renderInput(UIContext context, int x1, int y1, int x2, int y2, boolean focused, boolean hover, boolean border)
    {
        int surface = BBSSettings.isSurfaceBlur() ? 0x2e000000 : BBSSettings.surfaceRecessed();

        context.batcher.box(x1, y1, x2, y2, surface);

        if (!border)
        {
            return;
        }

        int baseOutline = BBSSettings.outlineFor(surface);
        int accentOutline = BBSSettings.primaryColor(Colors.A100);
        int outline = focused
            ? accentOutline
            : (hover ? Colors.interpolate(baseOutline, accentOutline, 0.45F) : baseOutline);

        context.batcher.outline(x1, y1, x2, y2, outline);
    }

    private static void renderOutline(UIContext context, Area area, int outline, int divider, boolean hasRightNeighbor)
    {
        int x1 = area.x;
        int y1 = area.y;
        int x2 = area.ex();
        int y2 = area.ey();

        context.batcher.box(x1, y1, x2, y1 + 1, outline);
        context.batcher.box(x1, y2 - 1, x2, y2, outline);
        context.batcher.box(x1, y1 + 1, x1 + 1, y2 - 1, outline);

        if (hasRightNeighbor)
        {
            context.batcher.box(x2 - 1, y1 + 1, x2, y2 - 1, divider);
        }
        else
        {
            context.batcher.box(x2 - 1, y1 + 1, x2, y2 - 1, outline);
        }
    }
}
