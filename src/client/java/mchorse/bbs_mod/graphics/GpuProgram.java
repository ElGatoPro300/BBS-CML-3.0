package mchorse.bbs_mod.graphics;

import com.mojang.blaze3d.shaders.Uniform;

/** A compiled program. The class the game has for them is another one in each version: a mixin puts this on it, so the same object can be compared and kept. */
public interface GpuProgram
{
    /** @return the name OpenGL knows it by */
    public int bbs$id();

    /** @return the uniform with that name, or {@code null} when the program does not have it */
    public Uniform bbs$uniform(String name);

    /** Binds it, with its textures and uniforms. */
    public void bbs$bind();

    public void bbs$unbind();
}
