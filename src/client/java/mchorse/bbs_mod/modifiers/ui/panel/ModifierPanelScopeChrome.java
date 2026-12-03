package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.adapter.FormCapabilitiesBuilder;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierReplayCompanionWeights;
import mchorse.bbs_mod.modifiers.keyframes.ModifierScopeWeights;
import mchorse.bbs_mod.modifiers.model.FormCapabilities;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierBindingChrome;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierFormPropertyCandidates;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierReplayBindingFromFormValue;
import mchorse.bbs_mod.modifiers.ui.timeline.ModifierCompanionFoldPolicy;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.List;

/**
 * Manages scope cycling/keying, form support notices, component mask binding,
 * and replay/property binding picking for {@link UIModifierPanel}.
 */
final class ModifierPanelScopeChrome
{
    /** Prefix of the entity channels in the list of the form value picker. */
    private static final String ENTITY_PREFIX = "entity/";

    private final UIModifierPanel panel;

    ModifierPanelScopeChrome(UIModifierPanel panel)
    {
        this.panel = panel;
    }

    /**
     * The scope the chrome shows. On a keyed host (a film or a state) the scope of a type that keys it is the one chosen at
     * the parent key that holds at the playhead, so each parent key shows its own.
     */
    ModifierScope displayedScope()
    {
        ModifierScope stored = this.panel.modifier.targetFilter.getScope();

        if (this.panel.animatableSink == null
            || this.panel.animatableSink.getMaps() == null
            || this.panel.animatableSink.getKeyContext() == ModifierKeyframeContext.FORM_DEFAULTS
            || (stored != ModifierScope.FORM && stored != ModifierScope.LIMB))
        {
            return stored;
        }

        IModifierType type = ModifierRegistry.INSTANCE.get(this.panel.modifier.getType());

        if (type == null || !type.supportsKeyedScopeWeights())
        {
            return stored;
        }

        ModifierKeyframeContext context = this.panel.animatableSink.getKeyContext();
        ModifierKeyframeMaps maps = this.panel.animatableSink.getMaps();
        String id = this.panel.modifier.instanceId.get();
        ModifierKeyframeBank bank = maps.getActiveBank(id);
        float tick = scopeKeyTick(maps, id, bank, this.panel.animatableSink.getTick());

        if (Float.isNaN(tick))
        {
            return stored;
        }

        float epsilon = ModifierScopeWeights.applyEpsilon();
        boolean form = ModifierScopeWeights.resolveForm(context, maps, id, tick, this.panel.modifier.targetFilter) > epsilon;
        boolean limb = ModifierScopeWeights.resolveLimb(context, maps, id, tick, this.panel.modifier.targetFilter) > epsilon;

        if (limb != form)
        {
            return limb ? ModifierScope.LIMB : ModifierScope.FORM;
        }

        return stored;
    }

    private static float scopeKeyTick(ModifierKeyframeMaps maps, String id, ModifierKeyframeBank bank, float tick)
    {
        float best = Float.NaN;
        float first = Float.NaN;

        for (String path : new String[] {ModifierKeyframePaths.scopeFormPath(id, bank), ModifierKeyframePaths.scopeLimbPath(id, bank)})
        {
            KeyframeChannel<?> channel = maps.get(path);

            if (channel == null)
            {
                continue;
            }

            for (Object object : channel.getKeyframes())
            {
                float keyTick = ((Keyframe<?>) object).getTick();

                if (Float.isNaN(first) || keyTick < first)
                {
                    first = keyTick;
                }

                if (keyTick <= tick + 0.001F && (Float.isNaN(best) || keyTick > best))
                {
                    best = keyTick;
                }
            }
        }

        return Float.isNaN(best) ? first : best;
    }

    boolean showsIncludeBodyParts()
    {
        if (this.panel.modifier == null || this.displayedScope() != ModifierScope.FORM)
        {
            return false;
        }

        IModifierType type = ModifierRegistry.INSTANCE.get(this.panel.modifier.getType());

        return type != null && type.supportsIncludeBodyParts();
    }

    void cycleScope()
    {
        if (this.panel.modifier == null)
        {
            return;
        }

        /* Clip workspace forces CLIP — never cycle into Form/Limb/Replay. */
        if (this.panel.modifier.targetFilter.getScope() == ModifierScope.CLIP)
        {
            return;
        }

        IModifierType type = ModifierRegistry.INSTANCE.get(this.panel.modifier.getType());
        List<ModifierScope> supported = type == null
            ? List.of(ModifierScope.FORM, ModifierScope.LIMB)
            : type.getSupportedScopes();

        if (supported == null || supported.isEmpty())
        {
            return;
        }

        ModifierScope current = this.displayedScope();
        int index = supported.indexOf(current);

        if (index < 0)
        {
            index = 0;
        }

        ModifierScope next = supported.get((index + 1) % supported.size());

        this.applyScope(next);
        this.panel.limbChrome.setLimbPrefix("");
        this.refreshScopeChrome();
    }

