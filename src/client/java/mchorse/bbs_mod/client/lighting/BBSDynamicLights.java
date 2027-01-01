package mchorse.bbs_mod.client.lighting;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.entity.GunProjectileEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.utils.FormLightLevel;
import mchorse.bbs_mod.lighting.DynamicLightField;
import mchorse.bbs_mod.lighting.DynamicLightMode;
import mchorse.bbs_mod.lighting.DynamicLightSource;
import mchorse.bbs_mod.morphing.Morph;
import mchorse.bbs_mod.utils.interps.Lerps;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Native BBS CML 3.0 client dynamic lighting adapter.
 * Collects 3D emissive forms (including nested body parts and film replays),
 * world entities, and optional held glowing items, publishing an immutable
 * {@link DynamicLightField} for lock-free sampling by Vanilla, Sodium, and Iris.
 */
public final class BBSDynamicLights
{
    private static final int MAX_FORM_DEPTH = 16;
    private static final boolean LAMB_DYN_LIGHTS_LOADED = FabricLoader.getInstance().isModLoaded("lambdynlights");

    private static volatile DynamicLightField activeField = DynamicLightField.EMPTY;

    private static final List<DynamicLightSource> frameSources = new ArrayList<>();
    private static final Set<Integer> renderedEntityIds = new HashSet<>();

    private static boolean collecting;
    private static long lastChunkUpdateMs;
    private static DynamicLightField lastCommittedChunkField = DynamicLightField.EMPTY;
    private static boolean forceNextChunkUpdate;

    private BBSDynamicLights()
    {}

    public static boolean isEnabled()
    {
        return BBSSettings.dynamicLightsMode != null
            && DynamicLightMode.fromIndex(BBSSettings.dynamicLightsMode.get()).isEnabled();
    }

    public static boolean isCollecting()
    {
        return collecting;
    }

    public static DynamicLightField getActiveField()
    {
        return activeField;
    }

    public static void beginFrame()
    {
        frameSources.clear();
        renderedEntityIds.clear();
        collecting = isEnabled();
    }

    public static void markEntityRendered(int entityId)
    {
        if (collecting)
        {
            renderedEntityIds.add(entityId);
        }
    }

    public static void submitFormLight(Form form, Matrix4f worldMatrix)
    {
        if (!collecting || form == null || worldMatrix == null)
        {
            return;
        }

        int level = FormLightLevel.of(form);

        if (level <= 0)
        {
            return;
        }

        float radius = FormLightLevel.radiusOf(form);

        frameSources.add(new DynamicLightSource(
            worldMatrix.m30(),
            worldMatrix.m31(),
            worldMatrix.m32(),
            level,
            radius
        ));
    }

    public static void endFrame(Minecraft client, float tickDelta)
    {
        collecting = false;

        if (client == null || client.level == null || client.levelRenderer == null)
        {
            clear();

            return;
        }

        DynamicLightMode mode = BBSSettings.dynamicLightsMode != null
            ? DynamicLightMode.fromIndex(BBSSettings.dynamicLightsMode.get())
            : DynamicLightMode.FANCY;

        if (!mode.isEnabled())
        {
            if (!activeField.isEmpty() || !lastCommittedChunkField.isEmpty())
            {
                clearWithRenderer(client.levelRenderer);
            }

            frameSources.clear();
            renderedEntityIds.clear();

            return;
        }

        collectWorldEntityLights(client, tickDelta);

        DynamicLightField nextField = DynamicLightField.build(frameSources);

        activeField = nextField;
        frameSources.clear();
        renderedEntityIds.clear();

        long now = System.currentTimeMillis();
        long interval = mode.getUpdateIntervalMs();

        if (forceNextChunkUpdate || interval <= 0L || (now - lastChunkUpdateMs) >= interval)
        {
            Set<Long> dirty = nextField.collectDirtySections(lastCommittedChunkField);

            if (!dirty.isEmpty())
            {
                scheduleSectionRebuilds(client.levelRenderer, dirty);
                lastCommittedChunkField = nextField;
                lastChunkUpdateMs = now;
            }
            else if (forceNextChunkUpdate)
            {
                lastCommittedChunkField = nextField;
                lastChunkUpdateMs = now;
            }

            forceNextChunkUpdate = false;
        }
    }

