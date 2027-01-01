package mchorse.bbs_mod.utils.iris;

import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.server.packs.resources.ResourceManager;

import net.irisshaders.iris.targets.backed.NativeImageBackedSingleColorTexture;
import net.irisshaders.iris.texture.pbr.PBRType;
import net.irisshaders.iris.texture.pbr.loader.PBRTextureLoader;

/**
 * What Iris is told about the color buffer of a framebuffer form (see docs/architecture/framebuffer-pbr-blueprint.md, FP4): a texture with no file whose specular texture is the third
 * attachment of the buffer, written by the model program (the roughness and the reflectance of the {@code _s} of what is inside), and whose normal texture is the fourth (FP5). The pack then reads those channels for the quad as it
 * reads them for any texture with a specular companion. Iris keeps one holder for the id of the color texture; what changes from frame to frame is {@link #valid}.
 */
public final class FramebufferSpecularTexture extends AbstractTexture
{
    /** The GL id of the color texture of the buffer, which is what the pack binds when it draws the quad. */
    public final int colorId;
    /** The GL id of the attachment that holds the specular channels. */
    public final int specularId;
    /** The GL id of the attachment that holds the normal. */
    public final int normalId;
    /** Whether the attachment holds what the last fill wrote; when it does not (a fill that left it out) the pack gets the default specular texture and not an old picture. */
    public boolean valid;

    public FramebufferSpecularTexture(int colorId, int specularId, int normalId)
    {
        this.colorId = colorId;
        this.specularId = specularId;
        this.normalId = normalId;
    }

    @Override
    public void load(ResourceManager manager)
    {}

    @Override
    public int getId()
    {
        return this.colorId;
    }

    /** The specular texture of the holder: the attachment while it is valid, the default of Iris otherwise. */
    private final class Specular extends AbstractTexture
    {
        private final NativeImageBackedSingleColorTexture fallback = new NativeImageBackedSingleColorTexture(PBRType.SPECULAR.getDefaultValue());

        @Override
        public void load(ResourceManager manager)
        {}

        @Override
        public int getId()
        {
            return FramebufferSpecularTexture.this.valid ? FramebufferSpecularTexture.this.specularId : this.fallback.getId();
        }

        @Override
        public void close()
        {
            this.fallback.close();
        }
    }

    /** The normal texture of the holder: the attachment while it is valid, the default of Iris otherwise. */
    private final class Normal extends AbstractTexture
    {
        private final NativeImageBackedSingleColorTexture fallback = new NativeImageBackedSingleColorTexture(PBRType.NORMAL.getDefaultValue());

        @Override
        public void load(ResourceManager manager)
        {}

        @Override
        public int getId()
        {
            return FramebufferSpecularTexture.this.valid ? FramebufferSpecularTexture.this.normalId : this.fallback.getId();
        }

        @Override
        public void close()
        {
            this.fallback.close();
        }
    }

    public static final class Loader implements PBRTextureLoader<FramebufferSpecularTexture>
    {
        @Override
        public void load(FramebufferSpecularTexture texture, ResourceManager manager, PBRTextureConsumer consumer)
        {
            consumer.acceptNormalTexture(texture.new Normal());
            consumer.acceptSpecularTexture(texture.new Specular());
        }
    }
}
