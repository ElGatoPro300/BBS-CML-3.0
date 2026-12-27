package mchorse.bbs_mod.cubic.model.scene;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.bobj.BOBJMeshPart;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.cubic.render.vao.BOBJModelVAO;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.effects.pbr.render.FormPbrBinder;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.renderers.model.SoftFaceReplay;
import mchorse.bbs_mod.forms.renderers.outline.OutlineCubeMarking;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.models.scene.MaterialDrawSettings;
import mchorse.bbs_mod.models.scene.ModelScene;
import mchorse.bbs_mod.models.scene.SceneMeshCompiler;
import mchorse.bbs_mod.models.scene.SceneRig;
import mchorse.bbs_mod.modifiers.material.MaterialCulling;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.iris.MaterialUniformScope;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

import org.joml.Matrix4f;

import com.mojang.blaze3d.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Imported scenes share the native pose/attachment interfaces and draw one primitive per material. */
public final class SceneModel extends BOBJModel
{
    /** What a primitive is drawn with in this frame. */
    private record Part(ScenePrimitiveVAO vao, int material, String materialName, String boneName, MaterialDrawSettings.Entry entry, Link texture, boolean culls, boolean mirrored)
    {}

    private final ModelScene scene;
    private final SceneRig rig;
    private final List<SceneMeshCompiler.Mesh> meshes = new ArrayList<>();
    private final List<ScenePrimitiveVAO> vaos = new ArrayList<>();
    private final List<BOBJMeshPart> parts = new ArrayList<>();
    private final List<Link> textures;
    private final Set<String> shapeNames = new HashSet<>();
    private final Set<Integer> deformingBones = new HashSet<>();
    private final Map<String, ModelScene.Clip> clips = new HashMap<>();
    private final List<String> materialNames = new ArrayList<>();
    private final Set<Integer> emissiveMaterials = new HashSet<>();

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

        Set<String> used = new HashSet<>();
        for (int index = 0; index < scene.materials().size(); index++)
        {
            String name = scene.materials().get(index).name();
            String unique = name;
            int suffix = 2;
            while (!used.add(unique)) unique = name + "#" + suffix++;
            this.materialNames.add(unique);
            Link texture = this.textures.get(index);
            if (texture.source.equals(Link.ASSETS) && texture.path.startsWith("textures/model_cache/")
                && BBSMod.getAssetsPath(texture.path.substring(0, texture.path.length() - 4) + "_e.png").isFile())
            {
                this.emissiveMaterials.add(index);
            }
        }

        Matrix4f[] open = SceneMeshCompiler.openNodes(scene, rig);

