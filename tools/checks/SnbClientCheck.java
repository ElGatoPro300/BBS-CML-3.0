import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.animation.Animations;
import mchorse.bbs_mod.cubic.model.ModelManager;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.cubic.model.loaders.CubicModelLoader;
import mchorse.bbs_mod.cubic.model.scene.SceneModel;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.FormMaterial;
import mchorse.bbs_mod.forms.forms.utils.ValueMaterials;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.models.scene.MaterialDrawSettings;
import mchorse.bbs_mod.models.scene.ModelScene;
import mchorse.bbs_mod.resources.AssetProvider;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.UIFormUndoHandler;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIModelMaterials;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.resources.Pixels;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.ShaderRenderingPipeline;
import net.irisshaders.iris.pipeline.programs.ShaderKey;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.stb.STBImageWrite;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

/** Actual client material draws, persisted tracks, packaged armor and the user's Fortnite sample. */
public final class SnbClientCheck implements BBSAddonMod
{
    private static final Link RED = Link.bbs("__snb/red.png");
    private static final Link GREEN = Link.bbs("__snb/green.png");
    private static final Link BLUE = Link.bbs("__snb/blue.png");
    private boolean tested;

    private static void require(boolean condition, String message)
    {
        if (!condition) throw new AssertionError(message);
    }

    private static void texture(Link link, int argb)
    {
        Pixels pixels = Pixels.fromSize(2, 2);
        try
        {
            for (int index = 0; index < 4; index++) pixels.setColor(index, new Color().set(argb));
            pixels.rewindBuffer();
            Texture texture = new Texture();
            GlStateManager._bindTexture(texture.id);
            texture.setFilter(GL11.GL_NEAREST);
            texture.uploadTexture(pixels);
            BBSModClient.getTextures().textures.put(link, texture);
        }
        finally { pixels.delete(); }
    }

    private static SceneModel synthetic()
    {
        ModelScene.Material material = new ModelScene.Material("red",null,null,null,new float[]{1F,1F,1F,1F},true,"OPAQUE",0.5F,0F,1F);
        ModelScene.Primitive first = primitive(-0.9F, 0);
        ModelScene.Primitive second = primitive(0.1F, 1);
        ModelScene scene = new ModelScene(List.of(new ModelScene.Node("mesh",-1,new Matrix4f(),new float[0])),List.of(first,second),List.of(),List.of(material,material),List.of());
        return new SceneModel(scene, List.of(RED, GREEN));
    }

    private static ModelScene.Primitive primitive(float x, int material)
    {
        return new ModelScene.Primitive(0,-1,material,new float[]{x,-0.5F,0F,x+0.8F,-0.5F,0F,x+0.4F,0.5F,0F},
            new float[0],new float[6],new int[]{0,1,2},new int[12],new float[12],Map.of());
    }

