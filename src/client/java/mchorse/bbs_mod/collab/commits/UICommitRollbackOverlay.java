package mchorse.bbs_mod.collab.commits;

import mchorse.bbs_mod.collab.ui.UICollabChrome;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIWindowOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.List;

/**
 * CML 3.0 multi-choice confirmation window for commit rollbacks, resets, and squashes.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public class UICommitRollbackOverlay extends UIWindowOverlayPanel
{
    private static final int PADDING = 10;
    private static final int BUTTON_H = 22;
    private static final int BUTTON_GAP = 5;

    public static final class Choice
    {
        public final IKey label;
        public final Runnable action;

        public Choice(IKey label, Runnable action)
        {
            this.label = label;
            this.action = action;
        }
    }

    private final List<Choice> choices = new ArrayList<>();
    private final UIElement messageCard;
    private final UIText message;

    public UICommitRollbackOverlay(IKey title, IKey message)
    {
        super(title);

        this.resizable(300, 170);

        this.messageCard = new UIElement();
        this.message = new UIText(message).color(Colors.LIGHTER_GRAY, true);
        this.message.relative(this.messageCard).xy(8, 8).w(1F, -16);
        this.messageCard.add(this.message);

        this.content.add(this.messageCard);
    }

    public UICommitRollbackOverlay choice(IKey label, Runnable action)
    {
        this.choices.add(new Choice(label, action));

        return this;
    }

    public UICommitRollbackOverlay build()
    {
        UIElement block = new UIElement();
        int buttonsH = this.choices.isEmpty() ? 0 : this.choices.size() * (BUTTON_H + BUTTON_GAP) - BUTTON_GAP;

        block.relative(this.content).x(PADDING).y(1F, -(PADDING + buttonsH)).w(1F, -PADDING * 2).h(buttonsH);

        for (int i = 0; i < this.choices.size(); i++)
        {
            final Choice choice = this.choices.get(i);
            UIButton button = new UIButton(choice.label, (b) -> this.pick(choice));

            button.relative(block).x(0).y(i * (BUTTON_H + BUTTON_GAP)).w(1F).h(BUTTON_H);
            block.add(button);
        }

        this.messageCard.relative(this.content).xy(PADDING, PADDING).w(1F, -PADDING * 2).h(1F, -(PADDING * 2 + buttonsH + 8));
        this.content.add(block);

        return this;
    }

    @Override
    protected void renderBackground(UIContext context)
    {
        super.renderBackground(context);
        UICollabChrome.renderPane(context, this.messageCard.area);
    }

    private void pick(Choice choice)
    {
        this.close();

        if (choice != null && choice.action != null)
        {
            choice.action.run();
        }
    }
}
