package mchorse.bbs_mod.modifiers.overlay;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierScopeWeights;
import mchorse.bbs_mod.modifiers.keyframes.ModifierTargetWeights;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.utils.keyframes.texture.TextureLayer;

import java.util.ArrayList;
import java.util.List;

/**
 * What a Texture Overlay does in the property pass: each of its tracks that has an image at the tick lays it over the texture it
 * names, when the form of that texture is in scope, as opaque as the scope weight times the intensity says. The layers are mixed
 * when the texture is read. Modifiers run in stack order and a later one lays over an earlier one.
 */
public final class OverlayTextureApplier
{
    private OverlayTextureApplier()
    {
    }

    /** @param form the owner of the stack the modifier is in */
    public static void apply(OverlayTextureModifier overlay, Form form, ModifierEnv env)
    {
        ModifierKeyframeMaps maps = env.maps();
        ModifierKeyframeContext context = env.keyContext();

        /* The tracks are keys of the host: without them (the form editor, a live entity) there is nothing to lay */
        if (form == null || maps == null || context == ModifierKeyframeContext.FORM_DEFAULTS)
        {
            return;
        }

        float tick = env.tick();
        String instanceId = overlay.instanceId.get();

        if (overlay.isMuted() || !ModifierParamResolver.resolveBooleanHost(context, maps, instanceId, "enabled", tick, overlay.enabled.get()))
        {
            return;
        }

        float envelope = Math.min(1F, ModifierParamResolver.resolveFloatHost(context, maps, instanceId, "envelope", tick, overlay.envelope.get()))
            * form.modifierPlayback.getBlend();

        if (envelope <= 0F)
        {
            return;
        }

        ModifierKeyframeBank bank = maps.getActiveBank(instanceId);
        ValueLink.Layer layer = context == ModifierKeyframeContext.ANIMATION_STATE ? ValueLink.Layer.STATE : ValueLink.Layer.REPLAY;
        float formStrength = ModifierScopeWeights.resolveForm(context, maps, instanceId, tick, overlay.targetFilter);
        float limbStrength = ModifierScopeWeights.resolveLimb(context, maps, instanceId, tick, overlay.targetFilter);
        boolean useBelow = !ModifierParamResolver.resolveBooleanHost(context, maps, instanceId, "hide_below", tick, overlay.hideBelow.get());
        List<String> paths = trackPaths(maps, instanceId, bank);
        OverlayTextureModifier.TrackReader reader = overlay.reader(context, maps, tick, form, paths);

        for (String path : paths)
        {
            OverlayTextureTracks.Target target = OverlayTextureTracks.parse(ModifierKeyframePaths.extractTextureTrackTarget(path));

            if (target == null)
            {
                continue;
            }

            float weight = formStrength;

            if (limbStrength > ModifierScopeWeights.applyEpsilon())
            {
                weight += limbStrength * ModifierTargetWeights.resolve(context, maps, instanceId, target.formId(), tick, overlay.targetFilter.targets.get());
            }

            int opacity = TextureLayer.opacityOf(Math.min(1F, weight) * envelope);

            if (opacity == 0)
            {
                continue;
            }

            Form node = OverlayTextureTracks.formAt(form, target.chain());
            TextureLayer laid = node == null ? null : reader.read(path, node, opacity, useBelow);
            ValueLink value = laid == null ? null : OverlayTextureTracks.valueOf(node, target.material());

            if (value != null)
            {
                value.putLayer(layer, overlay, laid);
            }
        }
    }

    private static List<String> trackPaths(ModifierKeyframeMaps maps, String instanceId, ModifierKeyframeBank bank)
    {
        String prefix = ModifierKeyframePaths.bankPrefix(instanceId, bank);
        List<String> paths = new ArrayList<>();

        maps.forEachPath((path) ->
        {
            if (path.startsWith(prefix) && ModifierKeyframePaths.isTextureTrackPath(path))
            {
                paths.add(path);
            }
        });

        return paths;
    }
}
