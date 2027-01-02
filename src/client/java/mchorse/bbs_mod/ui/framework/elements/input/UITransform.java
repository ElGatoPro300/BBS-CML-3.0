package mchorse.bbs_mod.ui.framework.elements.input;

import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.context.UITabbedContextMenu;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Quaternionf;
import org.joml.Vector3d;

/**
 * Transformation editor GUI (compact layout: CONTROL_HEIGHT rows, MARGIN between).
 */
public abstract class UITransform extends UIElement
{
    public UITrackpad tx;
    public UITrackpad ty;
    public UITrackpad tz;
    public UITrackpad sx;
    public UITrackpad sy;
    public UITrackpad sz;
    public UITrackpad rx;
    public UITrackpad ry;
    public UITrackpad rz;
    public UITrackpad px;
    public UITrackpad py;
    public UITrackpad pz;

    protected UIIcon iconT;
    protected UIIcon iconS;
    protected UIIcon iconR;
    protected UIIcon iconP;

    protected UIElement scaleRow;
    protected UIElement rotateRow;
    protected UIElement pivotRow;

    private boolean uniformDrag;
    private boolean uniformScale;

    public UITransform()
    {
        super();

        IKey raw = IKey.constant("%s (%s)");

        this.tx = new UITrackpad((value) -> this.internalSetT(value, Axis.X)).block().onlyNumbers();
        this.tx.tooltip(raw.format(UIKeys.TRANSFORMS_TRANSLATE, UIKeys.GENERAL_X));
        this.tx.textbox.setColor(Colors.RED);
        this.ty = new UITrackpad((value) -> this.internalSetT(value, Axis.Y)).block().onlyNumbers();
        this.ty.tooltip(raw.format(UIKeys.TRANSFORMS_TRANSLATE, UIKeys.GENERAL_Y));
        this.ty.textbox.setColor(Colors.GREEN);
        this.tz = new UITrackpad((value) -> this.internalSetT(value, Axis.Z)).block().onlyNumbers();
        this.tz.tooltip(raw.format(UIKeys.TRANSFORMS_TRANSLATE, UIKeys.GENERAL_Z));
        this.tz.textbox.setColor(Colors.BLUE);

        this.sx = new UITrackpad((value) ->
        {
            this.internalSetS(value, Axis.X);
            this.syncScale(value);
        }).disableCanceling();
        this.sx.onlyNumbers().tooltip(raw.format(UIKeys.TRANSFORMS_SCALE, UIKeys.GENERAL_X));
        this.sx.textbox.setColor(Colors.RED);
        this.sy = new UITrackpad((value) ->
        {
            this.internalSetS(value, Axis.Y);
            this.syncScale(value);
        }).disableCanceling();
        this.sy.onlyNumbers().tooltip(raw.format(UIKeys.TRANSFORMS_SCALE, UIKeys.GENERAL_Y));
        this.sy.textbox.setColor(Colors.GREEN);
        this.sz = new UITrackpad((value) ->
        {
            this.internalSetS(value, Axis.Z);
            this.syncScale(value);
        }).disableCanceling();
        this.sz.onlyNumbers().tooltip(raw.format(UIKeys.TRANSFORMS_SCALE, UIKeys.GENERAL_Z));
        this.sz.textbox.setColor(Colors.BLUE);

        this.rx = new UITrackpad((value) -> this.internalSetR(value, Axis.X)).degrees().onlyNumbers();
        this.rx.tooltip(raw.format(UIKeys.TRANSFORMS_ROTATE, UIKeys.GENERAL_X));
        this.rx.textbox.setColor(Colors.RED);
        this.ry = new UITrackpad((value) -> this.internalSetR(value, Axis.Y)).degrees().onlyNumbers();
        this.ry.tooltip(raw.format(UIKeys.TRANSFORMS_ROTATE, UIKeys.GENERAL_Y));
        this.ry.textbox.setColor(Colors.GREEN);
        this.rz = new UITrackpad((value) -> this.internalSetR(value, Axis.Z)).degrees().onlyNumbers();
        this.rz.tooltip(raw.format(UIKeys.TRANSFORMS_ROTATE, UIKeys.GENERAL_Z));
        this.rz.textbox.setColor(Colors.BLUE);

        this.px = new UITrackpad((value) -> this.internalSetP(value, Axis.X)).block().onlyNumbers();
        this.px.tooltip(raw.format(UIKeys.TRANSFORMS_PIVOT, UIKeys.GENERAL_X));
        this.px.textbox.setColor(Colors.RED);
        this.py = new UITrackpad((value) -> this.internalSetP(value, Axis.Y)).block().onlyNumbers();
        this.py.tooltip(raw.format(UIKeys.TRANSFORMS_PIVOT, UIKeys.GENERAL_Y));
        this.py.textbox.setColor(Colors.GREEN);
        this.pz = new UITrackpad((value) -> this.internalSetP(value, Axis.Z)).block().onlyNumbers();
        this.pz.tooltip(raw.format(UIKeys.TRANSFORMS_PIVOT, UIKeys.GENERAL_Z));
        this.pz.textbox.setColor(Colors.BLUE);

        this.w(1F).column(2).stretch().vertical();

        this.iconT = new UIIcon(Icons.ALL_DIRECTIONS, null);
        this.iconS = new UIIcon(Icons.SCALE, (b) -> this.toggleUniformScale());
        this.iconS.tooltip(UIKeys.TRANSFORMS_UNIFORM_SCALE);
        this.iconR = new UIIcon(Icons.REFRESH, null);
        this.iconP = new UIIcon(Icons.SPHERE, null);

        this.iconT.wh(UIConstants.CONTROL_HEIGHT, UIConstants.CONTROL_HEIGHT);
        this.iconS.wh(UIConstants.CONTROL_HEIGHT, UIConstants.CONTROL_HEIGHT);
        this.iconR.wh(UIConstants.CONTROL_HEIGHT, UIConstants.CONTROL_HEIGHT);
        this.iconP.wh(UIConstants.CONTROL_HEIGHT, UIConstants.CONTROL_HEIGHT);

        this.iconT.disabledColor = this.iconS.disabledColor = this.iconR.disabledColor = this.iconP.disabledColor = Colors.WHITE;
        this.iconT.hoverColor = this.iconS.hoverColor = this.iconR.hoverColor = this.iconP.hoverColor = Colors.WHITE;

        this.iconT.setEnabled(false);
        this.iconR.setEnabled(false);
        this.iconP.setEnabled(false);

        this.add(UI.row(2, 0, UIConstants.CONTROL_HEIGHT, this.iconT, this.tx, this.ty, this.tz));
        this.add(this.scaleRow = UI.row(2, 0, UIConstants.CONTROL_HEIGHT, this.iconS, this.sx, this.sy, this.sz));
        this.add(this.rotateRow = UI.row(2, 0, UIConstants.CONTROL_HEIGHT, this.iconR, this.rx, this.ry, this.rz));
        this.add(this.pivotRow = UI.row(2, 0, UIConstants.CONTROL_HEIGHT, this.iconP, this.px, this.py, this.pz));

        this.context((menu) ->
        {
            ListType transforms = Window.getClipboardList();

            if (transforms != null && transforms.size() < 9)
            {
                transforms = null;
            }

            UITabbedContextMenu tabbedMenu = new UITabbedContextMenu();

            /* General */
            UITabbedContextMenu.Tab general = tabbedMenu.tab(UIKeys.MODELS_GENERAL, Icons.GEAR);
            this.addGeneralTabActions(general, transforms);
            general.action(Icons.COPY, UIKeys.TRANSFORMS_CONTEXT_COPY, this::copyTransformations);

            if (transforms != null)
            {
                final ListType innerList = transforms;
                general.action(Icons.PASTE, UIKeys.TRANSFORMS_CONTEXT_PASTE, () -> this.pasteAll(innerList));
            }

            general.action(Icons.CLOSE, UIKeys.TRANSFORMS_CONTEXT_RESET, this::reset);

            /* Pastes */
            UITabbedContextMenu.Tab pastes = tabbedMenu.tab(UIKeys.TRANSFORMS_CONTEXT_PASTES_OPTIONS, Icons.PASTE);

            if (transforms != null)
            {
                final ListType innerList = transforms;
                pastes.action(Icons.PASTE, UIKeys.TRANSFORMS_CONTEXT_PASTE, () -> this.pasteAll(innerList));
                pastes.action(Icons.ALL_DIRECTIONS, UIKeys.TRANSFORMS_CONTEXT_PASTE_TRANSLATION, () -> this.pasteTranslation(this.getVector(innerList, 0)));
                pastes.action(Icons.MAXIMIZE, UIKeys.TRANSFORMS_CONTEXT_PASTE_SCALE, () -> this.pasteScale(this.getVector(innerList, 3)));
                pastes.action(Icons.REFRESH, UIKeys.TRANSFORMS_CONTEXT_PASTE_ROTATION, () -> this.pasteRotation(this.getVector(innerList, 6)));
                if (innerList.size() >= 12)
                {
                    pastes.action(Icons.SPHERE, UIKeys.TRANSFORMS_CONTEXT_PASTE_PIVOT, () -> this.pastePivot(this.getVector(innerList, 9)));
                }
            }

            /* Resets */
            UITabbedContextMenu.Tab resets = tabbedMenu.tab(UIKeys.TRANSFORMS_CONTEXT_RESETS_OPTIONS, Icons.CLOSE);
            resets.action(Icons.CLOSE, UIKeys.TRANSFORMS_CONTEXT_RESET, this::reset);
            resets.action(Icons.ALL_DIRECTIONS, UIKeys.TRANSFORMS_CONTEXT_RESET_TRANSLATION, this::resetTranslation);
            resets.action(Icons.MAXIMIZE, UIKeys.TRANSFORMS_CONTEXT_RESET_SCALE, this::resetScale);
            resets.action(Icons.REFRESH, UIKeys.TRANSFORMS_CONTEXT_RESET_ROTATION, this::resetRotation);
            resets.action(Icons.SPHERE, UIKeys.TRANSFORMS_CONTEXT_RESET_PIVOT, this::resetPivot);

            /* Inverts */
            UITabbedContextMenu.Tab inverts = tabbedMenu.tab(UIKeys.TRANSFORMS_CONTEXT_INVERTS_OPTIONS, Icons.REFRESH);
            inverts.action(Icons.REFRESH, UIKeys.TRANSFORMS_CONTEXT_INVERT, this::invert);
            inverts.action(Icons.ALL_DIRECTIONS, UIKeys.TRANSFORMS_CONTEXT_INVERT_TRANSLATION, this::invertTranslation);
            inverts.action(Icons.MAXIMIZE, UIKeys.TRANSFORMS_CONTEXT_INVERT_SCALE, this::invertScale);
            inverts.action(Icons.REFRESH, UIKeys.TRANSFORMS_CONTEXT_INVERT_ROTATION, this::invertRotation);
            inverts.action(Icons.SPHERE, UIKeys.TRANSFORMS_CONTEXT_INVERT_PIVOT, this::invertPivot);

            tabbedMenu.setupTabs();

            menu.custom(tabbedMenu);
        });

        this.w(190).h(4 * UIConstants.CONTROL_HEIGHT);

        this.keys().register(Keys.COPY, this::copyTransformations).inside().label(UIKeys.TRANSFORMS_CONTEXT_COPY);
        this.keys().register(Keys.PASTE, () ->
        {
            ListType transforms = Window.getClipboardList();

            if (transforms != null && transforms.size() < 9)
            {
                transforms = null;
            }

            if (transforms != null)
            {
                this.pasteAll(transforms);
            }
        }).inside().label(UIKeys.TRANSFORMS_CONTEXT_PASTE);
    }

