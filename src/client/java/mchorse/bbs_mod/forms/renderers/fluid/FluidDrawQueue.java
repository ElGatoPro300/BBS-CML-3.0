package mchorse.bbs_mod.forms.renderers.fluid;

import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.forms.forms.utils.fluid.FluidSurface;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.util.math.MatrixStack;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;

/** Reusable, nested world-pass snapshots. Picking/shadows never enter this queue. */
public final class FluidDrawQueue
{
    private final ArrayDeque<Scope> pool = new ArrayDeque<>();
    private Scope active;

    public Scope open()
    {
        Scope scope = this.pool.pollFirst();

        if (scope == null)
        {
            scope = new Scope();
        }

        scope.previous = this.active;
        this.active = scope;

        return scope;
    }

    public boolean enqueue(
        FluidSurface mesh,
        MatrixStack stack,
        Supplier<ShaderProgram> shader,
        int overlay,
        int light,
        Link texture,
        Color color,
        boolean sphere
    )
    {
        return this.enqueue(mesh, stack, shader, overlay, light, texture, color, sphere, ColorEffects.DEFAULT);
    }

    public boolean enqueue(FluidSurface mesh, MatrixStack stack, Supplier<ShaderProgram> shader, int overlay,
        int light, Link texture, Color color, boolean sphere, ColorEffects effects)
    {
        if (this.active == null || this.active.count >= 256)
        {
            return false;
        }

        if (this.active.count == this.active.commands.size())
        {
            this.active.commands.add(new Command());
        }

        Command command = this.active.commands.get(this.active.count++);
        command.mesh.copyFrom(mesh);
        command.stack.loadIdentity();
        command.stack.multiplyPositionMatrix(stack.peek().getPositionMatrix());
        command.stack.peek().getNormalMatrix().set(stack.peek().getNormalMatrix());
        command.shader = shader;
        command.texture = texture;
        command.color.r = color.r;
        command.color.g = color.g;
        command.color.b = color.b;
        command.color.a = color.a;
        command.overlay = overlay;
        command.light = light;
        command.sphere = sphere;
        command.effects = effects;

        float x = stack.peek().getPositionMatrix().m30();
        float y = stack.peek().getPositionMatrix().m31();
        float z = stack.peek().getPositionMatrix().m32();
        command.distance = x * x + y * y + z * z;

        return true;
    }

    public final class Scope implements AutoCloseable
    {
        private final List<Command> commands = new ArrayList<>();
        private Scope previous;
        private int count;

        public void flush()
        {
            if (this.count == 0)
            {
                return;
            }

            try (RenderPassState state = new RenderPassState())
            {
                /* Vanilla mobs/items and buffered mob forms must precede the water composite. */
                MinecraftClient.getInstance().getBufferBuilders().getEntityVertexConsumers().draw();
                /* Entity layers may switch fabulous/outline targets and their viewport. */
                state.restore();
                this.commands.subList(0, this.count).sort(Comparator.comparingDouble((Command command) -> command.distance).reversed());

                for (int i = 0; i < this.count; i++)
                {
                    Command command = this.commands.get(i);
                    FluidMeshRenderer.draw(
                        command.mesh,
                        command.stack,
                        command.shader,
                        command.overlay,
                        command.light,
                        command.texture,
                        command.color,
                        command.sphere,
                        false,
                        command.effects
                    );
                }
            }
        }

        @Override
        public void close()
        {
            for (int i = 0; i < this.count; i++)
            {
                this.commands.get(i).shader = null;
                this.commands.get(i).texture = null;
            }

            this.count = 0;
            FluidDrawQueue.this.active = this.previous;
            this.previous = null;
            FluidDrawQueue.this.pool.addFirst(this);
        }
    }

    private static final class Command
    {
        private final FluidSurface mesh = new FluidSurface();
        private final MatrixStack stack = new MatrixStack();
        private final Color color = new Color();
        private Supplier<ShaderProgram> shader;
        private Link texture;
        private int overlay;
        private int light;
        private boolean sphere;
        private ColorEffects effects;
        private float distance;
    }
}