    private void applyScope(ModifierScope next)
    {
        if (this.panel.modifier == null || next == null)
        {
            return;
        }

        if (this.panel.markUndoUnmergeable != null)
        {
            this.panel.markUndoUnmergeable.run();
        }

        this.panel.modifier.targetFilter.scope.set(next.id);
        ModifierCompanionFoldPolicy.applyForScope(this.panel.modifier.instanceId.get(), next);

        if (this.panel.animatableSink == null)
        {
            return;
        }

        this.panel.animatableSink.beginEdit();

        try
        {
            float form = next == ModifierScope.FORM ? 1F : 0F;
            float limb = next == ModifierScope.LIMB ? 1F : 0F;
            float replay = next == ModifierScope.REPLAY ? 1F : 0F;

            this.panel.animatableSink.writeFloat("scope/" + ModifierKeyframePaths.SCOPE_FORM, form);
            this.panel.animatableSink.writeFloat("scope/" + ModifierKeyframePaths.SCOPE_LIMB, limb);
            this.panel.animatableSink.writeFloat("scope/" + ModifierKeyframePaths.SCOPE_REPLAY, replay);
        }
        finally
        {
            this.panel.animatableSink.endEdit();
        }
    }

    void beginAddBinding()
    {
        if (this.panel.modifier == null)
        {
            return;
        }

        ModifierScope scope = this.panel.modifier.targetFilter.getScope();

        if (!ModifierBindingChrome.shown(this.panel.modifier))
        {
            return;
        }

        if (this.panel.trackPickInteraction != null)
        {
            this.panel.trackPickInteraction.bindForm(
                this.panel.ownerRoot != null ? this.panel.ownerRoot : this.panel.form,
                this.panel.ownerPath
            );
        }

        if (this.panel.bindingPickLauncher != null)
        {
            this.panel.bindingPickLauncher.launch(
                this.panel.modifier,
                this::onBindingAdded,
                this.panel.markUndoUnmergeable
            );

            return;
        }

        if (scope == ModifierScope.CLIP)
        {
            return;
        }

        if (this.panel.trackPickInteraction != null)
        {
            this.panel.trackPickInteraction.begin(
                this.panel.modifier,
                this::onBindingAdded,
                this.panel.markUndoUnmergeable,
                null
            );
            this.refreshScopeChrome();

            return;
        }

        this.openFormValuePicker();
    }

    private void onBindingAdded(ModifierReplayBinding binding)
    {
        this.seedNewBindingWeights(binding);
        this.refreshScopeChrome();
    }

    private void seedNewBindingWeights(ModifierReplayBinding binding)
    {
        if (binding == null || this.panel.animatableSink == null)
        {
            return;
        }

        List<String> params = ModifierReplayCompanionWeights.relativeWeightParams(binding);

        if (params.isEmpty())
        {
            return;
        }

        this.panel.animatableSink.beginEdit();

        try
        {
            for (String param : params)
            {
                this.panel.animatableSink.writeFloat(
                    param, ModifierReplayCompanionWeights.EMPTY_CHANNEL_FALLBACK
                );
            }
        }
        finally
        {
            this.panel.animatableSink.endEdit();
        }
    }

    private void openFormValuePicker()
    {
        if (this.panel.form == null || this.panel.modifier == null)
        {
            return;
        }

        UIContext context = this.panel.getContext();

        if (context == null)
        {
            return;
        }

        List<String> paths = ModifierFormPropertyCandidates.collect(this.panel.form);
        IModifierType type = ModifierRegistry.INSTANCE.get(this.panel.modifier.getType());

        if (type != null)
        {
            for (String channel : type.getEntityChannelCandidates())
            {
                paths.add(ENTITY_PREFIX + channel);
            }
        }

        if (paths.isEmpty())
        {
            context.notifyError(UIKeys.FORMS_EDITORS_MODIFIERS_VALUE_PICK_EMPTY);

            return;
        }

        UIListOverlayPanel overlay = new UIListOverlayPanel(
            UIKeys.FORMS_EDITORS_MODIFIERS_VALUE_PICK_TITLE,
            this::acceptFormValuePath
        );

        overlay.addValues(paths);
        UIOverlay.addOverlay(context, overlay, 240, 0.5F);
    }

