package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.utils.iris.IrisUtils;
import mchorse.bbs_mod.utils.iris.RealtimeSettingsBridge;

import net.irisshaders.iris.shaderpack.ShaderPack;
import net.irisshaders.iris.shaderpack.option.ShaderPackOptions;
import net.irisshaders.iris.shaderpack.properties.ShaderProperties;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import org.objectweb.asm.Opcodes;

@Mixin(ShaderPack.class)
public class ShaderPackMixin
{
    @Shadow(remap = false) @Final private ShaderPackOptions shaderPackOptions;
    @Shadow(remap = false) @Final private ShaderProperties shaderProperties;

    @Inject(
        method = "<init>(Ljava/nio/file/Path;Ljava/util/Map;Lcom/google/common/collect/ImmutableList;Z)V",
        at = @At(
            value = "FIELD",
            target = "Lnet/irisshaders/iris/shaderpack/ShaderPack;shaderProperties:Lnet/irisshaders/iris/shaderpack/properties/ShaderProperties;",
            opcode = Opcodes.PUTFIELD,
            shift = At.Shift.AFTER
        ),
        remap = false
    )
    private void bbs$captureShaderProperties(CallbackInfo info)
    {
        IrisUtils.setShaderProperties(this.shaderProperties);

        if (this.shaderPackOptions != null && this.shaderPackOptions.getRealtimeSettings() instanceof RealtimeSettingsBridge bridge)
        {
            bridge.bbs$registerCurveVariables();
        }
    }
}
