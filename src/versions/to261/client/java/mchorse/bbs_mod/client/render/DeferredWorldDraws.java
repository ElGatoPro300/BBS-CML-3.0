package mchorse.bbs_mod.client.render;

import com.mojang.blaze3d.vertex.PoseStack;

import java.util.function.Consumer;

/** What the mod draws by hand while the game goes through its entities. From 26.2 it has to wait; here it is drawn at once. */
public final class DeferredWorldDraws
{
    private DeferredWorldDraws()
    {}

    public static void run(PoseStack stack, Consumer<PoseStack> draw)
    {
        draw.accept(stack);
    }
}
