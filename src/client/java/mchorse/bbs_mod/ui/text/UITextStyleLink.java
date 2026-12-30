package mchorse.bbs_mod.ui.text;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.text.style.TextStyle;
import mchorse.bbs_mod.text.style.TextStyleFields;
import mchorse.bbs_mod.text.style.TextStyleLibrary;
import mchorse.bbs_mod.text.style.TextStyleLink;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIStringOverlayPanel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Picks the saved style of a text. While a text has one, editing its look edits the style, and so every text that has it. */
public final class UITextStyleLink extends UISection
{
    private final Supplier<TextStyleLink> link;
    private final Consumer<String> setter;
    private final Runnable refill;
    private final UIButton pick;
    private final UIButton unlink;
    private String shown;

    /** @param refill shows the values of the text again after another style changed them */
    public UITextStyleLink(Supplier<TextStyleLink> link, Consumer<String> setter, Runnable refill)
    {
        super(UIKeys.TEXT_STYLE.get("group.saved"));

        this.link = link;
        this.setter = setter;
        this.refill = refill;
        this.pick = new UIButton(UIKeys.GENERAL_NONE, (b) -> this.openStyles());
        this.pick.tooltip(UIKeys.TEXT_STYLE.get("saved_hint"));
        this.pick.context((menu) ->
        {
            String name = this.link.get().name.get();

            if (styles().get(name) != null)
            {
                menu.action(Icons.REMOVE, UIKeys.TEXT_STYLE.get("saved_remove"), () -> this.openRemove(name));
            }
        });
        this.unlink = new UIButton(UIKeys.TEXT_STYLE.get("saved_unlink"), (b) -> this.setter.accept(""));

        UIButton save = new UIButton(UIKeys.TEXT_STYLE.get("saved_new"), (b) -> this.openNew());

        this.addFields(this.pick, UI.row(save, this.unlink));
    }

    private static TextStyleLibrary styles()
    {
        return BBSMod.getTextStyles();
    }

    private void openStyles()
    {
        UIStringOverlayPanel panel = new UIStringOverlayPanel(UIKeys.TEXT_STYLE.get("group.saved"), styles().getNames(), this.setter);

        UIOverlay.addOverlay(this.getContext(), panel.set(this.link.get().name.get()));
    }

    private void openNew()
    {
        UIOverlay.addOverlay(this.getContext(), new UIPromptOverlayPanel(UIKeys.TEXT_STYLE.get("saved_new"), UIKeys.TEXT_STYLE.get("saved_name"), (text) ->
        {
            String name = text.trim();

            if (name.isEmpty())
            {
                return;
            }

            if (styles().get(name) == null)
            {
                this.save(name);

                return;
            }

            UIOverlay.addOverlay(this.getContext(), new UIConfirmOverlayPanel(UIKeys.TEXT_STYLE.get("saved_new"), UIKeys.TEXT_STYLE.get("saved_replace"), (confirmed) ->
            {
                if (confirmed)
                {
                    this.save(name);
                }
            }));
        }));
    }

    private void save(String name)
    {
        TextStyle base = new TextStyle().set(TextStyleFields.STROKE_ROUND, true);

        styles().put(name, this.link.get().capture(base));
        this.setter.accept(name);
    }

    private void openRemove(String name)
    {
        UIOverlay.addOverlay(this.getContext(), new UIConfirmOverlayPanel(UIKeys.TEXT_STYLE.get("saved_remove"), UIKeys.TEXT_STYLE.get("saved_remove_message"), (confirmed) ->
        {
            if (confirmed)
            {
                styles().remove(name);
                this.setter.accept("");
            }
        }));
    }

    @Override
    public void render(UIContext context)
    {
        TextStyleLink link = this.link.get();
        String name = link.name.get();

        link.publish(styles());

        if (!name.equals(this.shown))
        {
            boolean first = this.shown == null;

            this.shown = name;
            this.pick.label = name.isEmpty() ? UIKeys.GENERAL_NONE : IKey.constant(name);
            this.unlink.setEnabled(!name.isEmpty());

            if (!first || link.isLinked(styles()))
            {
                this.refill.run();
            }
        }

        super.render(context);
    }
}
