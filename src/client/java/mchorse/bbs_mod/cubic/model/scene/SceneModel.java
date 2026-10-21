package mchorse.bbs_mod.cubic.model.scene;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.cubic.render.vao.BOBJModelVAO;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.models.scene.ModelScene;
import mchorse.bbs_mod.models.scene.SceneMeshCompiler;
import mchorse.bbs_mod.models.scene.SceneRig;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/** Imported scenes share the native pose/attachment interfaces and draw one primitive per material. */
public final class SceneModel extends BOBJModel
{
    private final ModelScene scene;
    private final SceneRig rig;
    private final List<SceneMeshCompiler.Mesh> meshes = new ArrayList<>();
    private final List<ScenePrimitiveVAO> vaos = new ArrayList<>();
    private final List<Link> textures;
    private final Set<String> shapeNames = new HashSet<>();
    private final Set<Integer> deformingBones = new HashSet<>();
    private final Map<String, ModelScene.Clip> clips = new HashMap<>();

    public SceneModel(ModelScene scene, List<Link> textures)
    {
        this(scene, new SceneRig(scene), textures);
    }

    private SceneModel(ModelScene scene, SceneRig rig, List<Link> textures)
    {
        this(scene, rig, textures, scene.primitives().stream().map(primitive -> SceneMeshCompiler.compile(primitive, scene, rig)).toList());
    }

    private SceneModel(ModelScene scene, SceneRig rig, List<Link> textures, List<SceneMeshCompiler.Mesh> compiled)
    {
        super(rig.armature(), compiled.getFirst().data(), false);
        this.scene = scene;
        this.rig = rig;
        this.textures = List.copyOf(textures);

        for (SceneMeshCompiler.Mesh mesh : compiled)
        {
            this.meshes.add(mesh);
            this.shapeNames.addAll(mesh.morphs().keySet());

            for (int slot = 0; slot < mesh.data().boneIndexData.length; slot++)
            {
                if (mesh.data().weightData[slot] > 0F) this.deformingBones.add(mesh.data().boneIndexData[slot]);
            }
        }

        for (ModelScene.Clip clip : scene.clips()) this.clips.put(clip.name(), clip);
    }

    @Override
    public void setup()
    {
        if (!this.vaos.isEmpty()) return;

        try
        {
            for (SceneMeshCompiler.Mesh mesh : this.meshes) this.vaos.add(new ScenePrimitiveVAO(mesh));
        }
        catch (RuntimeException exception)
        {
            this.delete();
            throw exception;
        }
    }

    @Override
    public BOBJModelVAO getVao()
    {
        return this.vaos.isEmpty() ? null : this.vaos.getFirst();
    }

    @Override
    public boolean boneDeformsMesh(int bone)
    {
        return this.deformingBones.contains(bone);
    }

    @Override
    public Set<String> getShapeKeys()
    {
        return Set.copyOf(this.shapeNames);
    }

    @Override
    public void resetPose()
    {
        super.resetPose();
        this.rig.reset();
    }

    @Override
    public void apply(IEntity target, Animation action, float tick, float blend, float transition, boolean skipInitial)
    {
        ModelScene.Clip clip = this.clips.get(action.id);

        if (clip == null)
        {
            super.apply(target, action, tick, blend, transition, skipInitial);
        }
        else
        {
            this.rig.apply(clip, tick / 20F, blend);
        }
    }

    @Override
    public void postApply(IEntity target, Animation action, float tick, float transition)
    {
        ModelScene.Clip clip = this.clips.get(action.id);
        if (clip == null) super.postApply(target, action, tick, transition);
        else this.rig.applyAdditive(clip, tick / 20F);
    }

    public void render(MatrixStack stack, Supplier<ShaderProgram> shader, Color color, int light, int overlay, StencilMap picking, ShapeKeys shapes)
    {
        this.render(stack, shader, color, light, overlay, picking, shapes, Map.of());
    }

    public void render(MatrixStack stack, Supplier<ShaderProgram> shader, Color color, int light, int overlay, StencilMap picking, ShapeKeys shapes, Map<String, Link> overrides)
    {
        if (this.vaos.isEmpty()) return;
        int texture = RenderSystem.getShaderTexture(0);
        boolean culling = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        stack.push();

        try
        {
            stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180F));
            this.rig.armature().setupMatrices();

            for (int index = 0; index < this.meshes.size(); index++)
            {
                SceneMeshCompiler.Mesh mesh = this.meshes.get(index);
                ScenePrimitiveVAO vao = this.vaos.get(index);
                SceneMeshCompiler.updatePalette(mesh, this.scene, this.rig);
                vao.morph(shapes, this.rig.weights(mesh.source().node()));
                vao.updateMesh(picking);
                int material = mesh.source().material();

                if (material >= 0)
                {
                    BBSModClient.getTextures().bindTexture(this.textures.get(material));
                    if (this.scene.materials().get(material).doubleSided()) RenderSystem.disableCull();
                    else if (culling) RenderSystem.enableCull();
                }
                else
                {
                    RenderSystem.setShaderTexture(0, texture);
                }

                Link nodeTexture = overrides.get(this.rig.bone(mesh.source().node()).name);
                if (nodeTexture != null) BBSModClient.getTextures().bindTexture(nodeTexture);
                vao.render(shader.get(), stack, color.r, color.g, color.b, color.a, picking, light, overlay, overrides);
            }
        }
        finally
        {
            stack.pop();
            RenderSystem.setShaderTexture(0, texture);
            if (culling) RenderSystem.enableCull();
            else RenderSystem.disableCull();
        }
    }

    @Override
    public void delete()
    {
        for (ScenePrimitiveVAO vao : this.vaos) vao.delete();
        this.vaos.clear();
    }
}
