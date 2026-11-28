package mchorse.bbs_mod.particles.emitter;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.render.Tesselator;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.graphics.ImmediateDraw;
import mchorse.bbs_mod.graphics.RenderPipelineUtils;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.math.IExpression;
import mchorse.bbs_mod.math.Variable;
import mchorse.bbs_mod.particles.ParticleScheme;
import mchorse.bbs_mod.particles.components.IComponentEmitterInitialize;
import mchorse.bbs_mod.particles.components.IComponentEmitterUpdate;
import mchorse.bbs_mod.particles.components.IComponentParticleInitialize;
import mchorse.bbs_mod.particles.components.IComponentParticleRender;
import mchorse.bbs_mod.particles.components.IComponentParticleUpdate;
import mchorse.bbs_mod.particles.components.appearance.ParticleComponentAppearanceTinting;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.interps.Lerps;

import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import com.mojang.renderpearl.backend.opengl.GlProgram;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

public class ParticleEmitter
{
    public ParticleScheme scheme;
    public List<Particle> particles = new ArrayList<>();
    public Map<String, IExpression> variables;

    public Link texture;
    public LivingEntity target;
    public Level world;
    public boolean lit;

    public boolean running = true;
    private Particle uiParticle;

    /* Intermediate values */
    public Vector3d lastGlobal = new Vector3d();
    public Matrix3f rotation = new Matrix3f();

    /* Runtime properties */
    public float spawnRemainder;
    public int index;
    public int age;
    public int lifetime;
    public boolean playing = true;
    public boolean paused;

    /** When set, {@link #render} draws this held copy of the particles instead of the live ones (a Step Interpolation). */
    public ParticleStepHold hold;

    /** When set, applied to the colour of every particle while {@link #render} draws it (the colour modifiers of the form). */
    public ParticleColorAdjust colorAdjust;


    /**
     * Set while the glint of the form is drawn: the particles are written again into whatever program the glint pass gives, which has
     * already bound the glint image and set its blend, so the emitter binds no texture and sets no blend of its own, and the billboards
     * face a constant direction (the glint reads the world position by the normal, and a constant one blends the three planes equally,
     * so the pattern does not change as the camera turns).
     */
    public boolean glintPass;

    /**
     * The draws that go over a shader pack's: 1 multiplies what is on the screen by the colour it writes, 2 adds what it writes. Not for
     * the redraws (a glow, a luminous paint), which have their own blend. 0 is a plain draw.
     */
    public int postMode;

    public float random1 = (float) Math.random();
    public float random2 = (float) Math.random();
    public float random3 = (float) Math.random();
    public float random4 = (float) Math.random();

    /* Camera properties */
    public float cYaw;
    public float cPitch;

    public double cX;
    public double cY;
    public double cZ;

    public float user1;
    public float user2;
    public float user3;
    public float user4;
    public float user5;
    public float user6;

    /* Cached variable references to avoid hash look-ups */
    private Variable varIndex;
    private Variable varAge;
    private Variable varLifetime;
    private Variable varRandom1;
    private Variable varRandom2;
    private Variable varRandom3;
    private Variable varRandom4;
    private Variable varPositionX;
    private Variable varPositionY;
    private Variable varPositionZ;

    private Variable varEmitterAge;
    private Variable varEmitterLifetime;
    private Variable varEmitterRandom1;
    private Variable varEmitterRandom2;
    private Variable varEmitterRandom3;
    private Variable varEmitterRandom4;
    private Variable varEmitterUser1;
    private Variable varEmitterUser2;
    private Variable varEmitterUser3;
    private Variable varEmitterUser4;
    private Variable varEmitterUser5;
    private Variable varEmitterUser6;

    public double getAge()
    {
        return this.getAge(0);
    }

    public double getAge(float transition)
    {
        return !this.paused ? (this.age + transition) / 20.0 : this.age / 20.0;
    }

    public void setTarget(LivingEntity target)
    {
        this.target = target;
        this.world = target == null ? null : target.level();
    }

    public void setWorld(Level world)
    {
        this.world = world;
    }