    public static float sampleBlockLight(double x, double y, double z)
    {
        return activeField.sampleBlockLight(x, y, z);
    }

    public static int sampleBlockLightInt(int bx, int by, int bz)
    {
        return activeField.sampleBlockLightInt(bx, by, bz);
    }

    /**
     * Combines dynamic block light into a packed Vanilla/Iris lightmap coordinate
     * using smooth sub-level precision (0..240 in the lower 16 bits).
     */
    public static int applyToPackedLightmap(int packedLight, double x, double y, double z)
    {
        DynamicLightField field = activeField;

        if (field.isEmpty())
        {
            return packedLight;
        }

        float dynamic = field.sampleBlockLight(x, y, z);

        if (dynamic <= 0F)
        {
            return packedLight;
        }

        int dynamicUV = Math.min(240, Math.round(dynamic * 16F));
        int blockUV = packedLight & 0xFFFF;

        if (dynamicUV > blockUV)
        {
            return (packedLight & 0xFFFF0000) | dynamicUV;
        }

        return packedLight;
    }

    /**
     * Combines dynamic block light into Sodium's packed {@code LightDataAccess} word
     * where bits 0..3 store block light (0..15). Lock-free for chunk worker threads.
     */
    public static int applyToSodiumLightWord(int word, int bx, int by, int bz)
    {
        DynamicLightField field = activeField;

        if (field.isEmpty())
        {
            return word;
        }

        int dynamic = field.sampleBlockLightInt(bx, by, bz);

        if (dynamic <= 0)
        {
            return word;
        }

        int currentBL = word & 0xF;

        if (dynamic > currentBL)
        {
            return (word & ~0xF) | (dynamic & 0xF);
        }

        return word;
    }

    public static void onSettingsChanged()
    {
        Minecraft client = Minecraft.getInstance();

        if (!isEnabled())
        {
            if (client != null && client.levelRenderer != null)
            {
                clearWithRenderer(client.levelRenderer);
            }
            else
            {
                clear();
            }
        }
        else
        {
            forceNextChunkUpdate = true;
        }
    }

    public static void clear()
    {
        Minecraft client = Minecraft.getInstance();

        if (client != null && client.levelRenderer != null && !lastCommittedChunkField.isEmpty())
        {
            clearWithRenderer(client.levelRenderer);

            return;
        }

        activeField = DynamicLightField.EMPTY;
        lastCommittedChunkField = DynamicLightField.EMPTY;
        frameSources.clear();
        renderedEntityIds.clear();
        collecting = false;
        forceNextChunkUpdate = false;
    }

    private static void clearWithRenderer(LevelRenderer worldRenderer)
    {
        Set<Long> previousSections = lastCommittedChunkField.getAffectedSections();

        activeField = DynamicLightField.EMPTY;
        lastCommittedChunkField = DynamicLightField.EMPTY;
        frameSources.clear();
        renderedEntityIds.clear();
        collecting = false;
        forceNextChunkUpdate = false;

        if (!previousSections.isEmpty())
        {
            scheduleSectionRebuilds(worldRenderer, previousSections);
        }
    }

    private static void scheduleSectionRebuilds(LevelRenderer worldRenderer, Set<Long> sections)
    {
        for (Long packed : sections)
        {
            long key = packed.longValue();

            worldRenderer.setSectionDirty(
                DynamicLightField.unpackSectionX(key),
                DynamicLightField.unpackSectionY(key),
                DynamicLightField.unpackSectionZ(key)
            );
        }
    }

