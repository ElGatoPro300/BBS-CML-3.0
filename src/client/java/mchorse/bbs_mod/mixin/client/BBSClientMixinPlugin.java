package mchorse.bbs_mod.mixin.client;

import net.fabricmc.loader.api.FabricLoader;

import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import org.objectweb.asm.tree.ClassNode;

import java.util.List;
import java.util.Set;

/** Select optional legacy hooks without resolving classes removed by the 1.21.1 backport. */
public final class BBSClientMixinPlugin implements IMixinConfigPlugin
{
    @Override
    public void onLoad(String mixinPackage)
    {}

    @Override
    public String getRefMapperConfig()
    {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName)
    {
        if (mixinClassName.endsWith(".sodium.MobFeaturePoseMixin"))
        {
            return FabricLoader.getInstance().isModLoaded("sodium")
                && this.getClass().getClassLoader().getResource(targetClassName.replace('.', '/') + ".class") != null;
        }

        if (mixinClassName.endsWith(".sodium.SodiumLightDataMixin"))
        {
            return FabricLoader.getInstance().isModLoaded("sodium")
                && this.getClass().getClassLoader().getResource(targetClassName.replace('.', '/') + ".class") != null;
        }

        if (mixinClassName.endsWith(".iris.IrisSecondaryTerrainProgramsMixin"))
        {
            return this.getClass().getClassLoader().getResource(targetClassName.replace('.', '/') + ".class") != null
                && this.getClass().getClassLoader().getResource("me/jellysquid/mods/sodium/client/gl/shader/GlProgram.class") != null;
        }

        if (!mixinClassName.endsWith(".iris.EntityVertexMixin"))
        {
            return true;
        }

        FabricLoader loader = FabricLoader.getInstance();
        boolean backport = loader.getModContainer("minecraft")
            .map(mod -> mod.getMetadata().getVersion().getFriendlyString().equals("1.21.1")).orElse(false)
            && loader.getModContainer("sodium")
                .map(mod -> mod.getMetadata().getVersion().getFriendlyString().startsWith("0.8.")).orElse(false);

        return !backport || this.getClass().getClassLoader().getResource(targetClassName.replace('.', '/') + ".class") != null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets)
    {}

    @Override
    public List<String> getMixins()
    {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo)
    {}

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo)
    {}
}