    private static int[] draw(ModelInstance instance, boolean originals, MaterialDrawSettings settings, String capture, boolean real) throws Exception
    {
        SimpleFramebuffer target = new SimpleFramebuffer(512,512,true,false);
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorter sorting = RenderSystem.getVertexSorting();
        try (RenderPassState state = new RenderPassState())
        {
            target.setClearColor(0F,0F,0F,0F);
            target.clear(false);
            target.beginWrite(true);
            RenderSystem.disableScissor();
            RenderSystem.disableCull();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setProjectionMatrix(real ? new Matrix4f().setOrtho(-1.2F,1.2F,-0.1F,2.3F,-10F,10F) : new Matrix4f(), VertexSorter.BY_Z);
            RenderSystem.getModelViewStack().pushMatrix();
            RenderSystem.getModelViewStack().identity();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setShaderLights(new Vector3f(0F,1F,1F).normalize(),new Vector3f(0F,1F,1F).normalize());
            RenderSystem.setShaderFogStart(1000F);
            RenderSystem.setShaderFogEnd(2000F);
            BBSModClient.getTextures().bindTexture(BLUE);
            instance.model.resetPose();
            if (instance.model instanceof BOBJModel bobj && bobj.getArmor() != null)
            {
                if (bobj.getArmature().bones.containsKey("low_left_arm")) bobj.getArmature().bones.get("low_left_arm").transform.rotate.x = (float) Math.PI / 2F;
                if (bobj.getArmature().bones.containsKey("low_left_leg")) bobj.getArmature().bones.get("low_left_leg").transform.rotate.x = (float) Math.PI / 2F;
            }
            instance.render(new MatrixStack(), () -> BBSShaders.getSurfaceEmission(false), Color.white(),0xF000F0,0,null,null,Map.of(),originals,settings);
            if (instance.model instanceof BOBJModel bobj && bobj.getArmor() != null)
            {
                StubEntity equipped = new StubEntity()
                {
                    @Override
                    public ItemStack getEquipmentStack(EquipmentSlot slot)
                    {
                        return new ItemStack(switch (slot)
                        {
                            case HEAD -> Items.DIAMOND_HELMET;
                            case CHEST -> Items.DIAMOND_CHESTPLATE;
                            case LEGS -> Items.DIAMOND_LEGGINGS;
                            case FEET -> Items.DIAMOND_BOOTS;
                            default -> Items.AIR;
                        });
                    }
                };
                bobj.getArmor().render(equipped, new MatrixStack(), () -> BBSShaders.getSurfaceEmission(false), Color.white(),1F,0xF000F0,0);
            }
            ByteBuffer pixels = BufferUtils.createByteBuffer(512*512*4);
            GL11.glReadPixels(0,0,512,512,GL11.GL_RGBA,GL11.GL_UNSIGNED_BYTE,pixels);
            int[] colors = new int[4];
            for (int index = 0; index < 512*512; index++)
            {
                int r = Byte.toUnsignedInt(pixels.get(index*4));
                int g = Byte.toUnsignedInt(pixels.get(index*4+1));
                int b = Byte.toUnsignedInt(pixels.get(index*4+2));
                if (r > 30 && r > 2*g && r > 2*b) colors[0]++;
                if (g > 30 && g > 2*r && g > 2*b) colors[1]++;
                if (b > 30 && b > 2*r && b > 2*g) colors[2]++;
                if (Byte.toUnsignedInt(pixels.get(index*4+3)) > 20) colors[3]++;
            }
            if (capture != null)
            {
                Path path = Path.of("../build/snb-check/"+capture+".png").toAbsolutePath();
                Files.createDirectories(path.getParent());
                STBImageWrite.stbi_flip_vertically_on_write(true);
                STBImageWrite.stbi_write_png(path.toString(),512,512,4,pixels,512*4);
                STBImageWrite.stbi_flip_vertically_on_write(false);
            }
            require(GL11.glGetError() == 0,"OpenGL error drawing "+instance.id);
            return colors;
        }
        finally
        {
            RenderSystem.getModelViewStack().popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(projection,sorting);
            target.delete();
        }
    }

    private static void tracks()
    {
        ModelForm form = new ModelForm();
        String name = "body/metal:skin";
        FormMaterial material = form.materials.ensure(name);
        material.texture.set(RED);
        String path = FormUtils.getPropertyPath(material.texture);
        require(path.equals("materials/"+ValueMaterials.key(name)+"/texture"),"Material path");
        require(FormUtils.getProperty(form,path) == material.texture,"Material property resolution");
        FormProperties properties = new FormProperties("tracks");
        KeyframeChannel texture = properties.getOrCreate(form,path);
        texture.insert(0F,GREEN);
        KeyframeChannel normal = properties.getOrCreate(form,FormUtils.getPropertyPath(material.normal));
        normal.insert(0F,0.25F);
        FormProperties reopened = new FormProperties("tracks");
        reopened.fromData(properties.toData());
        reopened.applyProperties(form,0F);
        require(material.texture.get().equals(GREEN) && material.normal.get() == 0.25F,"Material track sampling");
        MaterialDrawSettings snapshot = MaterialDrawSettings.capture(form);
        reopened.resetProperties(form);
        require(material.texture.get().equals(RED) && snapshot.get(name).texture().equals(GREEN),"Deferred snapshot or reset");
        ModelForm saved = new ModelForm();
        saved.fromData(form.toData());
        require(saved.materials.material(name).texture.get().equals(RED),"Form material save/reload");
        require(snapshot.get(name).normal() == 0.25F,"PBR sample lost");
        System.out.println("PASS: material form persistence, texture/PBR replay channels, runtime reset and immutable deferred settings");
    }

