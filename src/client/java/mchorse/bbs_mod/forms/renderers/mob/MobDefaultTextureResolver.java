package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.client.render.MultiBufferSource;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.effects.glint.render.GlintLayers;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.resources.FilteredLink;
import mchorse.bbs_mod.utils.resources.MultiLink;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Resolves the active texture or layered {@link MultiLink} of a vanilla/modded mob entity
 * and filters redundant vanilla skin overlays when a custom texture override is active.
 */
public final class MobDefaultTextureResolver
{
    private MobDefaultTextureResolver()
    {}

    public static Link resolve(Entity entity, MobForm form)
    {
        if (entity == null || Minecraft.getInstance().level == null)
        {
            return null;
        }

        Map<Link, Integer> captured = new LinkedHashMap<>();
        MultiBufferSource provider = (RenderType layer) ->
        {
            Identifier texture = entitySkinTexture(layer);

            if (texture == null)
            {
                return DiscardingVertexConsumer.INSTANCE;
            }

            Link link = new Link(texture.getNamespace(), texture.getPath());

            if (!BBSMod.getProvider().hasAsset(link))
            {
                return DiscardingVertexConsumer.INSTANCE;
            }

            return new ColorCaptureConsumer(link, captured);
        };

        try (MobAnimationRenderScope scope = new MobAnimationRenderScope(entity, form, 0F))
        {
            MobDispatch.draw(entity, 0F, new PoseStack(), provider, LightTexture.FULL_BRIGHT);
        }
        catch (Exception ignored)
        {}

        if (captured.isEmpty())
        {
            return primary(entity);
        }

        if (captured.size() == 1)
        {
            return captured.keySet().iterator().next();
        }

        MultiLink multi = new MultiLink();

        for (Map.Entry<Link, Integer> entry : captured.entrySet())
        {
            FilteredLink child = new FilteredLink(entry.getKey());

            child.color = entry.getValue();
            multi.children.add(child);
        }

        multi.recalculateId();

        return multi;
    }

    public static boolean isEntitySkinLayer(RenderType layer)
    {
        return entitySkinTexture(layer) != null;
    }

    /** Layers already looked at, by identity: a shader pack wraps the layers (iris_wrapped:...), so the water mask is not always the one of the game. */
    private static final Map<RenderType, Boolean> WATER_MASKS = new IdentityHashMap<>();

    /** Whether the layer is the water mask of a boat, wrapped by a shader pack or not. */
    private static boolean isWaterMask(RenderType layer)
    {
        if (layer == RenderTypes.waterMask())
        {
            return true;
        }

        return WATER_MASKS.computeIfAbsent(layer, (key) -> key.toString().contains("water_mask"));
    }

    /**
     * When a mob has a custom texture (single or {@link MultiLink}), keeps the primary body skin
     * texture pass (all layers sharing that texture) plus equipment/armor/items/auras, while
     * discarding secondary vanilla skin overlay layers (villager clothing, horse markings, etc.)
     * so they do not paint over the user's texture.
     *
     * @param only the main texture of the mob when {@code customTexture} is no texture of the form's own but images the modifiers
     *             laid over that one: then nothing is discarded, as which features a mob has is for its data to say
     */
    public static MultiBufferSource filterProvider(MultiBufferSource base, Link customTexture, Link only)
    {
        /* The water mask of a boat is held until the film has drawn all its forms, see BoatMaskQueue */
        boolean skins = customTexture != null && only == null;
        Identifier[] primaryTexture = {null};

        return (RenderType layer) ->
        {
            if (isWaterMask(layer))
            {
                return BoatMaskQueue.consumer(RenderTypes.waterMask(), base);
            }

            if (!skins)
            {
                return base.getBuffer(layer);
            }

            Identifier texture = entitySkinTexture(layer);

            if (texture != null)
            {
                if (primaryTexture[0] == null)
                {
                    primaryTexture[0] = texture;
                }
                else if (!primaryTexture[0].equals(texture))
                {
                    return DiscardingVertexConsumer.INSTANCE;
                }
            }

            return base.getBuffer(layer);
        };
    }

    /**
     * Whether the texture of a form is drawn in place of the one of a layer.
     *
     * @param only the one texture it takes the place of, or {@code null} for the one of every skin layer
     */
    public static boolean replaces(RenderType layer, Link only)
    {
        Identifier texture = entitySkinTexture(layer);

        return texture != null && (only == null || only.equals(new Link(texture.getNamespace(), texture.getPath())));
    }

    static Identifier entitySkinTexture(RenderType layer)
    {
        if (layer == null || GlintLayers.isVanillaGlint(layer) || GlintLayers.isNotGeometry(layer))
        {
            return null;
        }

        Optional<Identifier> idOpt = GlintLayers.textureOf(layer);

        if (idOpt.isEmpty())
        {
            return null;
        }

        Identifier id = idOpt.get();
        String path = id.getPath();

        if (!path.endsWith(".png")
            || path.startsWith("textures/atlas/")
            || path.startsWith("textures/models/armor/")
            || path.startsWith("textures/misc/")
            || path.equals("textures/entity/elytra.png")
            || path.startsWith("textures/entity/shield_")
            || path.equals("textures/entity/trident.png")
            || path.startsWith("textures/entity/horse/armor/")
            || path.equals("textures/entity/creeper/creeper_armor.png")
            || path.equals("textures/entity/wither/wither_armor.png"))
        {
            return null;
        }

        return id;
    }

    /** The texture the renderer of the entity gives for it. */
    @SuppressWarnings("unchecked")
    public static Link primary(Entity entity)
    {
        try
        {
            EntityRenderer<?, ?> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity);

            if (!(renderer instanceof LivingEntityRenderer<?, ?, ?>) || !(entity instanceof LivingEntity living))
            {
                return null;
            }

            LivingEntityRenderer<LivingEntity, LivingEntityRenderState, ?> livingRenderer = (LivingEntityRenderer<LivingEntity, LivingEntityRenderState, ?>) renderer;
            Identifier texture = livingRenderer.getTextureLocation(livingRenderer.createRenderState(living, 0F));

            if (texture == null)
            {
                return null;
            }

            Link link = new Link(texture.getNamespace(), texture.getPath());

            return BBSMod.getProvider().hasAsset(link) ? link : null;
        }
        catch (Exception e)
        {
            return null;
        }
    }

    private static final class ColorCaptureConsumer implements VertexConsumer
    {
        private final Link link;
        private final Map<Link, Integer> captured;
        private boolean hasVertex;

        private ColorCaptureConsumer(Link link, Map<Link, Integer> captured)
        {
            this.link = link;
            this.captured = captured;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z)
        {
            this.hasVertex = true;
            this.captured.putIfAbsent(this.link, Colors.WHITE);

            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a)
        {
            if (this.hasVertex)
            {
                int argb = ((a & 0xFF) << 24) | ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);

                if (argb != Colors.WHITE && this.captured.getOrDefault(this.link, Colors.WHITE) == Colors.WHITE)
                {
                    this.captured.put(this.link, argb);
                }
            }

            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v)
        {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v)
        {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v)
        {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z)
        {
            return this;
        }
        @Override
        public VertexConsumer setColor(int argb)
        {
            return this.setColor((argb >> 16) & 255, (argb >> 8) & 255, argb & 255, (argb >>> 24) & 255);
        }

        @Override
        public VertexConsumer setUv3(float u, float v)
        {
            return this;
        }

        @Override
        public VertexConsumer setLineWidth(float width)
        {
            return this;
        }
    }
}
