package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.modifiers.geometry.DrawnParts;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.PaintedMatter;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;

import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The bones of a mob and everything drawn with each one, taken from a draw of the mob that shows nothing: only its renderer knows where they are, and the
 * geometry modifiers have to know before the draw that counts.
 */
public final class MobMeasure
{
    private static MobMeasure active;

    /** What a cube is painted with. */
    interface Colors
    {
        /** @return packed RGB, or -1 when it cannot be told */
        int of(RenderLayer layer, ModelPart.Cuboid cuboid, int tint);
    }

    private final Colors colors;
    private final MatrixCache bones = new MatrixCache();
    private final Map<String, List<GeometryPiece.Part>> parts = new HashMap<>();
    private RenderLayer layer;

    /** @return whether what the mob draws now is only being measured */
    public static boolean isActive()
    {
        return active != null;
    }

    /** @param tint the color its layer gives it */
    public static void cuboid(ModelPart part, ModelPart.Cuboid cuboid, MatrixStack.Entry entry, int tint)
    {
        String bone = MobPoseRenderContext.limbOf(part);
        MobMeasure measure = active;
        RenderLayer layer = measure.layer;

        DrawnParts.cuboid(measure.partsOf(bone), bone, cuboid, entry.getPositionMatrix(), new PaintedMatter(() -> measure.colors.of(layer, cuboid, tint)));
    }

    public static void item(LivingEntity holder, ItemStack item, ModelTransformationMode mode, boolean left, MatrixStack stack)
    {
        item(holder, item, mode, left, stack, active.partsOf(MobPoseRenderContext.limbOf(null)));
    }

    public static void item(LivingEntity holder, ItemStack item, ModelTransformationMode mode, boolean left, MatrixStack stack, List<GeometryPiece.Part> out)
    {
        DrawnParts.item(out, MobPoseRenderContext.limbOf(null), item, holder.getWorld(), holder, mode, left, stack);
    }

    MobMeasure(Colors colors)
    {
        this.colors = colors;
    }

    /** What is drawn next goes in a layer. */
    void setLayer(RenderLayer layer)
    {
        this.layer = layer;
    }

    /** Runs a draw of the mob that is only measured. */
    void during(Runnable draw)
    {
        MobMeasure previous = active;

        active = this;

        try
        {
            draw.run();
        }
        finally
        {
            active = previous;
        }
    }

    /** The bones of the mob, by their names. The body parts of a mob hang from the form and from none of them. */
    public MatrixCache bones()
    {
        return this.bones;
    }

    void bone(String name, Matrix4f matrix, Matrix4f origin)
    {
        this.bones.put(name, new MatrixCacheEntry(matrix, origin, null, new Matrix4f()));
    }

    /** Takes some bones from another measure: the ones a Step shows at another time. */
    public void take(MobMeasure other, Collection<String> names)
    {
        for (String name : names)
        {
            if (other.bones.has(name))
            {
                this.bones.put(name, other.bones.get(name));
            }

            this.parts.remove(name);

            if (other.parts.containsKey(name))
            {
                this.parts.put(name, other.parts.get(name));
            }
        }
    }

    boolean isEmpty()
    {
        return this.parts.values().stream().allMatch(List::isEmpty);
    }

    /** What is drawn with a bone; it can be added to. */
    List<GeometryPiece.Part> partsOf(String bone)
    {
        return this.parts.computeIfAbsent(bone, (key) -> new ArrayList<>());
    }
}
