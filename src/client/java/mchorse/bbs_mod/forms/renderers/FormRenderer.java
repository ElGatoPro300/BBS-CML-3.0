package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.shadow.ShadowCasters;
import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.effects.color.render.FormColorDraw;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.settings.values.core.ValueTransform;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.keys.KeyCodes;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.interps.Lerps;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Hand;

import org.joml.Matrix3x2f;
import org.joml.Matrix4f;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import java.util.Collections;
import java.util.List;

public abstract class FormRenderer <T extends Form>
{
    protected T form;

    public FormRenderer(T form)
    {
        this.form = form;
    }

    public T getForm()
    {
        return this.form;
    }

    public boolean supportsColorEffects()
    {
        return true;
    }

    public List<String> getBones()
    {
        return Collections.emptyList();
    }

    public final void renderUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        if (this.requires3DUIPass())
        {
            this.render3DInUI(context, x1, y1, x2, y2);
        }
        else
        {
            this.renderInUI(context, x1, y1, x2, y2);
        }

        FontRenderer font = context.batcher.getFont();
        String name = this.form.name.get();

        if (!name.isEmpty())
        {
            name = font.limitToWidth(name, x2 - x1 - 3);

            int w = font.getWidth(name);

            context.batcher.textCard(name, (x2 + x1 - w) / 2, y1 + 6, Colors.WHITE, Colors.ACTIVE | Colors.A50);
        }

        int keybind = this.form.hotkey.get();

