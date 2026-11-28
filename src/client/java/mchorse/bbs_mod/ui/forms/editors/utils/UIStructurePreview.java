package mchorse.bbs_mod.ui.forms.editors.utils;

import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.forms.structure.StructureManager;
import mchorse.bbs_mod.forms.structure.StructureRenderData;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.Factor;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.util.math.Vec3i;

/**
 * Interactive 3D preview viewport for {@link UIStructureOverlayPanel}.
 * Auto-frames the camera to fit any structure dimensions and supports orbiting, panning, and zoom.
 */
public final class UIStructurePreview extends UIFormRenderer
{
    private static final float DEFAULT_YAW = -35F;
    private static final float DEFAULT_PITCH = 24F;
    private static final int MIN_DISTANCE_X = 12;
    private static final int MAX_DISTANCE_X = 180;

    private final StructureForm previewForm = new StructureForm();
    private String currentId = "";
    private boolean hasData;

    public UIStructurePreview()
    {
        super();

        this.distance = new Factor(0, 0, MAX_DISTANCE_X, (x) -> Math.pow(x, 2) / 100D);
        this.form = this.previewForm;
        this.grid = true;
        this.resetCamera();
    }

    public void setStructure(String id)
    {
        String target = id == null ? "" : id;

        this.currentId = target;
        this.previewForm.structure.set(target);

        StructureRenderData data = target.isEmpty() ? null : StructureManager.get(target);

        this.hasData = data != null;
        this.frameStructure(data);
    }

    public void resetCamera()
    {
        StructureRenderData data = this.currentId.isEmpty() ? null : StructureManager.get(this.currentId);

        this.frameStructure(data);
    }

    private void frameStructure(StructureRenderData data)
    {
        this.setRotation(DEFAULT_YAW, DEFAULT_PITCH);

        if (data == null)
        {
            this.setPosition(0F, 1F, 0F);
            this.setDistance(24);
            this.camera.setFarNear(0.1F, 300F);

            return;
        }

        Vec3i size = data.size;
        float dx = Math.max(1F, size.getX());
        float dy = Math.max(1F, size.getY());
        float dz = Math.max(1F, size.getZ());
        double radius = Math.sqrt(dx * dx + dy * dy + dz * dz) * 0.5D;
        double targetDistance = Math.max(3.5D, radius * 2.2D);
        int factorX = MathUtils.clamp((int) Math.round(Math.sqrt(targetDistance * 100D)), MIN_DISTANCE_X, MAX_DISTANCE_X);

        this.setPosition(0F, dy * 0.45F, 0F);
        this.setDistance(factorX);
        this.camera.setFarNear(0.1F, Math.max(300F, (float) (targetDistance * 4D)));
    }

    @Override
    public void render(UIContext context)
    {
        this.area.render(context.batcher, 0xff0d1118);

        if (this.hasData)
        {
            super.render(context);
        }
        else
        {
            String empty = UIKeys.FORMS_EDITORS_STRUCTURE_PREVIEW_EMPTY.get();
            int w = context.batcher.getFont().getWidth(empty);
            int h = context.batcher.getFont().getHeight();

            context.batcher.textShadow(empty, this.area.mx() - w / 2, this.area.my() - h / 2, Colors.LIGHTEST_GRAY);
        }

        context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), Colors.A25);
    }
}
