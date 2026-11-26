package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.resources.Link;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

public class FramebufferManager
{
    public final Map<Link, Framebuffer> framebuffers = new HashMap<>();

    private FramebufferPool formFramebuffers;
    private FramebufferPool colorEffectFramebuffers;
    private FramebufferPool materialFramebuffers;

    public FramebufferPool getColorEffectFramebuffers()
    {
        if (this.colorEffectFramebuffers == null)
        {
            this.colorEffectFramebuffers = new FramebufferPool(false);
        }

        return this.colorEffectFramebuffers;
    }

    /** The buffers of the emission pass of the framebuffer forms (see FramebufferEmission): a pool of its own, so the color buffer of a form is never the one that holds its emission. */
    public FramebufferPool getMaterialFramebuffers()
    {
        if (this.materialFramebuffers == null)
        {
            this.materialFramebuffers = new FramebufferPool();
        }

        return this.materialFramebuffers;
    }

    public FramebufferPool getFormFramebuffers()
    {
        if (this.formFramebuffers == null)
        {
            this.formFramebuffers = new FramebufferPool();
        }

        return this.formFramebuffers;
    }

    public Framebuffer getFramebuffer(Link key, Consumer<Framebuffer> setup)
    {
        Framebuffer framebuffer = this.framebuffers.get(key);

        if (framebuffer == null)
        {
            framebuffer = new Framebuffer();

            setup.accept(framebuffer);

            this.framebuffers.put(key, framebuffer);
        }

        return framebuffer;
    }

    public void delete()
    {
        for (Framebuffer framebuffer : this.framebuffers.values())
        {
            framebuffer.delete();
        }

        this.framebuffers.clear();

        if (this.colorEffectFramebuffers != null)
        {
            this.colorEffectFramebuffers.delete();
            this.colorEffectFramebuffers = null;
        }

        if (this.materialFramebuffers != null)
        {
            this.materialFramebuffers.delete();
            this.materialFramebuffers = null;
        }

        if (this.formFramebuffers != null)
        {
            this.formFramebuffers.delete();
            this.formFramebuffers = null;
        }
    }
}
