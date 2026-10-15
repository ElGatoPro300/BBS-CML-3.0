package mchorse.bbs_mod.modifiers.ui.interaction;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * Orchestrates film Add-binding: category cards → Channels focus + ephemeral
 * category → track pick → restore dock tab and category.
 */
public final class ModifierReplayBindingPickSession implements ModifierReplayBindingPickLauncher
{
    private final ModifierReplayBindingPickHost host;
    private Snapshot snapshot;

    public ModifierReplayBindingPickSession(ModifierReplayBindingPickHost host)
    {
        this.host = Objects.requireNonNull(host, "host");
    }

    @Override
    public void launch(
        Modifier modifier,
        Consumer<ModifierReplayBinding> afterBound,
        Runnable beforeBind
    )
    {
        if (modifier == null)
        {
            return;
        }

        UIContext context = this.host.uiContext();

        if (context == null)
        {
            return;
        }

        ModifierTrackPickInteraction pick = this.host.getTrackPickInteraction();

        if (pick == null)
        {
            return;
        }

        if (pick.isActive())
        {
            pick.cancel();
        }

        UIModifierReplayBindingPickWizard wizard = new UIModifierReplayBindingPickWizard(
            (category) -> this.enterPick(modifier, category, afterBound, beforeBind)
        );

        UIOverlay.addOverlay(context, wizard, 360, 220);
    }

    private void enterPick(
        Modifier modifier,
        UIReplaysEditor.ReplayCategory category,
        Consumer<ModifierReplayBinding> afterBound,
        Runnable beforeBind
    )
    {
        if (modifier == null || category == null)
        {
            return;
        }

        ModifierTrackPickInteraction pick = this.host.getTrackPickInteraction();

        if (pick == null)
        {
            return;
        }

        this.snapshot = new Snapshot(
            this.host.resolveActiveTimelineTabId(),
            this.host.getReplayCategory()
        );

        this.host.activateTimelineTab(ModifierReplayBindingPickHost.TAB_CHANNELS);
        this.host.setReplayCategory(category);

        pick.begin(modifier, afterBound, beforeBind, this::restore);
    }

    private void restore()
    {
        Snapshot snap = this.snapshot;

        this.snapshot = null;

        if (snap == null)
        {
            return;
        }

        if (snap.category != null)
        {
            this.host.setReplayCategory(snap.category);
        }

        String tab = snap.activeTabId == null || snap.activeTabId.isEmpty()
            ? ModifierReplayBindingPickHost.TAB_MODIFIERS
            : snap.activeTabId;

        this.host.activateTimelineTab(tab);
    }

    private static final class Snapshot
    {
        private final String activeTabId;
        private final UIReplaysEditor.ReplayCategory category;

        private Snapshot(String activeTabId, UIReplaysEditor.ReplayCategory category)
        {
            this.activeTabId = activeTabId;
            this.category = category;
        }
    }
}