    protected void toggleUniformScale()
    {
        this.uniformScale = !this.uniformScale;

        this.scaleRow.removeAll();

        if (this.uniformScale)
        {
            this.scaleRow.add(this.iconS, this.sx);
        }
        else
        {
            this.scaleRow.add(this.iconS, this.sx, this.sy, this.sz);
        }

        UIElement parentContainer = this.getParentContainer();

        if (parentContainer != null)
        {
            parentContainer.resize();
        }
    }

    protected boolean isUniformScale()
    {
        return this.uniformDrag || Window.isKeyPressed(InputCodes.KEY_SPACE);
    }

    private void syncScale(double value)
    {
        if (this.isUniformScale())
        {
            this.fillS(value, value, value);
            this.setS(null, value, value, value);
        }
    }

    public void fillSetT(double x, double y, double z)
    {
        this.fillT(x, y, z);
        this.setT(null, x, y, z);
    }

    public void fillSetS(double x, double y, double z)
    {
        this.fillS(x, y, z);
        this.setS(null, x, y, z);
    }

    public void fillSetR(double x, double y, double z)
    {
        this.fillR(x, y, z);
        this.setR(null, x, y, z);
    }

    public void fillSetP(double x, double y, double z)
    {
        this.fillP(x, y, z);
        this.setP(null, x, y, z);
    }

