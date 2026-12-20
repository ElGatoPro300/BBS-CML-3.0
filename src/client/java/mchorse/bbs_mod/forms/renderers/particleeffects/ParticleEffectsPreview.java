package mchorse.bbs_mod.forms.renderers.particleeffects;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.particles.SeededParticleSet;
import mchorse.bbs_mod.forms.particles.VanillaParticlePreviewRenderer;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.modifiers.ModifierFrameTables;
import mchorse.bbs_mod.modifiers.particleeffects.ParticleEffectsSettings;
import mchorse.bbs_mod.modifiers.particleeffects.ParticleEffectsTable;
import mchorse.bbs_mod.particles.emission.ParticleTimeline;

import net.minecraft.client.particle.Particle;

import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The particles of the Particle effects modifiers of one form in the editor preview. They go on at every tick of the clock
 * of the form, forward or back, and are never made again: a jump leaves what is there. A burst, which has no keys to start
 * it here, is given off again every {@link #BURST_TICKS} ticks so it can be seen.
 */
public final class ParticleEffectsPreview
{
    private static final int BURST_TICKS = 40;

    private final Map<String, ParticleEffectsRun> sets = new HashMap<>();
    private final VanillaParticlePreviewRenderer renderer = new VanillaParticlePreviewRenderer();

    /** @param formSpace the stack of the form, with its transform, taken before its parts are drawn */
    public void render(Form form, FormRenderingContext context, Matrix4f formSpace)
    {
        ParticleEffectsTable table = ModifierFrameTables.of(form).particleEffects();

        if (table == null)
        {
            this.clear();

            return;
        }

        Matrix4f matrix = new Matrix4f(InverseView.get());

        matrix.mul(RenderSystem.getModelViewMatrix());
        matrix.mul(formSpace);

        Vector3d feet = new Vector3d(matrix.getTranslation(new Vector3f())).add(context.camera.position.x, context.camera.position.y, context.camera.position.z);
        List<Particle> drawn = new ArrayList<>();
        Set<String> shown = new HashSet<>();

        for (ParticleEffectsTable.Entry entry : table.entries())
        {
            ParticleEffectsRun run = this.sets.computeIfAbsent(entry.instanceId(), (id) -> new ParticleEffectsRun());
            SeededParticleSet set = run.set;
            int target = (int) Math.floor(entry.tick());

            shown.add(entry.instanceId());
            run.coloring.prepare(form, entry, feet);
            set.advance(ParticleTimeline.Mode.FOLLOW, target, 0, (particles, tick) -> this.step(particles, run.coloring, form, context, feet, entry, tick));
            run.coloring.paint(set.getParticles());
            drawn.addAll(set.getParticles());
        }

        this.sets.entrySet().removeIf((entry) ->
        {
            if (!shown.contains(entry.getKey()))
            {
                entry.getValue().clear();

                return true;
            }

            return false;
        });
        this.renderer.render(drawn, context, context.getTransition());
    }

    public void clear()
    {
        this.sets.values().forEach(ParticleEffectsRun::clear);
        this.sets.clear();
    }

    private void step(SeededParticleSet set, ParticleEffectsColoring coloring, Form form, FormRenderingContext context, Vector3d feet,
        ParticleEffectsTable.Entry entry, int tick)
    {
        ParticleEffectsSettings settings = entry.at().apply((float) tick);

        if (settings == null)
        {
            return;
        }

        List<Vector3d> places = new ArrayList<>();

        if (entry.bones().isEmpty())
        {
            places.add(feet);
        }
        else
        {
            for (Vector3f place : ParticleEffectsEmitting.bonePlaces(form, context.entity, entry.bones(), context.getTransition()))
            {
                places.add(new Vector3d(feet).add(place.x, place.y, place.z));
            }
        }

        ParticleEffectsEmitting.emit(set, settings, entry.instanceId(), form, tick, places, !entry.bones().isEmpty(), tick % BURST_TICKS == 0, coloring::born);
    }
}