    private void acceptFormValuePath(String path)
    {
        if (this.panel.modifier == null || path == null || path.isEmpty())
        {
            return;
        }

        ModifierReplayBinding binding = path.startsWith(ENTITY_PREFIX)
            ? ModifierReplayBindingFromFormValue.createEntityChannel(path.substring(ENTITY_PREFIX.length()))
            : ModifierReplayBindingFromFormValue.create(this.panel.form, path);

        if (binding == null)
        {
            return;
        }

        if (this.panel.markUndoUnmergeable != null)
        {
            this.panel.markUndoUnmergeable.run();
        }

        this.panel.modifier.replayBindings.addBinding(binding);
        this.onBindingAdded(binding);
    }

    void refreshScopeChrome()
    {
        if (this.panel.modifier == null)
        {
            return;
        }

        ModifierScope scope = this.displayedScope();
        boolean channelOverlay = scope.isChannelOverlay();
        boolean wantLimb = scope == ModifierScope.LIMB;

        this.panel.scopeButton.label = this.scopeLabel(scope);

        if (!wantLimb)
        {
            this.panel.limbChrome.setLimbPrefix("");
            this.panel.bones.clear();
            this.panel.bones.clearNavChrome();
        }

        this.remountFilterChrome(wantLimb, channelOverlay);

        if (channelOverlay)
        {
            this.panel.componentMask.setVisible(false);
        }
        else
        {
            this.panel.componentMask.setVisible(true);
            this.refreshComponentMask(scope == ModifierScope.LIMB ? ModifierScope.LIMB : ModifierScope.FORM);
        }

        if (wantLimb)
        {
            this.panel.limbChrome.fillBoneTree();
        }

        this.syncFormNotice();
        this.panel.relayoutInspector();
    }

    private IKey formNoticeKey()
    {
        boolean nested = this.panel.ownerRoot != null && !this.panel.ownerPath.isEmpty();

        if (this.panel.modifier == null || this.panel.form == null || nested)
        {
            return null;
        }

        IModifierType type = ModifierRegistry.INSTANCE.get(this.panel.modifier.getType());
        ModifierScope scope = this.displayedScope();

        if (type == null)
        {
            return null;
        }

        if (scope == ModifierScope.FORM)
        {
            FormCapabilities capabilities = FormCapabilitiesBuilder.from(this.panel.form);

            if (type.evaluateFormSupport(capabilities).isOk())
            {
                return null;
            }

            if (!capabilities.hasBodyParts)
            {
                return UIKeys.FORMS_EDITORS_MODIFIERS_NOTICE_FORM_NO_PARTS;
            }

            return type.reachesBodyPartsInFormScope(this.panel.modifier)
                ? UIKeys.FORMS_EDITORS_MODIFIERS_NOTICE_FORM_REACHES_PARTS
                : UIKeys.FORMS_EDITORS_MODIFIERS_NOTICE_FORM_WITH_PARTS;
        }

        if (scope == ModifierScope.LIMB && type.needsLimbsInLimbScope())
        {
            FormCapabilities capabilities = FormCapabilitiesBuilder.from(this.panel.form);

            if (!capabilities.hasBoneRig && !capabilities.hasBodyParts)
            {
                return UIKeys.FORMS_EDITORS_MODIFIERS_NOTICE_LIMB_SCOPE_NO_LIMBS;
            }
        }

        Form picked = scope == ModifierScope.LIMB ? this.panel.selectedLimbForm() : null;

        if (picked != null && !type.evaluateFormSupport(FormCapabilitiesBuilder.from(picked)).isOk())
        {
            return UIKeys.FORMS_EDITORS_MODIFIERS_NOTICE_LIMB_FORM;
        }

        return null;
    }

    void syncFormNotice()
    {
        IKey key = this.formNoticeKey();

        if (key == null)
        {
            this.panel.formNotice.removeFromParent();

            return;
        }

        this.panel.formNotice.text(key);

        if (this.panel.formNotice.getParent() != this.panel)
        {
            this.panel.prepend(this.panel.formNotice);
        }
    }

