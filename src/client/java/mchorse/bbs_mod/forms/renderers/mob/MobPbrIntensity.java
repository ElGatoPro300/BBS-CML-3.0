package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.utils.iris.MaterialUniformScope;

import net.minecraft.client.renderer.CompiledShaderProgram;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;

/**
 * The normal and specular intensity of a mob form in every program its layers are drawn with.
 * Each layer picks its own program, so the values are written as the layers start and every
 * program gets back what it had when the draw of the mob ends.
 */
final class MobPbrIntensity implements AutoCloseable
{
    private final float normal;
    private final float specular;
    private final Set<Integer> programs = new HashSet<>();
    private final Deque<MaterialUniformScope> scopes = new ArrayDeque<>();

    MobPbrIntensity(MobForm form)
    {
        this.normal = form.pbrNormalIntensity.get();
        this.specular = form.pbrSpecularIntensity.get();
    }

    void apply(CompiledShaderProgram program)
    {
        if (program != null && this.programs.add(program.getProgramId()))
        {
            this.scopes.push(new MaterialUniformScope(program, this.normal, this.specular));
        }
    }

    @Override
    public void close()
    {
        while (!this.scopes.isEmpty())
        {
            this.scopes.pop().close();
        }

        this.programs.clear();
    }
}