    private static void undo()
    {
        ValueGroup root = new ValueGroup("");
        ValueMaterials materials = new ValueMaterials("materials");
        root.add(materials);
        FormMaterial material = materials.ensure("body/skin");
        UIBaseMenu menu = new UIBaseMenu() {};
        UIElement element = new UIElement();
        menu.getRoot().add(element);
        UIFormUndoHandler history = new UIFormUndoHandler(element);
        root.preCallback(history::handlePreValues);
        material.texture.set(RED);
        history.submitUndo();
        require(history.getUndoManager().undo(root) && material.texture.get() == null, "Material texture undo");
        require(history.getUndoManager().redo(root) && material.texture.get().equals(RED), "Material texture redo");
        history.getUndoManager().markLastUndoNoMerging();
        material.reset();
        history.submitUndo();
        require(material.texture.get() == null, "Material reset");
        require(history.getUndoManager().undo(root) && material.texture.get().equals(RED), "Material reset undo");
        require(history.getUndoManager().redo(root) && material.texture.get() == null, "Material reset redo retained the old texture");
        System.out.println("PASS: actual material texture and reset undo/redo history");
    }

    private static int visible(int x, int y, int width, int height)
    {
        ByteBuffer pixels = BufferUtils.createByteBuffer(width * height * 4);
        GL11.glReadPixels(x, y, width, height, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
        int count = 0;
        for (int index = 0; index < width * height; index++) if (Byte.toUnsignedInt(pixels.get(index * 4 + 3)) > 10) count++;
        return count;
    }

    private static void ui(DrawContext draw, ModelManager manager) throws Exception
    {
        ModelInstance model = manager.models.get("emoticons/Fortnite_Vi_Arctic");
        BBSModClient.getModels().models.put(model.id, model);
        ModelForm first = new ModelForm();
        first.model.set(model.id);
        ModelForm second = new ModelForm();
        second.model.set(model.id);
        UIBaseMenu menu = new UIBaseMenu() {};
        UIRenderingContext rendering = new UIRenderingContext(draw);
        menu.context.setup(rendering);
        menu.resize(1000, 800);
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorter sorting = RenderSystem.getVertexSorting();
        SimpleFramebuffer target = new SimpleFramebuffer(1000, 800, true, false);
        String language = BBSModClient.getLanguageKey();
        try (RenderPassState state = new RenderPassState())
        {
            draw.draw();
            target.setClearColor(0F, 0F, 0F, 0F);
            target.clear(false);
            target.beginWrite(true);
            RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0F, 1000F, 800F, 0F, 1000F, 21000F), VertexSorter.BY_Z);
            draw.getMatrices().push();
            draw.getMatrices().peek().getPositionMatrix().identity().translate(0F, 0F, -10000F);
            BBSModClient.getTextures().getModelPreviews().clear();
            BBSModClient.getTextures().getModelPreviews().beginFrame();
            FormUtilsClient.renderUI(first, menu.context, 400, 20, 680, 500);
            FormUtilsClient.renderUI(second, menu.context, 700, 20, 980, 500);
            draw.draw();
            require(visible(400, 300, 280, 480) > 100, "Cached model card is blank or cropped incorrectly");
            require(visible(700, 300, 280, 480) == 0, "More than one new card was baked in one frame");
            BBSModClient.getTextures().getModelPreviews().beginFrame();
            FormUtilsClient.renderUI(first, menu.context, 400, 20, 680, 500);
            FormUtilsClient.renderUI(second, menu.context, 700, 20, 980, 500);
            draw.draw();
            require(visible(700, 300, 280, 480) > 100, "Second cached card never became ready");
            for (String locale : List.of("en_us","es_es","ar_ar","az_az","de_de","fa_ir","fr_fr","he_il","hu_hu","id_id","ko_kr","pl_pl","pt_br","pt_pt","ru_ru","th_th","tr_tr","uk_ua","ur_pk","vi_vn","zh_cn","zh_tw"))
            {
                BBSModClient.reloadLanguage(locale);
                require(!UIKeys.MODEL_MATERIALS.get().contains("bbs.ui.") && !UIKeys.MODEL_MATERIAL_NORMAL.get().contains("?")
                    && !UIKeys.MODEL_MATERIAL_SPECULAR.get().contains("bbs.ui."), "Material localization: " + locale);
                if (!List.of("en_us", "es_es", "zh_cn").contains(locale)) continue;
                target.clear(false);
                target.beginWrite(true);
                FormUtilsClient.renderUI(first, menu.context, 400, 20, 680, 500);
                FormUtilsClient.renderUI(second, menu.context, 700, 20, 980, 500);
                UIModelMaterials controls = new UIModelMaterials();
                controls.setForm(first, model);
                controls.relative(menu.getRoot()).set(16, 16, 360, 768);
                menu.main.removeAll();
                menu.main.add(controls);
                menu.resize(1000, 800);
                menu.renderMenu(rendering, -100, -100);
                draw.draw();
                ByteBuffer pixels = BufferUtils.createByteBuffer(1000 * 800 * 4);
                GL11.glReadPixels(0, 0, 1000, 800, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
                STBImageWrite.stbi_flip_vertically_on_write(true);
                STBImageWrite.stbi_write_png(Path.of("../build/snb-check/ui-" + locale + ".png").toString(), 1000, 800, 4, pixels, 4000);
                STBImageWrite.stbi_flip_vertically_on_write(false);
            }
            require(GL11.glGetError() == 0, "OpenGL state error in material controls/card cache");
            System.out.println("PASS: visible cached model cards, one-bake frame budget, material UI and 22 live language switches");
        }
        finally
        {
            draw.getMatrices().pop();
            RenderSystem.setProjectionMatrix(projection, sorting);
            BBSModClient.reloadLanguage(language);
            target.delete();
            BBSModClient.getTextures().getModelPreviews().clear();
        }
    }