    private void refreshComponentMask(ModifierScope scope)
    {
        IModifierType type = ModifierRegistry.INSTANCE.get(this.panel.modifier.getType());
        List<String> options = type == null ? List.of() : type.getComponentMaskOptions(scope);
        List<String> defaults = type == null ? List.of() : type.getDefaultComponentMask();

        if (options.isEmpty())
        {
            this.panel.componentMask.clearMask();
            this.panel.componentMask.removeFromParent();
        }
        else
        {
            if (this.panel.componentMask.getParent() != this.panel && this.panel.scopeRow != null && this.panel.scopeRow.getParent() == this.panel)
            {
                this.panel.addAfter(this.panel.scopeRow, this.panel.componentMask);
            }

            this.panel.componentMask.setVisible(true);
            this.panel.componentMask.bind(this.panel.modifier, options, defaults, this.panel.animatableSink);
        }
    }

    IKey scopeLabel(ModifierScope scope)
    {
        if (scope == ModifierScope.CLIP)
        {
            return UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_CLIP;
        }

        if (scope == ModifierScope.REPLAY)
        {
            return this.panel.animatableSink != null
                ? UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_REPLAY
                : UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_PROPERTIES;
        }

        if (scope == ModifierScope.LIMB)
        {
            return this.panel.limbScopeLabel();
        }

        return UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_FORM;
    }

    void remountFilterChrome(boolean wantLimb, boolean channelOverlay)
    {
        UIModifierPanel p = this.panel;

        p.componentMask.removeFromParent();
        p.addReplayBinding.removeFromParent();
        p.replayBindings.removeFromParent();
        p.includeBodyParts.removeFromParent();

        for (UIElement element : p.typeControlElements)
        {
            element.removeFromParent();
        }

        p.limbChrome.removeLimbChrome();

        if (!p.usesTargetChrome())
        {
            for (UIElement element : p.typeControlElements)
            {
                if (p.showsTypeControl(element))
                {
                    p.add(element);
                }
            }

            return;
        }

        UIElement anchor = p.envelopeRow != null && p.envelopeRow.getParent() == p ? p.envelopeRow : p.enabled;

        if (anchor.getParent() != p)
        {
            return;
        }

        boolean clipScope = p.modifier != null
            && p.modifier.targetFilter.getScope() == ModifierScope.CLIP;
        UIElement after = anchor;

        if (clipScope)
        {
            if (p.scopeRow != null)
            {
                p.scopeRow.removeFromParent();
            }
        }
        else if (p.scopeRow != null)
        {
            if (p.scopeRow.getParent() != p)
            {
                p.addAfter(anchor, p.scopeRow);
            }

            p.scopeRow.setVisible(true);
            after = p.scopeRow;

            if (this.showsIncludeBodyParts())
            {
                p.includeBodyParts.setValue(p.modifier.targetFilter.includeBodyParts.get());
                p.addAfter(after, p.includeBodyParts);
                after = p.includeBodyParts;
            }
        }
        else
        {
            return;
        }

        if (!channelOverlay)
        {
            p.addAfter(after, p.componentMask);
            after = p.componentMask;
        }

        if (ModifierBindingChrome.shown(p.modifier))
        {
            boolean canAddBinding = p.bindingPickLauncher != null
                || p.trackPickInteraction != null
                || (!clipScope && p.form != null);

            if (canAddBinding)
            {
                p.addAfter(after, p.addReplayBinding);
                p.addReplayBinding.setVisible(true);
                p.addReplayBinding.setEnabled(true);
                p.addReplayBinding.label = clipScope
                    ? UIKeys.FORMS_EDITORS_MODIFIERS_CLIP_PICK
                    : (p.bindingPickLauncher != null || p.trackPickInteraction != null
                        ? UIKeys.FORMS_EDITORS_MODIFIERS_TRACK_PICK
                        : UIKeys.FORMS_EDITORS_MODIFIERS_VALUE_PICK);
                after = p.addReplayBinding;
            }
            else
            {
                p.addReplayBinding.setVisible(false);
            }

            p.replayBindings.bind(
                p.modifier, p.form, p.animatableSink, p.commonChromeOnly
            );
            p.addAfter(after, p.replayBindings);
            after = p.replayBindings;
        }
        else
        {
            p.addReplayBinding.setVisible(false);
            p.replayBindings.clearBindings();
        }

        if (!p.commonChromeOnly)
        {
            for (UIElement element : p.typeControlElements)
            {
                if (!p.showsTypeControl(element))
                {
                    continue;
                }

                element.setVisible(true);
                p.addAfter(after, element);
                after = element;
            }
        }
        else
        {
            for (UIElement element : p.typeControlElements)
            {
                element.setVisible(false);
            }
        }

        if (wantLimb)
        {
            p.addAfter(after, p.limbSection);
            p.limbSection.setVisible(true);
            p.limbChrome.mountLimbWeightRow();
            p.onLimbTreeMounted();
        }
    }
}
