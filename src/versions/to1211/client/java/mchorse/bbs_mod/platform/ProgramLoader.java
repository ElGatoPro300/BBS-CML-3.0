package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.modifiers.color.ColorLimits;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceProvider;

import com.mojang.blaze3d.vertex.VertexFormat;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;

/** Loads the programs of BBS, and keeps them to take them away when they are loaded again. */
public final class ProgramLoader
{
    private final ResourceProvider factory = new ProxyResourceFactory(Minecraft.getInstance().getResourceManager());
    private final List<ShaderInstance> loaded = new ArrayList<>();

    public GpuProgram load(String name, VertexFormat format) throws IOException
    {
        ShaderInstance program = new ShaderInstance(this.factory, name, format);

        this.loaded.add(program);

        return Programs.of(program);
    }

    /** One with the code of the color effects, which has the sizes of {@link ColorLimits#compiled()} written in it. */
    public GpuProgram loadColor(String name, VertexFormat format) throws IOException
    {
        return this.load(name, format);
    }

    public void close()
    {
        for (ShaderInstance program : this.loaded)
        {
            program.close();
        }

        this.loaded.clear();
    }

    private static class ProxyResourceFactory implements ResourceProvider
    {
        private ResourceManager manager;

        private static Resource edited(Resource resource, UnaryOperator<String> edit)
        {
            return new Resource(resource.source(), () ->
            {
                try (InputStream stream = resource.open())
                {
                    return new ByteArrayInputStream(edit.apply(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8));
                }
            });
        }

        public ProxyResourceFactory(ResourceManager manager)
        {
            this.manager = manager;
        }

        @Override
        public Optional<Resource> getResource(ResourceLocation id)
        {
            if (id.getPath().contains("/core/"))
            {
                Optional<Resource> core = this.manager.getResource(Ids.of(BBSMod.MOD_ID, id.getPath()));

                /* The programs name their sources as the newer versions of the game read them, with the namespace and the folder */
                return id.getPath().endsWith(".json") ? core.map((resource) -> edited(resource, (json) -> json.replace("\"bbs:core/", "\""))) : core;
            }

            /* The colour include is written with the limits the shader is compiled with */
            if (id.getPath().endsWith("/bbs_color_mask.glsl"))
            {
                return this.manager.getResource(id).map((resource) -> edited(resource, ColorLimits.compiled()::patch));
            }

            return this.manager.getResource(id);
        }
    }
}