    private static String embedded(int color) throws Exception
    {
        BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, color);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(image, "png", bytes);
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(bytes.toByteArray());
    }

    private static void legacy() throws Exception
    {
        Link folder = Link.assets("models/__snb_legacy");
        Link source = folder.combine("model.bbs.json");
        String mesh = "{\"material\":\"%s\",\"vertices\":[%s],\"uvs\":[0,0,1,0,0.5,1]}";
        String first = mesh.formatted("red", "-14,-8,0,-2,-8,0,-8,8,0");
        String second = mesh.formatted("green", "2,-8,0,14,-8,0,8,8,0");
        String json = "{\"model\":{\"texture\":[1,1],\"groups\":{\"body\":{\"meshes\":[" + first + "," + second
            + "]}}},\"textures\":[{\"name\":\"red\",\"source\":\"" + embedded(0xFFFF0000)
            + "\"},{\"name\":\"green\",\"source\":\"" + embedded(0xFF00FF00) + "\"}]}";
        AssetProvider provider = new AssetProvider()
        {
            @Override
            public InputStream getAsset(Link link) throws IOException
            {
                if (!source.equals(link)) throw new IOException("Fixture resource missing: " + link);
                return new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8));
            }
            @Override
            public Collection<Link> getLinksFromPath(Link link, boolean recursive)
            {
                return List.of(source);
            }
        };
        ModelManager manager = new ModelManager(provider);
        ModelInstance instance = new CubicModelLoader().load("__snb_legacy", manager, folder, List.of(source), new MapType());
        require(instance != null && instance.getMaterialNames().size() == 2, "Legacy material descriptors missing");
        instance.setup();
        try
        {
            require(instance.materialOwners.size() == 2, "Legacy logical bone owners lost");
            int[] pixels = draw(instance, true, MaterialDrawSettings.defaults(), "legacy", false);
            require(pixels[0] > 1000 && pixels[1] > 1000, "Legacy embedded textures did not draw independently");
            MaterialDrawSettings settings = new MaterialDrawSettings(Map.of("green", new MaterialDrawSettings.Entry(BLUE, 1F, 1F)), 1F, 1F);
            pixels = draw(instance, true, settings, null, false);
            require(pixels[0] > 1000 && pixels[1] == 0 && pixels[2] > 1000, "Legacy override isolation failed");
            System.out.println("PASS: legacy embedded multi-material loader, logical bone owners and per-material draw isolation");
        }
        finally { instance.delete(); }
    }

    private static void check(ModelManager manager, String suffix) throws Exception
    {
        SceneModel scene = synthetic();
        scene.setup();
        try
        {
            ModelInstance model = new ModelInstance("synthetic",scene,new Animations(new MolangParser()),RED);
            int[] original = draw(model,true,MaterialDrawSettings.defaults(),"materials"+suffix,false);
            require(original[0]>1000 && original[1]>1000,"Original per-material textures");
            int[] global = draw(model,false,MaterialDrawSettings.defaults(),null,false);
            require(global[0]==0 && global[1]==0 && global[2]>1000,"Scene global replacement ignored");
            String second = scene.getMaterialNames().get(1);
            MaterialDrawSettings settings = new MaterialDrawSettings(Map.of(second,new MaterialDrawSettings.Entry(BLUE,1F,1F)),1F,1F);
            int[] changed = draw(model,true,settings,null,false);
            require(changed[0]>1000 && changed[1]==0 && changed[2]>1000,"Material isolation / duplicate names");
            require(draw(model,true,MaterialDrawSettings.defaults(),null,false)[1]>1000,"Shared model material was mutated");
        }
        finally { scene.delete(); }
        ModelInstance fortnite = manager.loadModel("emoticons/Fortnite_Vi_Arctic");
        require(fortnite != null && fortnite.getMaterialNames().size()==3,"Fortnite material descriptors");
        require(draw(fortnite,true,MaterialDrawSettings.defaults(),"fortnite"+suffix,true)[3]>5000,"Fortnite geometry did not draw");
        UIModelMaterials controls = new UIModelMaterials();
        ModelForm form = new ModelForm();
        controls.setForm(form,fortnite);
        require(form.materials.getAll().size()==3,"Material controls missing slots");
        for (String id : List.of("emoticons/steve","emoticons/alex","emoticons/steve_simple","emoticons/alex_simple"))
        {
            ModelInstance emoticon = manager.loadModel(id);
            require(emoticon != null && emoticon.model instanceof BOBJModel bobj && bobj.getArmor()!=null,"Armor sidecar missing: "+id);
            require(draw(emoticon,true,MaterialDrawSettings.defaults(),id.substring(id.lastIndexOf('/')+1)+suffix,true)[3]>1000,"Armor rig did not render: "+id);
        }
        System.out.println("PASS: material draw isolation, global replacement, Fortnite geometry and four packaged armor rigs "+suffix);
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> ScreenEvents.afterRender(screen).register((current, draw, x, y, delta) ->
        {
            if (this.tested || client.getOverlay()!=null) return;
            this.tested=true;
            String pack=Iris.getIrisConfig().getShaderPackName().orElse(null);
            boolean enabled=Iris.getIrisConfig().areShadersEnabled();
            ModelManager manager=new ModelManager(BBSModClient.getModels().provider);
            try
            {
                BBSModClient.getTextures().getError();
                texture(RED,0xFFFF0000); texture(GREEN,0xFF00FF00); texture(BLUE,0xFF0000FF);
                tracks();
                legacy();
                undo();
                Iris.getIrisConfig().setShadersEnabled(false);
                check(manager,"-plain");
                ui(draw, manager);
                Iris.getIrisConfig().setShaderPackName("__snb_validation.zip");
                Iris.getIrisConfig().setShadersEnabled(true);
                Iris.getPipelineManager().destroyPipeline();
                Iris.loadShaderpack();
                Iris.getPipelineManager().preparePipeline(new NamespacedId("minecraft","overworld"));
                require(Iris.getCurrentPack().isPresent() && !Iris.isFallback(),"Iris shader pipeline unavailable");
                ShaderProgram shader=((ShaderRenderingPipeline) Iris.getPipelineManager().getPipelineNullable()).getShaderMap().getShader(ShaderKey.ENTITIES_TRANSLUCENT);
                require(GL20.glGetUniformLocation(shader.getGlRef(),"bbsMaterialIntensity")>=0,"Shader pack material intensity hook missing");
                check(manager,"-shaders");
                Files.writeString(Path.of("../build/snb-check/PASS.txt"),"Client material checks passed with shaders disabled and Iris enabled.");
            }
            catch (Throwable error)
            {
                System.err.println("FAIL: SNB client integration"); error.printStackTrace();
            }
            finally
            {
                manager.reload();
                Iris.getIrisConfig().setShaderPackName(pack);
                Iris.getIrisConfig().setShadersEnabled(enabled);
                client.scheduleStop();
            }
        }));
    }
}
