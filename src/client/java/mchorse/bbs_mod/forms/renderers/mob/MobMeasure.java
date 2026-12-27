package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.forms.renderers.item.ItemLayers;
import mchorse.bbs_mod.forms.renderers.utils.AverageColors;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.mixin.client.ItemRenderStateAccessor;
import mchorse.bbs_mod.modifiers.geometry.DrawnParts;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.PaintedMatter;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.util.math.MatrixStack;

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

    /** @param item what the game is about to draw with the stack */
    public static void item(ItemRenderState item, MatrixStack stack)
    {
        item(item, stack, active.partsOf(MobPoseRenderContext.limbOf(null)));
    }

    public static void item(ItemRenderState item, MatrixStack stack, List<GeometryPiece.Part> out)
    {
        ItemRenderStateAccessor state = (ItemRenderStateAccessor) (Object) item;
        List<ItemLayers.Layer> layers = ItemLayers.of(item);

        DrawnParts.item(out, MobPoseRenderContext.limbOf(null), layers, state.bbs$mode(), state.bbs$mode().isLeftHand(), stack, new PaintedMatter(() -> AverageColors.item(layers, Color.white())));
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
