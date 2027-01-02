package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.UIDraggable;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * One dock panel holding the replay list on top and the replay properties below, with a divider
 * between them. The dock only sees this element; the two sections are laid out inside it.
 *
 * <p>The sections are the same instances the dock otherwise mounts on their own, so nothing about
 * them changes: {@link #release()} hands them back to be mounted separately again.
 */
public class UIReplayPanelsMerged extends UIElement
{
    /** Key of the persisted share of the height taken by the list. */
    public static final String SPLIT_KEY = "film.replays.merged";

    private static final float DEFAULT_RATIO = 0.55F;
    private static final int DIVIDER_HEIGHT = 4;
    private static final int MIN_SECTION_HEIGHT = 80;

    private final UIElement list;
    private final UIElement properties;
    private final UIDraggable divider;

    /** Share of the height taken by the list, as dragged; clamped to the room available when laid out. */
    private float ratio;

    public UIReplayPanelsMerged(UIElement list, UIElement properties)
    {
        this.list = list;
        this.properties = properties;
        this.ratio = MathUtils.clamp(BBSSettings.editorLayoutSettings.getSplitSize(SPLIT_KEY, DEFAULT_RATIO), 0.05F, 0.95F);

        this.divider = new UIDraggable((context) -> this.dragTo(context.mouseY));
        this.divider.hoverOnly().cursors(InputCodes.VRESIZE_CURSOR, InputCodes.VRESIZE_CURSOR);
        this.divider.dragEnd(this::saveRatio);
        this.divider.rendering(this::renderDivider);

        /* Sections first, divider last, so the divider wins the hit test where they touch */
        this.list.setVisible(true);
        this.properties.setVisible(true);
        this.add(this.list, this.properties, this.divider);
        this.layoutSections(this.ratio);
    }

    /**
     * Detaches both sections and clears the flex this panel gave them, so the dock can mount them
     * on their own again. This element must not be used afterwards.
     */
    public void release()
    {
        this.list.removeFromParent();
        this.properties.removeFromParent();
        this.list.resetFlex();
        this.properties.resetFlex();
        this.removeFromParent();
    }

    public float getRatio()
    {
        return this.ratio;
    }

    @Override
    protected void afterResizeApplied()
    {
        super.afterResizeApplied();

        /* The room is known only now; neither section may be squeezed out of reach */
        this.layoutSections(this.clamp(this.ratio));
    }

    private float clamp(float ratio)
    {
        int height = this.area.h;

        if (height <= 0)
        {
            return ratio;
        }

        float min = Math.min(0.5F, (MIN_SECTION_HEIGHT + DIVIDER_HEIGHT / 2F) / height);

        return MathUtils.clamp(ratio, min, 1F - min);
    }

    private void layoutSections(float ratio)
    {
        int half = DIVIDER_HEIGHT / 2;

        this.list.relative(this).x(0).y(0).w(1F).h(ratio, -half);
        this.divider.relative(this).x(0).y(ratio, -half).w(1F).h(DIVIDER_HEIGHT);
        this.properties.relative(this).x(0).y(ratio, half).w(1F).h(1F - ratio, -half);
    }

    private void dragTo(int mouseY)
    {
        if (this.area.h <= 0)
        {
            return;
        }

        float ratio = this.clamp((mouseY - this.area.y) / (float) this.area.h);

        if (ratio != this.ratio)
        {
            this.ratio = ratio;
            this.layoutSections(ratio);
            this.resize();
        }
    }

    private void saveRatio()
    {
        BBSSettings.editorLayoutSettings.setSplitSize(SPLIT_KEY, this.ratio);
    }

    private void renderDivider(UIContext context)
    {
        boolean active = this.divider.isDragging() || this.divider.area.isInside(context);

        context.batcher.box(this.divider.area.x, this.divider.area.y, this.divider.area.ex(), this.divider.area.ey(),
            Colors.setA(Colors.WHITE, active ? 0.3F : 0.1F));
    }
}