    public void setScheme(ParticleScheme scheme)
    {
        this.scheme = scheme;

        if (this.scheme == null)
        {
            return;
        }

        if (this.scheme.emitterInitializes == null)
        {
            this.scheme.setup();
        }

        this.lit = true;
        this.stop();
        this.start();

        this.setupVariables();
        this.setEmitterVariables(0);

        for (IComponentEmitterInitialize component : this.scheme.emitterInitializes)
        {
            component.apply(this);
        }
    }

    public void setUserVariables(float a, float b, float c, float d, float e, float f)
    {
        this.user1 = a;
        this.user2 = b;
        this.user3 = c;
        this.user4 = d;
        this.user5 = e;
        this.user6 = f;
    }

    /* Variable related code */

    public void setupVariables()
    {
        this.varIndex = this.scheme.parser.variables.get("variable.particle_index");
        this.varAge = this.scheme.parser.variables.get("variable.particle_age");
        this.varLifetime = this.scheme.parser.variables.get("variable.particle_lifetime");
        this.varRandom1 = this.scheme.parser.variables.get("variable.particle_random_1");
        this.varRandom2 = this.scheme.parser.variables.get("variable.particle_random_2");
        this.varRandom3 = this.scheme.parser.variables.get("variable.particle_random_3");
        this.varRandom4 = this.scheme.parser.variables.get("variable.particle_random_4");
        this.varPositionX = this.scheme.parser.variables.get("variable.particle_x");
        this.varPositionY = this.scheme.parser.variables.get("variable.particle_y");
        this.varPositionZ = this.scheme.parser.variables.get("variable.particle_z");

        this.varEmitterAge = this.scheme.parser.variables.get("variable.emitter_age");
        this.varEmitterLifetime = this.scheme.parser.variables.get("variable.emitter_lifetime");
        this.varEmitterRandom1 = this.scheme.parser.variables.get("variable.emitter_random_1");
        this.varEmitterRandom2 = this.scheme.parser.variables.get("variable.emitter_random_2");
        this.varEmitterRandom3 = this.scheme.parser.variables.get("variable.emitter_random_3");
        this.varEmitterRandom4 = this.scheme.parser.variables.get("variable.emitter_random_4");
        this.varEmitterUser1 = this.scheme.parser.variables.get("variable.emitter_user_1");
        this.varEmitterUser2 = this.scheme.parser.variables.get("variable.emitter_user_2");
        this.varEmitterUser3 = this.scheme.parser.variables.get("variable.emitter_user_3");
        this.varEmitterUser4 = this.scheme.parser.variables.get("variable.emitter_user_4");
        this.varEmitterUser5 = this.scheme.parser.variables.get("variable.emitter_user_5");
        this.varEmitterUser6 = this.scheme.parser.variables.get("variable.emitter_user_6");
    }

    public void setParticleVariables(Particle particle, float transition)
    {
        this.scheme.particle = particle;

        if (this.varIndex != null) this.varIndex.set(particle.index);
        if (this.varAge != null) this.varAge.set(particle.getAge(transition));
        if (this.varLifetime != null) this.varLifetime.set(particle.lifetime / 20.0);
        if (this.varRandom1 != null) this.varRandom1.set(particle.random1);
        if (this.varRandom2 != null) this.varRandom2.set(particle.random2);
        if (this.varRandom3 != null) this.varRandom3.set(particle.random3);
        if (this.varRandom4 != null) this.varRandom4.set(particle.random4);
        if (this.varPositionX != null) this.varPositionX.set(Lerps.lerp(particle.prevPosition.x, particle.position.x, transition));
        if (this.varPositionY != null) this.varPositionY.set(Lerps.lerp(particle.prevPosition.y, particle.position.y, transition));
        if (this.varPositionZ != null) this.varPositionZ.set(Lerps.lerp(particle.prevPosition.z, particle.position.z, transition));

        this.scheme.updateCurves();
    }

