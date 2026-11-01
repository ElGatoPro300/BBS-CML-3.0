package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.events.UITrackpadDragEndEvent;
import mchorse.bbs_mod.ui.framework.elements.events.UITrackpadDragStartEvent;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.UITransform;
import mchorse.bbs_mod.utils.Axis;

import org.joml.Vector3f;

import java.util.function.Consumer;

/** Native model units adapted to the shared transform widget. */
final class UIModelGeometryTransform extends UITransform
{
    private final UIModelGeometryEditor editor;
    private boolean dragging;

    UIModelGeometryTransform(UIModelGeometryEditor editor)
    {
        this.editor = editor;
        MapType element = editor.element();
        boolean cube = editor.session.cube >= 0;
        Vector3f position = DataStorageUtils.vector3fFromData(element.getList(cube ? "from" : "origin"));
        Vector3f size = DataStorageUtils.vector3fFromData(element.getList("size"));
        Vector3f rotation = DataStorageUtils.vector3fFromData(element.getList("rotate"));
        String pivotKey = cube ? "origin" : "pivot";
        Vector3f pivot = !cube && !element.has(pivotKey) ? position : DataStorageUtils.vector3fFromData(element.getList(pivotKey));
        this.fillT(position.x, position.y, position.z);
        this.fillS(size.x, size.y, size.z);
        this.fillR(rotation.x, rotation.y, rotation.z);
        this.fillP(pivot.x, pivot.y, pivot.z);
        if (!cube)
        {
            this.remove(this.scaleRow);
        }
        this.iconS.tooltip(UIKeys.CAMERA_PANELS_IMAGE_SIZE);
        this.iconS.setEnabled(false);
        this.resetContext();
        this.setEnabled(editor.editable());
        for (UITrackpad field : new UITrackpad[]{this.tx, this.ty, this.tz, this.sx, this.sy, this.sz, this.px, this.py, this.pz})
        {
            field.increment(1D).values(1D, 0.1D, 10D);
        }
        this.sx.tooltip(UIKeys.CAMERA_PANELS_IMAGE_SIZE);
        this.sy.tooltip(UIKeys.CAMERA_PANELS_IMAGE_SIZE);
        this.sz.tooltip(UIKeys.CAMERA_PANELS_IMAGE_SIZE);
        for (UITrackpad field : new UITrackpad[]{this.tx, this.ty, this.tz, this.sx, this.sy, this.sz, this.rx, this.ry, this.rz, this.px, this.py, this.pz})
        {
            field.getEvents().register(UITrackpadDragStartEvent.class, event ->
            {
                this.editor.session.commands.begin();
                this.dragging = true;
            });
            field.getEvents().register(UITrackpadDragEndEvent.class, event ->
            {
                this.editor.session.commands.end();
                this.dragging = false;
                this.getContext().defer(this.editor::refill);
            });
        }
    }

    private void write(String key, double x, double y, double z)
    {
        Consumer<MapType> edit = element ->
        {
            if (this.editor.session.cube < 0 && "origin".equals(key) && !element.has("pivot"))
            {
                element.put("pivot", element.getList("origin").copy());
            }
            element.put(key, DataStorageUtils.vector3fToData(new Vector3f((float) x, (float) y, (float) z)));
        };
        if (this.dragging)
        {
            this.editor.session.commands.update(root ->
            {
                MapType bone = root.getMap("model").getMap("groups").getMap(this.editor.session.bone);
                edit.accept(this.editor.session.cube < 0 ? bone : bone.getList("cubes").getMap(this.editor.session.cube));
            });
            this.editor.viewport.selectionChanged();
            this.editor.edited();
        }
        else
        {
            this.editor.edit(edit);
        }
    }

    @Override
    public void setT(Axis axis, double x, double y, double z)
    {
        this.write(this.editor.session.cube < 0 ? "origin" : "from", x, y, z);
    }

    @Override
    public void setS(Axis axis, double x, double y, double z)
    {
        if (this.editor.session.cube >= 0)
        {
            this.write("size", Math.max(0D, x), Math.max(0D, y), Math.max(0D, z));
        }
    }

    @Override
    public void setR(Axis axis, double x, double y, double z)
    {
        this.write("rotate", x, y, z);
    }

    @Override
    public void setP(Axis axis, double x, double y, double z)
    {
        this.write(this.editor.session.cube < 0 ? "pivot" : "origin", x, y, z);
    }
}
