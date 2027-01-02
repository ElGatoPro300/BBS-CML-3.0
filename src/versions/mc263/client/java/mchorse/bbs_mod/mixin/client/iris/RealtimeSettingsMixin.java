package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.utils.iris.RealtimeSettingsBridge;
import mchorse.bbs_mod.utils.iris.ShaderCurves;

import net.irisshaders.iris.shaderpack.option.RealtimeSettings;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import it.unimi.dsi.fastutil.objects.Object2DoubleMap;

import java.util.Map;

/**
 * Bridges Iris 1.12's native {@link RealtimeSettings} ({@code realtime.properties}) with
 * {@link ShaderCurves}: exposes realtime options in BBS's curve picker and transparently
 * returns active curve overrides when Iris reads {@code settingsUniform_*} values each frame.
 */
@Mixin(value = RealtimeSettings.class, remap = false)
public abstract class RealtimeSettingsMixin implements RealtimeSettingsBridge
{
    @Shadow @Final private Map<String, ?> types;
    @Shadow @Final @Mutable private Object2DoubleMap<String> values;

    @Inject(method = "<init>", at = @At("RETURN"), remap = false)
    private void bbs$wrapValuesMap(CallbackInfo info)
    {
        this.values = RealtimeSettingsBridge.wrapValues(this.values);
    }

    @Override
    public void bbs$registerCurveVariables()
    {
        if (this.types == null || this.types.isEmpty())
        {
            return;
        }

        for (Map.Entry<String, ?> entry : this.types.entrySet())
        {
            String name = entry.getKey();
            Object type = entry.getValue();
            boolean integer = !(type instanceof Enum<?> e && "FLOAT".equals(e.name()));
            double current = this.values == null ? 0D : this.values.getDouble(name);

            ShaderCurves.registerRealtimeVariable(name, (float) current, integer);
        }
    }
}