    public void setEmitterVariables(float transition)
    {
        this.scheme.emitter = this;

        if (this.varEmitterAge != null) this.varEmitterAge.set(this.getAge(transition));
        if (this.varEmitterLifetime != null) this.varEmitterLifetime.set(this.lifetime / 20.0);
        if (this.varEmitterRandom1 != null) this.varEmitterRandom1.set(this.random1);
        if (this.varEmitterRandom2 != null) this.varEmitterRandom2.set(this.random2);
        if (this.varEmitterRandom3 != null) this.varEmitterRandom3.set(this.random3);
        if (this.varEmitterRandom4 != null) this.varEmitterRandom4.set(this.random4);
        if (this.varEmitterUser1 != null) this.varEmitterUser1.set(this.user1);
        if (this.varEmitterUser2 != null) this.varEmitterUser2.set(this.user2);
        if (this.varEmitterUser3 != null) this.varEmitterUser3.set(this.user3);
        if (this.varEmitterUser4 != null) this.varEmitterUser4.set(this.user4);
        if (this.varEmitterUser5 != null) this.varEmitterUser5.set(this.user5);
        if (this.varEmitterUser6 != null) this.varEmitterUser6.set(this.user6);

        this.scheme.updateCurves();
    }

    public void parseVariables(Map<String, String> variables)
    {
        this.variables = new HashMap<>();

        for (Map.Entry<String, String> entry : variables.entrySet())
        {
            this.parseVariable(entry.getKey(), entry.getValue());
        }
    }

    public void parseVariable(String name, String expression)
    {
        try
        {
            this.variables.put(name, this.scheme.parser.parse(expression));
        }
        catch (Exception e)
        {}
    }

    public void replaceVariables()
    {
        if (this.variables == null)
        {
            return;
        }

        for (Map.Entry<String, IExpression> entry : this.variables.entrySet())
        {
            Variable var = this.scheme.parser.variables.get(entry.getKey());

            if (var != null)
            {
                var.set(entry.getValue().get().doubleValue());
            }
        }
    }

    public void start()
    {
        if (this.playing)
        {
            return;
        }

        this.spawnRemainder = 0F;
        this.index = 0;
        this.age = 0;
        this.playing = true;
    }

    public void stop()
    {
        if (!this.playing)
        {
            return;
        }

        this.playing = false;

        this.random1 = (float) Math.random();
        this.random2 = (float) Math.random();
        this.random3 = (float) Math.random();
        this.random4 = (float) Math.random();
    }

    /**
     * Update this current emitter
     */
    public void update()
    {
        if (this.scheme == null)
        {
            return;
        }

        this.setEmitterVariables(0);

        for (IComponentEmitterUpdate component : this.scheme.emitterUpdates)
        {
            component.update(this);
        }

        this.setEmitterVariables(0);
        this.updateParticles();

        if (!this.paused)
        {
            this.age += 1;
        }
    }

    /**
     * Update all particles
     */
    private void updateParticles()
    {
        Iterator<Particle> it = this.particles.iterator();

        while (it.hasNext())
        {
            Particle particle = it.next();

            this.updateParticle(particle);

            if (particle.isDead())
            {
                it.remove();
            }
        }
    }

    /**
     * Update a single particle
     */
    private void updateParticle(Particle particle)
    {
        particle.update(this);

        this.setParticleVariables(particle, 0);

        for (IComponentParticleUpdate component : this.scheme.particleUpdates)
        {
            component.update(this, particle);
        }
    }

    public Particle getParticleByIndex(int index)
    {
        for (Particle particle : this.particles)
        {
            if (particle.index == index)
            {
                return particle;
            }
        }

        return null;
    }

    /**
     * Spawn a particle
     */
    public void spawnParticle(float offset)
    {
        if (!this.running)
        {
            return;
        }

        this.particles.add(this.createParticle(offset));
    }

    /**
     * Create a new particle
     */
    private Particle createParticle(float offset)
    {
        Particle particle = new Particle(this.index, offset);

        this.index += 1;

        this.setParticleVariables(particle, offset);
        particle.setupMatrix(this);

        for (IComponentParticleInitialize component : this.scheme.particleInitializes)
        {
            component.apply(this, particle);
        }

        if (!particle.relativeRotation)
        {
            Vector3f vec = new Vector3f().set(particle.position);

            particle.matrix.transform(vec);
            particle.position.x = vec.x;
            particle.position.y = vec.y;
            particle.position.z = vec.z;
        }

        if (!(particle.relativePosition && particle.relativeRotation))
        {
            particle.position.add(this.lastGlobal);
            particle.initialPosition.add(this.lastGlobal);
        }

        particle.prevPosition.set(particle.position);
        particle.rotation = particle.initialRotation;
        particle.prevRotation = particle.rotation;

        return particle;
    }

