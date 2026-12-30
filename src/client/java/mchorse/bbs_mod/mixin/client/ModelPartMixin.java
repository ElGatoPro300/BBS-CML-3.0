package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.renderers.mob.MobBevel;
import mchorse.bbs_mod.forms.renderers.mob.MobCapture;
import mchorse.bbs_mod.forms.renderers.mob.MobLimbFilter;
import mchorse.bbs_mod.forms.renderers.mob.MobMeasure;
import mchorse.bbs_mod.forms.renderers.mob.MobModelPart;
import mchorse.bbs_mod.forms.renderers.mob.MobPoseRenderContext;
import mchorse.bbs_mod.forms.renderers.mob.MobQuadSorter;
import mchorse.bbs_mod.forms.renderers.mob.MobShape;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineMobShells;
import mchorse.bbs_mod.modifiers.bevel.RoundingVertexConsumer;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.ColorHelper;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import java.util.Map;

@Mixin(value = ModelPart.class, priority = 1100)
public class ModelPartMixin implements MobModelPart
{
    @Shadow
    @Final
    private Map<String, ModelPart> children;
    @Unique
    private ModelPart bbs$parent;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void bbs$linkHierarchy(CallbackInfo info)
    {
        for (Map.Entry<String, ModelPart> entry : this.children.entrySet())
        {
            ((MobModelPart) (Object) entry.getValue()).bbs$setParent((ModelPart) (Object) this);
        }
    }

    @Override
    public ModelPart bbs$getParent()
    {
        return this.bbs$parent;
    }

    @Override
    public Map<String, ModelPart> bbs$getChildren()
    {
        return this.children;
    }

    @Override
    public void bbs$setParent(ModelPart parent)
    {
        this.bbs$parent = parent;
    }

    @Inject(method = "rotate(Lnet/minecraft/client/util/math/MatrixStack;)V", at = @At("HEAD"))
    private void bbs$beforeRotate(MatrixStack matrices, CallbackInfo info)
    {
        MobPoseRenderContext.beforeRotate((ModelPart) (Object) this, matrices);
    }

    @Inject(method = "rotate(Lnet/minecraft/client/util/math/MatrixStack;)V", at = @At("RETURN"))
    private void bbs$afterRotate(MatrixStack matrices, CallbackInfo info)
    {
        MobPoseRenderContext.afterRotate((ModelPart) (Object) this, matrices);
    }

    @Inject(method = "copyTransform", at = @At("RETURN"))
    private void bbs$copiedTransform(ModelPart source, CallbackInfo info)
    {
        MobPoseRenderContext.copiedTransform((ModelPart) (Object) this, source);
    }

    @Inject(method = "render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumer;IIFFFF)V", at = @At("HEAD"))
    private void bbs$prepareLayer(MatrixStack matrices, VertexConsumer vertices, int light, int overlay, float red, float green, float blue, float alpha, CallbackInfo info)
    {
        MobPoseRenderContext.prepare((ModelPart) (Object) this);
    }

    /**
     * The quads of the part go to the buffer of the layer; while a translucent mob is drawn they go to a recorder that
     * writes them sorted by distance instead (see MobQuadSorter), and a picking draw changes the light to the bone id.
     */
    @WrapOperation(
        method = "render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumer;IIFFFF)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/ModelPart;renderCuboids(Lnet/minecraft/client/util/math/MatrixStack$Entry;Lnet/minecraft/client/render/VertexConsumer;IIFFFF)V")
    )
    private void bbs$renderCuboids(ModelPart part, MatrixStack.Entry entry, VertexConsumer vertices, int light, int overlay, float red, float green, float blue, float alpha, Operation<Void> original)
    {
        /* A modifier in the Limb scope draws the mob bone by bone: the cuboids of a bone it does not reach are skipped, its children are not */
        if (!MobLimbFilter.allows(part))
        {
            return;
        }

        int marked = MobPoseRenderContext.pickingLight((ModelPart) (Object) this, light);

        if (MobShape.isMoving())
        {
            MobShape.part(part, MobShape.place(part, entry), (place) -> original.call(part, place, vertices, marked, overlay, red, green, blue, alpha));

            return;
        }

        original.call(part, MobShape.place(part, entry), MobQuadSorter.intercept(vertices), marked, overlay, red, green, blue, alpha);
    }

    /** Tells a capture where each cuboid of a mob starts and ends (see MobCapture), so a translucent mob can be queued by cuboid. */
    @WrapOperation(
        method = "renderCuboids(Lnet/minecraft/client/util/math/MatrixStack$Entry;Lnet/minecraft/client/render/VertexConsumer;IIFFFF)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/ModelPart$Cuboid;renderCuboid(Lnet/minecraft/client/util/math/MatrixStack$Entry;Lnet/minecraft/client/render/VertexConsumer;IIFFFF)V")
    )
    private void bbs$renderCuboid(ModelPart.Cuboid cuboid, MatrixStack.Entry entry, VertexConsumer vertices, int light, int overlay, float red, float green, float blue, float alpha, Operation<Void> original)
    {
        if (MobMeasure.isActive())
        {
            MobMeasure.cuboid((ModelPart) (Object) this, cuboid, entry, ColorHelper.Argb.getArgb(Math.round(alpha * 255F), Math.round(red * 255F), Math.round(green * 255F), Math.round(blue * 255F)));

            return;
        }

        /* The Outline (Geometry) of the mob keeps the cuboid, with the matrix it is drawn with, to draw its shell when the mob is done */
        OutlineMobShells.collect(
            cuboid, entry, CustomVertexConsumerProvider.lastLayer(), MobPoseRenderContext.boneOf((ModelPart) (Object) this), MobShape.stretch((ModelPart) (Object) this),
            MobShape.isMoving() ? MobShape.stream() : FormUtilsClient.getProvider().getStream(), MobBevel.of((ModelPart) (Object) this)
        );

        RoundingVertexConsumer rounded = MobBevel.wrap((ModelPart) (Object) this, vertices);

        MobCapture.cuboidStart((ModelPart) (Object) this);

        try
        {
            original.call(cuboid, entry, rounded == null ? vertices : rounded, light, overlay, red, green, blue, alpha);

            if (rounded != null)
            {
                rounded.flush();
            }
        }
        finally
        {
            MobCapture.cuboidEnd();
        }
    }
}