        for (SceneMeshCompiler.Mesh mesh : compiled)
        {
            Matrix4f[] rest = SceneMeshCompiler.restPalette(mesh, scene, rig, null);

            this.meshes.add(mesh);
            this.parts.add(new BOBJMeshPart(mesh.data(), mesh.data().mesh.armature, mesh.bindPositions(), mesh.bindNormals(), rest,
                open == null ? rest : SceneMeshCompiler.restPalette(mesh, scene, rig, open)));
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
            for (int index = 0; index < this.meshes.size(); index++) this.vaos.add(new ScenePrimitiveVAO(this.meshes.get(index), this.parts.get(index), this.vaos));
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
    public List<BOBJMeshPart> getMeshParts()
    {
        return Collections.unmodifiableList(this.parts);
    }

    @Override
    public int shapeMeshes(ShapeKeys keys)
    {
        int version = 0;

        for (int index = 0; index < this.vaos.size(); index++)
        {
            ScenePrimitiveVAO vao = this.vaos.get(index);

            vao.morph(keys, this.rig.weights(this.meshes.get(index).source().node()));
            version += vao.getShapeVersion();
        }

        return version;
    }

    @Override
    public void poseMeshes()
    {
        super.poseMeshes();

        for (SceneMeshCompiler.Mesh mesh : this.meshes) SceneMeshCompiler.updatePalette(mesh, this.scene, this.rig);
    }

    @Override
    public List<BOBJModelVAO> getVaos()
    {
        return new ArrayList<>(this.vaos);
    }

    public Runnable snapshotMorphs(Runnable draw)
    {
        Consumer<Runnable> snapshot = this.captureMorphs();

        return () -> snapshot.accept(draw);
    }

    /** @return what runs a draw with the weights the animation gives the shape keys now */
    public Consumer<Runnable> captureMorphs()
    {
        float[][] snapshot = this.rig.captureWeights();
        return (draw) ->
        {
            float[][] previous = this.rig.captureWeights();
            this.rig.restoreWeights(snapshot);
            try { draw.run(); }
            finally { this.rig.restoreWeights(previous); }
        };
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

    /** The scene as it was read, for who needs its geometry at rest. */
    /** @return the name of the bone that stands for a node of the scene, the one the poses and the matrices of the bones know it by */
    public String getNodeBoneName(int node)
    {
        return this.rig.bone(node).name;
    }

    public ModelScene getScene()
    {
        return this.scene;
    }

    /** The name the material of an index has here: the one of the file, told apart when two share it. */
    public String getSceneMaterialName(int index)
    {
        return this.materialNames.get(index);
    }

    public List<String> getMaterialNames()
    {
        return this.scene.primitives().stream().map(ModelScene.Primitive::material).filter(index -> index >= 0)
            .distinct().map(this.materialNames::get).toList();
    }

    public Link getMaterialTexture(String name)
    {
        int index = this.materialNames.indexOf(name);
        return index < 0 ? null : this.textures.get(index);
    }

    /** @return the image each mesh is drawn with, in their order, or {@code null} for the texture that is bound; the arguments are the ones of the draw */
    public List<Link> getMeshImages(Map<String, Link> overrides, boolean originalMaterials, MaterialDrawSettings settings)
    {
        List<Link> images = new ArrayList<>();

        for (SceneMeshCompiler.Mesh mesh : this.meshes) images.add(this.imageOf(mesh, overrides, originalMaterials, settings));

        return images;
    }

    /** The texture a form gives the node, then the one it gives the material, then the material's own, then the one of the form. */
    private Link imageOf(SceneMeshCompiler.Mesh mesh, Map<String, Link> overrides, boolean originalMaterials, MaterialDrawSettings settings)
    {
        Link node = overrides.get(this.rig.bone(mesh.source().node()).name);

        if (node != null) return node;

        int material = mesh.source().material();
        Link chosen = material < 0 ? null : settings.get(this.materialNames.get(material)).texture();

        if (chosen != null) return chosen;

        return material >= 0 && originalMaterials ? this.textures.get(material) : settings.baseTexture();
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

    public void render(MatrixStack stack, ShaderProgram shader, Color color, int light, int overlay, StencilMap picking, ShapeKeys shapes)
    {
        this.render(stack, shader, color, light, overlay, picking, shapes, Map.of());
    }

    public void render(MatrixStack stack, ShaderProgram shader, Color color, int light, int overlay, StencilMap picking, ShapeKeys shapes, Map<String, Link> overrides)
    {
        this.render(stack, () -> shader, color, light, overlay, picking, shapes, overrides, true, MaterialDrawSettings.defaults());
    }

    public void render(MatrixStack stack, Supplier<ShaderProgram> shader, Color color, int light, int overlay, StencilMap picking, ShapeKeys shapes,
                       Map<String, Link> overrides, boolean originalMaterials, MaterialDrawSettings settings)
    {
        if (this.vaos.isEmpty()) return;
        int texture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        boolean culling = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        /* The marks of a pick or of an outline, the glint and the shadows do not blend a part over another */
        boolean blends = picking == null && !GlintModelPass.isDrawingLayer() && !GlintModelPass.isDrawing(shader) && !OutlineCubeMarking.active() && !BBSRendering.isIrisShadowPass();
        List<Part> translucent = new ArrayList<>();
        stack.push();

        try
        {
            stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180F));
            this.rig.armature().setupMatrices();
            boolean flip = SoftFaceReplay.flipsWinding(BBSRendering.getModelViewMatrix(), stack.peek().getPositionMatrix());

            for (int index = 0; index < this.meshes.size(); index++)
            {
                SceneMeshCompiler.Mesh mesh = this.meshes.get(index);
                ScenePrimitiveVAO vao = this.vaos.get(index);
                SceneMeshCompiler.updatePalette(mesh, this.scene, this.rig);
                vao.morph(shapes, this.rig.weights(mesh.source().node()));
                vao.updateMesh(picking);

                Part part = this.part(mesh, vao, culling, overrides, originalMaterials, settings);

                /* A translucent part writes depth: drawn before the rest it would hide what is behind it */
                if (blends && (color.a * vao.updateVertexAlpha() < 1F || !overrides.isEmpty() || !isOpaque(part, texture)))
                {
                    translucent.add(part);
                }
                else
                {
                    this.draw(part, stack, shader, color, light, overlay, picking, overrides, originalMaterials, settings, texture);
                }
            }

            boolean paired = SoftFaceReplay.isSorting() || settings.table() != null && settings.table().hasCulling();

            /* The far faces of all the two-sided ones, then the near faces, unless something else already chose the faces */
            for (Part part : translucent)
            {
                if (!paired && !part.culls)
                {
                    SoftFaceReplay.single(true, flip ^ part.mirrored, () -> this.draw(part, stack, shader, color, light, overlay, picking, overrides, originalMaterials, settings, texture));
                }
            }

            for (Part part : translucent)
            {
                Runnable draw = () -> this.draw(part, stack, shader, color, light, overlay, picking, overrides, originalMaterials, settings, texture);

                if (paired || part.culls) draw.run();
                else SoftFaceReplay.single(false, flip ^ part.mirrored, draw);
            }
        }
        finally
        {
            stack.pop();
            GlStateManager._bindTexture(texture);
            if (culling) GlStateManager._enableCull();
            else GlStateManager._disableCull();
        }
    }

    private Part part(SceneMeshCompiler.Mesh mesh, ScenePrimitiveVAO vao, boolean culling, Map<String, Link> overrides, boolean originalMaterials, MaterialDrawSettings settings)
    {
        int material = mesh.source().material();
        String materialName = material < 0 ? "" : this.materialNames.get(material);
        String boneName = this.rig.bone(mesh.source().node()).name;
        MaterialDrawSettings.Entry entry = material < 0 ? new MaterialDrawSettings.Entry(null, settings.normal(), settings.specular()) : settings.get(materialName);
        Link activeTexture = this.imageOf(mesh, overrides, originalMaterials, settings);

        boolean modelCulls = !(material >= 0 && this.scene.materials().get(material).doubleSided() || !culling);
        MaterialCulling override = settings.table() == null ? MaterialCulling.MODEL : settings.table().resolveCulling(materialName, boneName);
        boolean mirrored = mesh.data().boneIndexData.length > 0 && mesh.data().mesh.armature.matrices[mesh.data().boneIndexData[0]].determinant() < 0F;

        return new Part(vao, material, materialName, boneName, entry, activeTexture, override.resolve(modelCulls), mirrored);
    }

    private static boolean isOpaque(Part part, int texture)
    {
        return Texture.isWithoutTranslucency(part.texture == null ? texture : BBSModClient.getTextures().getTexture(part.texture).id);
    }

    private void draw(Part part, MatrixStack stack, Supplier<ShaderProgram> shader, Color color, int light, int overlay, StencilMap picking,
                      Map<String, Link> overrides, boolean originalMaterials, MaterialDrawSettings settings, int texture)
    {
        /* A glint keeps its pattern: the image of the mesh cuts it */
        boolean glint = GlintModelPass.isDrawing(shader);

        if (part.texture != null && !glint)
        {
            FormPbrBinder.bindTexture(part.texture, settings.table(), settings.tableOwner(), part.materialName, part.boneName);
        }
        else
        {
            ShaderDrawScope.setShaderTexture(0, texture);
        }

        /* In a pass of the far or the near faces the culling is the one of the pass */
        if (!SoftFaceReplay.isSorting())
        {
            if (part.culls) GlStateManager._enableCull();
            else GlStateManager._disableCull();
        }

        ShaderProgram program = shader.get();
        try (MaterialUniformScope uniforms = new MaterialUniformScope(program, part.entry.normal(), part.entry.specular()))
        {
            GlintModelPass.withCut(glint ? part.texture : null, () -> part.vao.render(program, stack, color.r, color.g, color.b, color.a, picking, light, overlay, overrides));
        }

        if (this.emissiveMaterials.contains(part.material) && picking == null && !BBSRendering.isIrisShadersEnabled() && program == BBSShaders.getModel()
            && originalMaterials && part.entry.texture() == null && overrides.isEmpty())
        {
            float[] emission = this.scene.materials().get(part.material).surface().emission();
            if (emission[0] > 0F || emission[1] > 0F || emission[2] > 0F)
            {
                SceneEmissionPass.draw(part.vao, this.textures.get(part.material), stack, color, light, overlay);
            }
        }
    }

    @Override
    public void delete()
    {
        for (ScenePrimitiveVAO vao : this.vaos) vao.delete();
        this.vaos.clear();
    }
}
