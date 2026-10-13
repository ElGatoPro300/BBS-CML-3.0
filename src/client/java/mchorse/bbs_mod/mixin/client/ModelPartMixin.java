package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.renderers.mob.MobModelPart;
import mchorse.bbs_mod.forms.renderers.mob.MobPoseRenderContext;

import net.minecraft.client.model.geom.ModelPart;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import java.util.Map;

@Mixin(ModelPart.class)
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

    @Inject(method = "translateAndRotate(Lcom/mojang/blaze3d/vertex/PoseStack;)V", at = @At("HEAD"))
    private void bbs$beforeRotate(PoseStack matrices, CallbackInfo info)
    {
        MobPoseRenderContext.beforeRotate((ModelPart) (Object) this, matrices);
    }

    @Inject(method = "translateAndRotate(Lcom/mojang/blaze3d/vertex/PoseStack;)V", at = @At("RETURN"))
    private void bbs$afterRotate(PoseStack matrices, CallbackInfo info)
    {
        MobPoseRenderContext.afterRotate((ModelPart) (Object) this, matrices);
    }

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V", at = @At("HEAD"))
    private void bbs$prepareLayer(PoseStack matrices, VertexConsumer vertices, int light, int overlay, int color, CallbackInfo info)
    {
        MobPoseRenderContext.prepare((ModelPart) (Object) this);
    }

    @ModifyArg(
        method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/geom/ModelPart;compile(Lcom/mojang/blaze3d/vertex/PoseStack$Pose;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"),
        index = 2
    )
    private int bbs$pickBone(int light)
    {
        return MobPoseRenderContext.pickingLight((ModelPart) (Object) this, light);
    }

}
