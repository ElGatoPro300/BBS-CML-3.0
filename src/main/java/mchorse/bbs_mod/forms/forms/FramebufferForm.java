package mchorse.bbs_mod.forms.forms;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueFramebufferResolution;
import mchorse.bbs_mod.settings.values.core.ValueFramebufferViewExtent;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

public class FramebufferForm extends Form
{
    public final ValueInt width = new ValueInt("width", 512);
    public final ValueInt height = new ValueInt("height", 512);
    public final ValueFloat scale = new ValueFloat("scale", 0.5F);

    /**
     * Canvas multiplier on X and Y. 1 is the plain crop; a larger value shows more of the canvas (and the quad of the
     * world grows with it). The renderer caps the pixels at 4096 per edge: past it the picture pixelates.
     */
    public final ValueFloat viewExtentX = new ValueFloat("view_extent_x", 1F, 0.01F, Float.POSITIVE_INFINITY);
    public final ValueFloat viewExtentY = new ValueFloat("view_extent_y", 1F, 0.01F, Float.POSITIVE_INFINITY);

    /** The quad of the picture faces the camera (yaw and pitch), like the billboards of the video and the label. */
    public final ValueBoolean billboard = new ValueBoolean("billboard", false);

    /** The content is drawn again as an impostor that looks at the camera, so orbiting shows other sides of it. Independent of {@link #billboard}. */
    public final ValueBoolean cameraContent = new ValueBoolean("camera_content", false);

    /**
     * The pairs as one animatable property each (a track of a film), over the separate values above: they hold nothing of their own
     * and are not saved, so the data of the form is the same as before. The tracks keep the ids "resolution" and "view_extent".
     */
    public final ValueFramebufferResolution resolution = new ValueFramebufferResolution("resolution", this.width, this.height);
    public final ValueFramebufferViewExtent viewExtent = new ValueFramebufferViewExtent("view_extent", this.viewExtentX, this.viewExtentY);

    public FramebufferForm()
    {
        this.width.invisible();
        this.height.invisible();
        this.viewExtentX.invisible();
        this.viewExtentY.invisible();

        this.add(this.width);
        this.add(this.height);
        this.add(this.scale);
        this.add(this.viewExtentX);
        this.add(this.viewExtentY);
        this.add(this.billboard);
        this.add(this.cameraContent);
        this.add(this.resolution);
        this.add(this.viewExtent);
    }

    @Override
    protected boolean canPersist(BaseValue value)
    {
        return value != this.resolution && value != this.viewExtent && super.canPersist(value);
    }

    @Override
    public void fromData(BaseType data)
    {
        boolean legacyLookAt = false;

        /* Before the two options were split, a single toggle drove both */
        if (data instanceof MapType map && map.has("look_at"))
        {
            legacyLookAt = map.getBool("look_at");

            map.remove("look_at");
        }

        super.fromData(data);

        if (legacyLookAt)
        {
            this.billboard.set(true);
            this.cameraContent.set(true);
        }
    }
}
