package mchorse.bbs_mod.client.rendering.holes;

import net.minecraft.client.render.RenderLayer;

import java.util.IdentityHashMap;
import java.util.Map;

/** A layer whose vertices have no room for the place of the holes, with that room ({@link PlacedFormats}): it draws the very same way. Render thread only. */
public final class PlacedLayer extends RenderLayer
{
    private static final Map<RenderLayer, PlacedLayer> LAYERS = new IdentityHashMap<>();

    /** @return what to draw with to have the holes of a dissolve, which is the same layer when it can have them already, when it does not need them, or when its program does not take them */
    public static RenderLayer of(RenderLayer layer)
    {
        if (!PlacedFormats.isRoomless(layer.getVertexFormat()) || isOver(layer))
        {
            return layer;
        }

        PlacedLayer placed = LAYERS.computeIfAbsent(layer, (key) -> new PlacedLayer(key == RenderLayer.getSolid() ? RenderLayer.getCutoutMipped() : key));

        return HoleBatch.laneOf(placed) == HoleBatch.Lane.HOLED ? placed : layer;
    }

    /** Whether it is only seen where the depth is the same as what was drawn before (a glint): the holes of that left none. */
    private static boolean isOver(RenderLayer layer)
    {
        return layer.toString().contains("depth_test[==]");
    }

    private PlacedLayer(RenderLayer layer)
    {
        super("bbs_placed_" + layer, PlacedFormats.of(layer.getVertexFormat()), layer.getDrawMode(), layer.getExpectedBufferSize(), layer.hasCrumbling(), layer.isTranslucent(), layer::startDrawing, layer::endDrawing);
    }
}