    public void fillT(double x, double y, double z)
    {
        this.tx.setValue(x);
        this.ty.setValue(y);
        this.tz.setValue(z);
    }

    public void fillS(double x, double y, double z)
    {
        this.sx.setValue(x);
        this.sy.setValue(y);
        this.sz.setValue(z);
    }

    public void fillR(double x, double y, double z)
    {
        this.rx.setValue(x);
        this.ry.setValue(y);
        this.rz.setValue(z);
    }

    public void fillP(double x, double y, double z)
    {
        this.px.setValue(x);
        this.py.setValue(y);
        this.pz.setValue(z);
    }

    protected void internalSetT(double x, Axis axis)
    {
        try
        {
            this.setT(axis,
                axis == Axis.X ? x : this.tx.value,
                axis == Axis.Y ? x : this.ty.value,
                axis == Axis.Z ? x : this.tz.value
            );
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    protected void internalSetS(double x, Axis axis)
    {
        try
        {
            if (this.uniformScale && axis == Axis.X)
            {
                this.setS(axis, x, x, x);
                this.sy.setValue(x);
                this.sz.setValue(x);

                return;
            }

            this.setS(axis,
                axis == Axis.X ? x : this.sx.value,
                axis == Axis.Y ? x : this.sy.value,
                axis == Axis.Z ? x : this.sz.value
            );
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    protected void internalSetR(double x, Axis axis)
    {
        try
        {
            this.setR(axis,
                axis == Axis.X ? x : this.rx.value,
                axis == Axis.Y ? x : this.ry.value,
                axis == Axis.Z ? x : this.rz.value
            );
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    protected void internalSetP(double x, Axis axis)
    {
        try
        {
            this.setP(axis,
                axis == Axis.X ? x : this.px.value,
                axis == Axis.Y ? x : this.py.value,
                axis == Axis.Z ? x : this.pz.value
            );
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    public abstract void setT(Axis axis, double x, double y, double z);

    public abstract void setS(Axis axis, double x, double y, double z);

    public abstract void setR(Axis axis, double x, double y, double z);

    public abstract void setP(Axis axis, double x, double y, double z);

    public void setRQuat(Quaternionf quat)
    {}

    private void copyTransformations()
    {
        ListType list = new ListType();

        list.addDouble(this.tx.value);
        list.addDouble(this.ty.value);
        list.addDouble(this.tz.value);
        list.addDouble(this.sx.value);
        list.addDouble(this.sy.value);
        list.addDouble(this.sz.value);
        list.addDouble(this.rx.value);
        list.addDouble(this.ry.value);
        list.addDouble(this.rz.value);
        list.addDouble(this.px.value);
        list.addDouble(this.py.value);
        list.addDouble(this.pz.value);
        this.appendClipboard(list);

        Window.setClipboard(list);
    }

    public void pasteAll(ListType list)
    {
        this.pasteTranslation(this.getVector(list, 0));
        this.pasteScale(this.getVector(list, 3));
        this.pasteRotation(this.getVector(list, 6));

        if (list.size() >= 12)
        {
            this.pastePivot(this.getVector(list, 9));
        }
    }

    public void pasteTranslation(Vector3d translation)
    {
        this.fillSetT(translation.x, translation.y, translation.z);
    }

    public void pasteScale(Vector3d scale)
    {
        this.fillSetS(scale.x, scale.y, scale.z);
    }

    public void pasteRotation(Vector3d rotation)
    {
        this.fillSetR(rotation.x, rotation.y, rotation.z);
    }

    public void pastePivot(Vector3d pivot)
    {
        this.fillSetP(pivot.x, pivot.y, pivot.z);
    }

    protected Vector3d getVector(ListType list, int offset)
    {
        Vector3d result = new Vector3d();

        if (list.get(offset).isNumeric() && list.get(offset + 1).isNumeric() && list.get(offset + 2).isNumeric())
        {
            result.x = list.get(offset).asNumeric().doubleValue();
            result.y = list.get(offset + 1).asNumeric().doubleValue();
            result.z = list.get(offset + 2).asNumeric().doubleValue();
        }

        if (offset == 0)
        {
            result.x *= Window.isShiftPressed() ? -1 : 1;
        }

        if (offset >= 6)
        {
            result.y *= Window.isShiftPressed() ? -1 : 1;
            result.z *= Window.isShiftPressed() ? -1 : 1;
        }

        return result;
    }

    protected void addGeneralTabActions(UITabbedContextMenu.Tab tab, ListType transforms)
    {}

    protected void appendClipboard(ListType list)
    {}

    protected void reset()
    {
        this.fillSetT(0, 0, 0);
        this.fillSetS(1, 1, 1);
        this.fillSetR(0, 0, 0);

        if (!this.isPivotLocked())
        {
            this.fillSetP(0, 0, 0);
        }
    }

    /** A locked pivot is not shown and not touched by the full reset */
    protected boolean isPivotLocked()
    {
        return false;
    }

    public void resetTranslation()
    {
        this.fillSetT(0, 0, 0);
    }

    public void resetScale()
    {
        this.fillSetS(1, 1, 1);
    }

    public void resetRotation()
    {
        this.fillSetR(0, 0, 0);
    }

    public void resetPivot()
    {
        this.fillSetP(0, 0, 0);
    }

    public void invert()
    {
        this.fillSetT(-this.tx.value, -this.ty.value, -this.tz.value);
        this.fillSetS(-this.sx.value, -this.sy.value, -this.sz.value);
        this.fillSetR(-this.rx.value, -this.ry.value, -this.rz.value);
        this.fillSetP(-this.px.value, -this.py.value, -this.pz.value);
    }

    public void invertTranslation()
    {
        this.fillSetT(-this.tx.value, -this.ty.value, -this.tz.value);
    }

    public void invertScale()
    {
        this.fillSetS(-this.sx.value, -this.sy.value, -this.sz.value);
    }

    public void invertRotation()
    {
        this.fillSetR(-this.rx.value, -this.ry.value, -this.rz.value);
    }

    public void invertPivot()
    {
        this.fillSetP(-this.px.value, -this.py.value, -this.pz.value);
    }

    @Override
    protected boolean subMouseClicked(UIContext context)
    {
        if (this.sx.area.isInside(context) || this.sy.area.isInside(context) || this.sz.area.isInside(context))
        {
            if (context.mouseButton == 1 && (this.sx.isDragging() || this.sy.isDragging() || this.sz.isDragging()))
            {
                this.uniformDrag = true;

                return true;
            }
        }

        return super.subMouseClicked(context);
    }

    @Override
    protected boolean subMouseReleased(UIContext context)
    {
        if (context.mouseButton == 1)
        {
            this.uniformDrag = false;
        }

        return super.subMouseReleased(context);
    }

    public boolean isScaleRowCollapsed()
    {
        return this.uniformScale;
    }

    public boolean isUserEditing()
    {
        return this.tx.isDragging() || this.ty.isDragging() || this.tz.isDragging()
            || this.sx.isDragging() || this.sy.isDragging() || this.sz.isDragging()
            || this.rx.isDragging() || this.ry.isDragging() || this.rz.isDragging()
            || this.px.isDragging() || this.py.isDragging() || this.pz.isDragging();
    }

    protected Transform getEditedTransform()
    {
        return null;
    }

    @Override
    protected boolean subKeyPressed(UIContext context)
    {
        if (this.sx.isDragging() || this.sy.isDragging() || this.sz.isDragging())
        {
            if (context.isHeld(InputCodes.KEY_SPACE))
            {
                return true;
            }
        }

        return super.subKeyPressed(context);
    }
}