    private static final RenderPipeline UI_PARTICLE_PIPELINE = RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/ui_particle"))
            .withVertexShader(Identifier.withDefaultNamespace("core/position_tex_color"))
            .withFragmentShader(Identifier.withDefaultNamespace("core/position_tex_color"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
            .withCull(false)
            .build()
    );

    private static RenderType uiParticleLayer;

    public static RenderType getUIParticleLayer()
    {
        if (uiParticleLayer == null)
        {
            uiParticleLayer = RenderPipelineUtils.sortedLayer(BBSMod.MOD_ID + "_ui_particle", UI_PARTICLE_PIPELINE);
        }

        return uiParticleLayer;
    }

    /**
     * Render the particle on screen
     */
    public void renderUI(PoseStack stack, float transition)
    {
        if (this.scheme == null)
        {
            return;
        }

        List<IComponentParticleRender> list = this.scheme.getComponents(IComponentParticleRender.class);

        if (!list.isEmpty())
        {
            this.bindTexture();

            if (this.uiParticle == null || this.uiParticle.isDead())
            {
                this.uiParticle = this.createParticle(0F);
            }

            this.rotation.identity();
            this.uiParticle.update(this);
            this.setEmitterVariables(transition);
            this.setParticleVariables(this.uiParticle, transition);

            Matrix4f matrix = stack.last().pose();

            BufferBuilder builder = Tesselator.getInstance().begin(PrimitiveTopology.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);

            for (IComponentParticleRender render : list)
            {
                render.renderUI(this.uiParticle, builder, matrix, transition);
            }

            Draw.flush(builder, getUIParticleLayer());
        }
    }

    /**
     * Render all the particles in this particle emitter
     */
    public void render(VertexFormat format, Supplier<GlProgram> program, PoseStack stack, int overlay, float transition)
    {
        if (this.scheme == null)
        {
            return;
        }

        ParticleStepHold hold = this.hold;

        if (hold == null)
        {
            this.renderParticles(format, program, stack, overlay, transition, this.particles, null);

            return;
        }

        /* A Step holds the draw: the copy of the last step, at the partial tick and the emitter age of that moment */
        int liveAge = this.age;

        this.age = hold.emitterAge();

        try
        {
            this.renderParticles(format, program, stack, overlay, hold.transition(), hold.particles(), hold);
        }
        finally
        {
            this.age = liveAge;
        }
    }

    private void renderParticles(VertexFormat format, Supplier<GlProgram> program, PoseStack stack, int overlay, float transition, List<Particle> drawn, ParticleStepHold hold)
    {
        List<IComponentParticleRender> renders = this.scheme.particleRender;

        for (IComponentParticleRender component : renders)
        {
            component.preRender(this, transition);
        }

        if (!drawn.isEmpty())
        {
            Matrix4f matrix = stack.last().pose();
            boolean adjustFirst = this.colorAdjust != null && !hasTint(renders);

            if (!this.glintPass)
            {
                this.bindTexture();
            }

            if (this.colorAdjust != null)
            {
                this.colorAdjust.begin(this);
                this.colorAdjust.select(-1);
            }

            this.drawBatch(format, program, drawn, hold, matrix, overlay, transition, renders, adjustFirst, false);

            /* The redraws the form asks for (a glow, a luminous paint): the same particles again, lit at full, with the state of each */
            int redraws = this.colorAdjust == null ? 0 : this.colorAdjust.overlays();
            boolean lit = this.lit;

            this.lit = true;

            try
            {
                for (int redraw = 0; redraw < redraws; redraw++)
                {
                    this.colorAdjust.select(redraw);
                    this.drawBatch(format, program, drawn, hold, matrix, overlay, transition, renders, adjustFirst, true);
                }
            }
            finally
            {
                this.lit = lit;

                if (this.colorAdjust != null)
                {
                    this.colorAdjust.select(-1);
                }
            }
        }

        for (IComponentParticleRender component : renders)
        {
            component.postRender(this, transition);
        }
    }

    /** Writes every particle into one buffer and draws it; {@code redraw} puts the state of the selected redraw of the colour adjust on it. */
    private void drawBatch(VertexFormat format, Supplier<GlProgram> program, List<Particle> drawn, ParticleStepHold hold, Matrix4f matrix, int overlay, float transition, List<IComponentParticleRender> renders, boolean adjustFirst, boolean redraw)
    {
        BufferBuilder builder = Tesselator.getInstance().begin(PrimitiveTopology.TRIANGLES, format);

        for (int i = 0; i < drawn.size(); i++)
        {
            Particle particle = drawn.get(i);

            if (hold != null)
            {
                hold.enter(i);
            }

            float red = particle.r;
            float green = particle.g;
            float blue = particle.b;
            float alpha = particle.a;

            try
            {
                this.setEmitterVariables(transition);
                this.setParticleVariables(particle, transition);

                if (adjustFirst)
                {
                    this.colorAdjust.apply(particle, transition);
                }

                for (IComponentParticleRender component : renders)
                {
                    component.render(this, format, particle, builder, matrix, overlay, transition);

                    /* The tint of the effect writes the colour; the change asked by the form goes on top of it, before the quad is written */
                    if (this.colorAdjust != null && !adjustFirst && component instanceof ParticleComponentAppearanceTinting)
                    {
                        this.colorAdjust.apply(particle, transition);
                    }
                }
            }
            finally
            {
                particle.r = red;
                particle.g = green;
                particle.b = blue;
                particle.a = alpha;

                if (hold != null)
                {
                    hold.exit(i);
                }
            }
        }

        MeshData built = builder.build();

        if (built == null)
        {
            return;
        }

        /* The particles mix with what is behind them (a particle with alpha below 1, a soft form seen through them) */
        GlProgram shader = (redraw ? this.colorAdjust.redrawProgram(program) : program).get();

        if (!this.glintPass)
        {
            GlStateManager._enableBlend(0);
            GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
            GlStateManager._disableCull();

            if (this.postMode == 1 && !redraw)
            {
                GlStateManager._blendFuncSeparate(GL11.GL_DST_COLOR, GL11.GL_ZERO, GL11.GL_ZERO, GL11.GL_ONE);
            }
            else if (this.postMode == 2 && !redraw)
            {
                GlStateManager._blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE);
            }
        }

        if (redraw)
        {
            this.colorAdjust.setState();
        }

        try
        {
            ImmediateDraw.draw(built, BBSShaders.pipelineOf(shader), shader, true);
        }
        finally
        {
            if (redraw)
            {
                this.colorAdjust.restoreState();
            }

            if (!this.glintPass)
            {
                GlStateManager._enableCull();
                GlStateManager._disableBlend(0);
            }
        }
    }

    private static boolean hasTint(List<IComponentParticleRender> renders)
    {
        for (IComponentParticleRender component : renders)
        {
            if (component instanceof ParticleComponentAppearanceTinting)
            {
                return true;
            }
        }

        return false;
    }

    /** @return the GL id of the texture the particles draw with (the glint pass reads its alpha to limit itself to the sprite) */
    public int textureId()
    {
        return BBSModClient.getTextures().getTexture(this.texture == null ? this.scheme.texture : this.texture).id;
    }

    private void bindTexture()
    {
        Texture texture = BBSModClient.getTextures().getTexture(this.texture == null ? this.scheme.texture : this.texture);

        BBSModClient.getTextures().bindTexture(texture);
    }

    public void setupCameraProperties(Camera camera)
    {
        this.cYaw = 180 - MathUtils.toDeg(camera.rotation.y);
        this.cPitch = MathUtils.toDeg(camera.rotation.x);
        this.cX = camera.position.x;
        this.cY = camera.position.y;
        this.cZ = camera.position.z;
    }
}
