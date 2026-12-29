package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorNode;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProject;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProjectReader;
import mchorse.bbs_mod.modifiers.glint.GlintBlend;
import mchorse.bbs_mod.modifiers.glint.GlintMapping;
import mchorse.bbs_mod.modifiers.glint.GlintModifier;
import mchorse.bbs_mod.resources.Link;

/** The glint of enchanted things that an object of a project has. */
final class MineimatorGlints
{
    private static final int ITEM = 1;
    private static final Link ITEM_TEXTURE = new Link("minecraft", "textures/misc/enchanted_glint_item.png");
    private static final Link ARMOR_TEXTURE = new Link("minecraft", "textures/misc/enchanted_glint_entity.png");
    private static final int SIZE = 64;
    /**
     * There one repeat of the picture is twice its size in the pixels of the texture it is over, 16 for each block. Here it is one for
     * each half of a block, times the 0.16 of the glint of a model.
     */
    private static final double SCALE = 16D / 2D / (2D * 0.16D);
    /** How fast it goes there, for a glint of this mod: the two axes do not have the same proportion. */
    private static final double SPEED = 0.75D;
    /** A strength of 1 is the whole picture there, and the option of the game leaves less of it. */
    private static final double INTENSITY = 1D / 0.75D;

    private MineimatorGlints()
    {}

    static MineimatorEffect create(MineimatorNode node, MineimatorProject project, MineimatorAssets assets)
    {
        GlintModifier glint = new GlintModifier();
        int mode = (int) MineimatorProjectReader.number(node.timeline.data(), "glint_mode", 0D);

        if (mode != 0)
        {
            Link own = assets.getTexture(MineimatorProjectReader.string(node.timeline.data(), "glint_tex", ""));
            Link texture = own == null ? mode == ITEM ? ITEM_TEXTURE : ARMOR_TEXTURE : own;
            int width = assets.getWidth(texture, SIZE);
            double scale = Math.max(0.01D, MineimatorProjectReader.number(node.timeline.data(), "glint_scale", 1D));

            glint.texture.set(texture);
            glint.mapping.set(GlintMapping.UV.id);
            /* There it is added as light, which does less to what is already bright */
            glint.blend.set(GlintBlend.SCREEN.id);
            glint.deterministic.set(true);
            glint.angle.set(0F);
            glint.scale.set((float) (SCALE / (width * scale)));
            glint.speed.set((float) (SPEED * getOption(node, project, "glint_speed")));
            glint.intensity.set((float) (INTENSITY * getOption(node, project, "glint_strength")));
        }

        return new MineimatorEffect(node, glint, () -> new double[0], new double[0]).use(mode != 0);
    }

    private static double getOption(MineimatorNode node, MineimatorProject project, String name)
    {
        return MineimatorProjectReader.number(node.timeline.data(), name, 1D) * MineimatorProjectReader.number(project.render(), name, 1D);
    }
}