    private static void collectWorldEntityLights(Minecraft client, float tickDelta)
    {
        /* LambDynLights already lights held items and vanilla entities, so only the forms stay here */
        boolean includeHeldItems = !LAMB_DYN_LIGHTS_LOADED
            && (BBSSettings.dynamicLightsHeldItems == null || BBSSettings.dynamicLightsHeldItems.get());

        for (Entity entity : client.level.entitiesForRendering())
        {
            if (entity == null || entity.isRemoved())
            {
                continue;
            }

            double x = Lerps.lerp(entity.xo, entity.getX(), tickDelta);
            double y = Lerps.lerp(entity.yo, entity.getY(), tickDelta) + entity.getEyeHeight() * 0.65D;
            double z = Lerps.lerp(entity.zo, entity.getZ(), tickDelta);

            /* Fallback for entities outside the camera frustum whose forms were not rendered this frame. */
            if (!renderedEntityIds.contains(entity.getId()))
            {
                Form entityForm = resolveEntityForm(entity);

                if (entityForm != null)
                {
                    collectFallbackFormLight(entityForm, x, y, z, 0);
                }
            }

            if (includeHeldItems)
            {
                int itemLuminance = resolveEntityItemLuminance(entity);

                if (itemLuminance > 0)
                {
                    frameSources.add(new DynamicLightSource(x, y, z, itemLuminance, 0F));
                }
            }
        }
    }

    private static Form resolveEntityForm(Entity entity)
    {
        if (entity instanceof ActorEntity actor)
        {
            return actor.getForm();
        }

        if (entity instanceof GunProjectileEntity projectile)
        {
            return projectile.getForm();
        }

        Morph morph = Morph.getMorph(entity);

        return morph != null ? morph.getForm() : null;
    }

    private static void collectFallbackFormLight(Form form, double x, double y, double z, int depth)
    {
        if (form == null || depth > MAX_FORM_DEPTH || !form.visible.get())
        {
            return;
        }

        int level = FormLightLevel.of(form);

        if (level > 0)
        {
            frameSources.add(new DynamicLightSource(x, y, z, level, FormLightLevel.radiusOf(form)));
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                collectFallbackFormLight(part.getForm(), x, y, z, depth + 1);
            }
        }
    }

    private static int resolveEntityItemLuminance(Entity entity)
    {
        if (entity.isOnFire())
        {
            return 15;
        }

        boolean submerged = entity.isUnderWater();

        if (entity instanceof LivingEntity living)
        {
            int main = getItemStackLuminance(living.getMainHandItem(), submerged);
            int off = getItemStackLuminance(living.getOffhandItem(), submerged);

            return Math.max(main, off);
        }

        if (entity instanceof ItemEntity itemEntity)
        {
            return getItemStackLuminance(itemEntity.getItem(), submerged);
        }

        return 0;
    }

    private static int getItemStackLuminance(ItemStack stack, boolean submergedInWater)
    {
        if (stack == null || stack.isEmpty())
        {
            return 0;
        }

        Item item = stack.getItem();

        if (item instanceof BlockItem blockItem)
        {
            Block block = blockItem.getBlock();

            if (submergedInWater && isExtinguishedInWater(block))
            {
                return 0;
            }

            return block.defaultBlockState().getLightEmission();
        }

        if (item == Items.LAVA_BUCKET || item == Items.NETHER_STAR || item == Items.END_CRYSTAL)
        {
            return 15;
        }

        if (item == Items.BLAZE_ROD || item == Items.GLOW_BERRIES)
        {
            return 10;
        }

        if (item == Items.BLAZE_POWDER || item == Items.GLOW_INK_SAC
            || item == Items.SPECTRAL_ARROW || item == Items.MAGMA_CREAM
            || item == Items.PRISMARINE_CRYSTALS)
        {
            return 8;
        }

        return 0;
    }

    private static boolean isExtinguishedInWater(Block block)
    {
        return block == Blocks.TORCH
            || block == Blocks.SOUL_TORCH
            || block == Blocks.REDSTONE_TORCH
            || block == Blocks.CAMPFIRE
            || block == Blocks.SOUL_CAMPFIRE;
    }
}
