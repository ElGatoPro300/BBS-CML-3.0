package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.renderers.mob.MobFeatureModels;
import mchorse.bbs_mod.forms.renderers.mob.MobSkeleton;

import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.model.EntityModel;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Keeps baked feature skeletons with the renderer that owns their models. */
@Mixin(FeatureRenderer.class)
public abstract class FeatureRendererMixin implements MobFeatureModels
{
    @Unique
    private List<Field> bbs$modelFields;
    @Unique
    private final Map<EntityModel<?>, MobSkeleton> bbs$models = new IdentityHashMap<>();

    @Override
    public List<MobSkeleton> bbs$getModels()
    {
        if (this.bbs$modelFields == null)
        {
            this.bbs$modelFields = new ArrayList<>();

            for (Class<?> type = this.getClass(); type != FeatureRenderer.class; type = type.getSuperclass())
            {
                for (Field field : type.getDeclaredFields())
                {
                    if (EntityModel.class.isAssignableFrom(field.getType()))
                    {
                        field.setAccessible(true);
                        this.bbs$modelFields.add(field);
                    }
                }
            }
        }

        List<MobSkeleton> models = new ArrayList<>();

        for (Field field : this.bbs$modelFields)
        {
            try
            {
                EntityModel<?> model = (EntityModel<?>) field.get(this);

                if (model != null)
                {
                    models.add(this.bbs$models.computeIfAbsent(model, MobSkeleton::new));
                }
            }
            catch (IllegalAccessException exception)
            {
                throw new IllegalStateException(exception);
            }
        }

        return models;
    }
}