        if (keybind > 0)
        {
            name = KeyCodes.getName(keybind);
            name = font.limitToWidth(name, x2 - x1 - 3);

            int w = font.getWidth(name);

            context.batcher.textCard(name, (x2 + x1 - w) / 2, y2 - 6 - font.getHeight(), Colors.WHITE, Colors.A50);
        }
    }

    protected boolean requires3DUIPass()
    {
        return true;
    }

    private void render3DInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        context.batcher.flush();
        GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);

        context.batcher.getContext().enableScissor(x1, y1, x2, y2);
        context.batcher.applyScissor();
        Matrix3x2f gui = context.batcher.getContext().getMatrices();
        RenderSystem.getModelViewStack().pushMatrix();
        RenderSystem.getModelViewStack().mul(new Matrix4f(
            gui.m00(), gui.m01(), 0F, 0F,
            gui.m10(), gui.m11(), 0F, 0F,
            0F, 0F, 1F, 0F,
            gui.m20(), gui.m21(), 0F, 1F));

        try (RenderPassState state = new RenderPassState())
        {
            BBSRendering.setupGuiEntityDiffuseLighting();
            this.renderInUI(context, x1, y1, x2, y2);
        }
        finally
        {
            RenderSystem.getModelViewStack().popMatrix();
            context.batcher.getContext().disableScissor();
            BBSRendering.restoreGuiRenderState();
        }

        context.batcher.flush();
        GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);

    }

    protected abstract void renderInUI(UIContext context, int x1, int y1, int x2, int y2);

    public boolean renderArm(MatrixStack matrices, int light, AbstractClientPlayerEntity player, Hand hand)
    {
        return false;
    }

    public final void render(FormRenderingContext context)
    {
        if (BBSRendering.shouldSkipFormInShadowPass(this.form.shaderShadow.get()))
        {
            return;
        }

        this.form.applyStates(context.transition);

        int light = context.light;
        boolean visible = this.form.visible.get();

        if (!visible)
        {
            return;
        }

        boolean isPicking = context.stencilMap != null;
        ShadowCasters shadowCasters = BBSModClient.getShadowCasters();
        boolean shadowCaster = BBSRendering.isIrisShadowPass();

        context.stack.push();
        this.applyTransforms(context.stack, false, context.getTransition());

        float lf = 1F - MathUtils.clamp(this.form.lighting.get(), 0F, 1F);
        int u = context.light & '\uffff';
        int v = context.light >> 16 & '\uffff';

        u = (int) Lerps.lerp(u, LightmapTextureManager.MAX_BLOCK_LIGHT_COORDINATE, lf);
        context.light = u | v << 16;

        /* While a form is drawn into the shadow map the shadow programs know the fragment is a BBS caster. */
        if (shadowCaster)
        {
            shadowCasters.enter();
        }

        try (ModelOutlineRenderer.Scope outline = ModelOutlineRenderer.get().begin(this.form, context.ui, isPicking))
        {
            ColorEffects effects = this.form instanceof ModelForm ? ColorEffects.DEFAULT : this.form.colorEffects.get();
            new FormColorDraw(effects, context.stack, isPicking).run(() -> this.render3D(context));

            if (isPicking)
            {
                this.updateStencilMap(context);
            }

            this.renderBodyParts(context);
        }
        finally
        {
            if (shadowCaster)
            {
                shadowCasters.exit();
            }
        }

        context.stack.pop();

        context.light = light;

        this.form.unapplyStates();
    }

    protected void applyTransforms(MatrixStack stack, boolean origin, float transition)
    {
        Transform transform = this.createTransform();

        if (origin)
        {
            stack.translate(transform.translate.x, transform.translate.y, transform.translate.z);

            if (transform.pivot.x != 0F || transform.pivot.y != 0F || transform.pivot.z != 0F)
            {
                stack.translate(transform.pivot.x, transform.pivot.y, transform.pivot.z);
            }
        }
        else
        {
            MatrixStackUtils.applyTransform(stack, transform);
        }
    }

    protected void applyTransforms(Matrix4f matrix, float transition)
    {
        matrix.mul(this.createTransform().createMatrix());
    }

    protected Transform createTransform()
    {
        Transform transform = new Transform();

        transform.copy(this.form.transform.get());
        this.applyTransform(transform, this.form.transformOverlay.get());

        for (ValueTransform t : this.form.additionalTransforms)
        {
            this.applyTransform(transform, t.get());
        }

        return transform;
    }

    private void applyTransform(Transform transform, Transform overlay)
    {
        transform.translate.add(overlay.translate);
        transform.scale.add(overlay.scale).sub(1, 1, 1);
        transform.addRotation(overlay);
        transform.pivot.add(overlay.pivot);
    }

    protected RenderPipeline getPipeline(FormRenderingContext context, RenderPipeline normal, RenderPipeline picking, ShaderProgram pickingProgram)
    {
        if (context.isPicking())
        {
            if (pickingProgram != null)
            {
                this.setupTarget(context, pickingProgram);
            }

            return picking;
        }

        return normal;
    }

    protected void setupTarget(FormRenderingContext context, ShaderProgram program)
    {
        if (program != null && program.getGlRef() > 0)
        {
            BBSShaders.withProgram(program, prog ->
            {
                int location = GL20.glGetUniformLocation(prog.getGlRef(), "Target");

                if (location >= 0)
                {
                    GL20.glUniform1i(location, context.getPickingIndex());
                }
            });
        }
    }

    protected void updateStencilMap(FormRenderingContext context)
    {
        context.stencilMap.addPicking(this.form);
    }

    protected void render3D(FormRenderingContext context)
    {}

    public void renderBodyParts(FormRenderingContext context)
    {
        for (BodyPart part : this.form.parts.getAllTyped())
        {
            this.renderBodyPart(part, context);
        }
    }

    public void renderBodyPart(BodyPart part, FormRenderingContext context)
    {
        IEntity oldEntity = context.entity;

        try
        {
            context.entity = part.useTarget.get() ? oldEntity : part.getEntity();
            if (part.getForm() != null)
            {
                context.stack.push();
                try
                {
                    MatrixStackUtils.applyTransform(context.stack, part.transform.get());
                    FormUtilsClient.render(part.getForm(), context);
                }
                finally
                {
                    context.stack.pop();
                }
            }
        }
        finally
        {
            context.entity = oldEntity;
        }
    }

    public MatrixCache collectMatrices(IEntity entity, float transition)
    {
        MatrixCache map = new MatrixCache();
        MatrixStack stack = new MatrixStack();

        this.collectMatrices(entity, stack, map, "", transition);

        return map;
    }

    public void collectMatrices(IEntity entity, MatrixStack stack, MatrixCache matrices, String prefix, float transition)
    {
        Matrix4f mm = new Matrix4f();
        Matrix4f oo = new Matrix4f();

        stack.push();
        this.applyTransforms(stack, true, transition);
        oo.set(stack.peek().getPositionMatrix());
        stack.pop();

        stack.push();
        this.applyTransforms(stack, false, transition);
        mm.set(stack.peek().getPositionMatrix());

        matrices.put(prefix, mm, oo);

        int i = 0;

        for (BodyPart part : this.form.parts.getAllTyped())
        {
            Form form = part.getForm();

            if (form != null)
            {
                stack.push();
                MatrixStackUtils.applyTransform(stack, part.transform.get());

                FormUtilsClient.getRenderer(form).collectMatrices(entity, stack, matrices, StringUtils.combinePaths(prefix, String.valueOf(i)), transition);

                stack.pop();
            }

            i += 1;
        }

        stack.pop();
    }
}
