package mchorse.bbs_mod.cubic.animation.gecko.controllers;

import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.cubic.animation.gecko.config.GeckoAnimationsConfig;
import mchorse.bbs_mod.cubic.animation.gecko.config.GeckoLimbAnimationConfig;
import mchorse.bbs_mod.cubic.animation.gecko.model.GeckoAnimationContext;
import mchorse.bbs_mod.cubic.animation.gecko.model.GeckoStateBlend;
import mchorse.bbs_mod.cubic.animation.gecko.routes.GeckoLimbRole;
import mchorse.bbs_mod.cubic.animation.gecko.services.GeckoAnimationBlendService;
import mchorse.bbs_mod.cubic.animation.gecko.services.GeckoLimbService;
import mchorse.bbs_mod.cubic.animation.gecko.validation.GeckoAnimationValidator;
import mchorse.bbs_mod.forms.entities.IEntity;

import com.mojang.logging.LogUtils;

import org.slf4j.Logger;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;

/** Applies the Gecko module of an animator to a model once per frame. */
public class GeckoAnimationController
{
    private static final Logger LOGGER = LogUtils.getLogger();

    private final GeckoAnimationValidator validator = new GeckoAnimationValidator();
    private final GeckoLimbService limbs = new GeckoLimbService();
    private final Map<IEntity, GeckoStateBlend> blends = new WeakHashMap<>();
    private GeckoAnimationsConfig cachedSource;
    private GeckoAnimationsConfig cachedConfig;
    private IModel cachedModel;
    private List<String> cachedErrors = List.of();
    private String lastDecision;

    public static Set<String> knownBones(IModel model)
    {
        Set<String> bones = new HashSet<>(model.getAllGroupKeys());

        for (BOBJBone bone : model.getAllBOBJBones())
        {
            bones.add(bone.name);
        }

        return bones;
    }

    public boolean apply(IEntity entity, IModel model, GeckoAnimationsConfig source, GeckoAnimationContext context)
    {
        if (entity == null || model == null)
        {
            return false;
        }

        /* The config only changes when it is edited, so it is cleaned and checked once instead of every frame */
        if (this.cachedConfig == null || this.cachedModel != model || !source.equals(this.cachedSource))
        {
            this.cachedSource = new GeckoAnimationsConfig();
            this.cachedSource.copy(source);
            this.cachedConfig = this.validator.sanitize(source);
            this.cachedModel = model;
            this.cachedErrors = this.validator.validate(this.cachedConfig, knownBones(model));
        }

        GeckoAnimationsConfig config = this.cachedConfig;

        if (!config.isActive())
        {
            return false;
        }

        if (!this.cachedErrors.isEmpty())
        {
            this.log("Gecko animation skipped: " + String.join("; ", this.cachedErrors));

            return false;
        }

        GeckoStateBlend blend = this.blends.computeIfAbsent(entity, key -> new GeckoStateBlend());

        blend.blendTo(GeckoAnimationBlendService.resolveTargets(context), config.transitionSpeed);

        for (Map.Entry<String, GeckoLimbAnimationConfig> entry : config.limbs.entrySet())
        {
            RigBone bone = model.getBone(entry.getKey());

            if (bone != null)
            {
                this.limbs.apply(bone, model.isFacingFlipped(), GeckoLimbRole.resolve(entry.getKey()), entry.getValue(), context, blend.weights());
            }
        }

        this.log("Gecko animation applied: configuredLimbs=" + config.limbs.size());

        return true;
    }

    private void log(String decision)
    {
        if (!Objects.equals(this.lastDecision, decision))
        {
            this.lastDecision = decision;
            LOGGER.debug(decision);
        }
    }
}
