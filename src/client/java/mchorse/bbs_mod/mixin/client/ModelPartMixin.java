package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.renderers.mob.MobModelPart;
import mchorse.bbs_mod.forms.renderers.mob.MobPoseRenderContext;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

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

    /* Update the argument before Sodium can bypass vanilla cuboid rendering. */
    @ModifyVariable(
        method = "render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumer;IIFFFF)V",
        at = @At("HEAD"), argsOnly = true, ordinal = 0
    )
    private int bbs$pickBone(int light)
    {
        return MobPoseRenderContext.pickingLight((ModelPart) (Object) this, light);
    }

}
