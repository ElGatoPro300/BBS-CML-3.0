package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.forms.forms.ParticleGroupForm;
import mchorse.bbs_mod.forms.forms.particlegroup.ParticleEmitterEntry;
import mchorse.bbs_mod.forms.forms.particlegroup.ParticleGroupSettings;
import mchorse.bbs_mod.forms.particles.SeededParticleSet;
import mchorse.bbs_mod.forms.particles.VanillaParticlePreviewRenderer;
import mchorse.bbs_mod.forms.renderers.particleeffects.ParticleEffectsEmitting;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.modifiers.LiveModifierClock;
import mchorse.bbs_mod.modifiers.particleeffects.ParticleEffectsSettings;
import mchorse.bbs_mod.particles.emission.ParticleBudget;
import mchorse.bbs_mod.particles.emission.ParticleTimeline;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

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
 * Draws a Particle group: nothing of its own in the world (the film that plays it makes the particles), and in the editor preview the
 * particles of its emitters, which go on at every tick of the clock and are never made again, as for the modifier of the same name.
 */
public class ParticleGroupFormRenderer extends FormRenderer<ParticleGroupForm>
{
    /** A burst has no key to start it in the preview, so it is shown again every this many ticks. */
    private static final int BURST_TICKS = 40;

    private final Map<String, SeededParticleSet> sets = new HashMap<>();
    private VanillaParticlePreviewRenderer preview;

    public ParticleGroupFormRenderer(ParticleGroupForm form)
    {
        super(form);
    }

    @Override
    protected void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        int size = Math.max(0, Math.min(x2 - x1, y2 - y1) - 8);

        context.batcher.icon(Icons.PARTICLE, Colors.WHITE, (x1 + x2 - size) / 2F, (y1 + y2 - size) / 2F, size, size);
    }

    @Override
    protected void render3D(FormRenderingContext context)
    {
        super.render3D(context);

        if (!context.modelRenderer || context.isPicking())
        {
            return;
        }

        Matrix4f matrix = new Matrix4f(InverseView.get());

        matrix.mul(RenderSystem.getModelViewMatrix());
        matrix.mul(context.stack.peek().getPositionMatrix());

        Vector3d feet = new Vector3d(matrix.getTranslation(new Vector3f())).add(context.camera.position.x, context.camera.position.y, context.camera.position.z);
        int target = (int) Math.floor(LiveModifierClock.now());
        List<Particle> drawn = new ArrayList<>();
        Set<String> shown = new HashSet<>();

        for (ParticleEmitterEntry entry : this.form.emitters.entries())
        {
            SeededParticleSet set = this.sets.computeIfAbsent(entry.getId(), (id) -> new SeededParticleSet(new ParticleBudget(ParticleBudget.DEFAULT_LIMIT)));

            shown.add(entry.getId());
            set.advance(ParticleTimeline.Mode.FOLLOW, target, 0, (particles, tick) -> this.step(particles, entry, tick, feet));
            drawn.addAll(set.getParticles());
        }

        this.sets.entrySet().removeIf((set) ->
        {
            if (!shown.contains(set.getKey()))
            {
                set.getValue().clear();

                return true;
            }

            return false;
        });

        if (this.preview == null)
        {
            this.preview = new VanillaParticlePreviewRenderer();
        }

        this.preview.render(drawn, context, context.getTransition());
    }

    private void step(SeededParticleSet set, ParticleEmitterEntry entry, int tick, Vector3d feet)
    {
        if (!ParticleGroupSettings.runsAt(entry, tick, BURST_TICKS))
        {
            return;
        }

        ParticleEffectsSettings settings = ParticleGroupSettings.of(entry);

        ParticleEffectsEmitting.emit(set, settings, entry.getId(), this.form, tick, List.of(feet), false, true, (particle) -> {});
    }
}
