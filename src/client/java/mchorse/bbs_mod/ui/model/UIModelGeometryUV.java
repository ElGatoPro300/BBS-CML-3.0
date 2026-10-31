package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelUV;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;

import org.joml.Vector2f;

/** Texture-space selection, pixel-snapped UV movement and corner resizing. */
final class UIModelGeometryUV extends UIElement
{
    private static final String[] FACES = {"front", "right", "back", "left", "top", "bottom"};
    private final UIModelGeometryEditor editor;
    private int face;
    private float zoom = 1F;
    private float panX;
    private float panY;
    private float pixel;
    private float imageX;
    private float imageY;
    private int mouseX;
    private int mouseY;
    private boolean dragging;
    private boolean resizing;
    private boolean panning;
    private ModelUV before;

    UIModelGeometryUV(UIModelGeometryEditor editor)
    {
        this.editor = editor;
    }

    private static IKey label(int face)
    {
        return switch (face)
        {
            case 0 -> UIKeys.ACTIONS_BLOCK_DIRECTION_NORTH;
            case 1 -> UIKeys.ACTIONS_BLOCK_DIRECTION_EAST;
            case 2 -> UIKeys.ACTIONS_BLOCK_DIRECTION_SOUTH;
            case 3 -> UIKeys.ACTIONS_BLOCK_DIRECTION_WEST;
            case 4 -> UIKeys.ACTIONS_BLOCK_DIRECTION_UP;
            default -> UIKeys.ACTIONS_BLOCK_DIRECTION_DOWN;
        };
    }

    void fillProperties(UIScrollView properties)
    {
        if (this.editor.session.cube < 0)
        {
            return;
        }
        UIButton choose = new UIButton(label(this.face), b ->
        {
            this.face = (this.face + 1) % FACES.length;
            this.editor.refill();
        });
        properties.add(UI.label(IKey.constant("UV")), choose);
        ModelUV uv = this.face(this.face);
        UITrackpad[] fields = new UITrackpad[4];
        for (int i = 0; i < fields.length; i++)
        {
            int component = i;
            fields[i] = new UITrackpad(value ->
            {
                ModelUV edited = this.face(this.face);
                if (component < 2)
                {
                    edited.origin.setComponent(component, value.floatValue());
                }
                else
                {
                    edited.size.setComponent(component - 2, value.floatValue());
                }
                this.editor.edit(cube ->
                {
                    MapType uvs = cube.getMap("uvs");
                    uvs.put(FACES[this.face], edited.toData());
                    cube.put("uvs", uvs);
                });
            });
            fields[i].setValue(i < 2 ? uv.origin.get(i) : uv.size.get(i - 2));
            fields[i].setEnabled(this.editor.editable());
        }
        properties.add(UI.row(fields));
        properties.add(new UIButton(UIKeys.TRANSFORMS_ROTATE, b -> this.mutateFace(0)),
            new UIButton(UIKeys.GIZMO_FLIP_HORIZONTAL, b -> this.mutateFace(1)));
        properties.add(new UIButton(UIKeys.MODELS_GEOMETRY_BOX_UV, b ->
        {
            if (!this.editor.editable())
            {
                return;
            }
            this.editor.edit(cube ->
            {
                ModelCube model = new ModelCube();
                model.fromData(cube);
                model.setupBoxUV(new Vector2f(), false);
                cube.put("uvs", model.toData().getMap("uvs"));
            });
            this.editor.refill();
        }));
    }

    private void mutateFace(int operation)
    {
        ModelUV uv = this.face(this.face);
        if (operation == 0)
        {
            uv.rotation = (uv.rotation + 90F) % 360F;
        }
        else
        {
            uv.origin.x += uv.size.x;
            uv.size.x = -uv.size.x;
        }
        this.editor.edit(cube ->
        {
            MapType uvs = cube.getMap("uvs");
            uvs.put(FACES[this.face], uv.toData());
            cube.put("uvs", uvs);
        });
        this.editor.refill();
    }

    private ModelUV face(int index)
    {
        ModelUV uv = new ModelUV();
        uv.fromData(this.editor.element().getMap("uvs").getList(FACES[index]));
        return uv;
    }

    @Override
    protected boolean subMouseClicked(UIContext context)
    {
        if (!this.area.isInside(context) || this.editor.session == null)
        {
            return false;
        }
        this.mouseX = context.mouseX;
        this.mouseY = context.mouseY;
        if (context.mouseButton == 2)
        {
            this.panning = true;
            return true;
        }
        if (context.mouseButton != 0 || !this.editor.editable() || this.editor.session.cube < 0)
        {
            return false;
        }
        float x = (context.mouseX - this.imageX) / this.pixel;
        float y = (context.mouseY - this.imageY) / this.pixel;
        for (int i = 0; i < FACES.length; i++)
        {
            int candidate = i == 0 ? this.face : (this.face + i) % FACES.length;
            ModelUV uv = this.face(candidate);
            if (x >= Math.min(uv.sx(), uv.ex()) - 3F / this.pixel && x <= Math.max(uv.sx(), uv.ex()) + 3F / this.pixel
                && y >= Math.min(uv.sy(), uv.ey()) - 3F / this.pixel && y <= Math.max(uv.sy(), uv.ey()) + 3F / this.pixel)
            {
                this.face = candidate;
                this.before = uv;
                this.resizing = Math.abs(x - uv.ex()) * this.pixel < 6F && Math.abs(y - uv.ey()) * this.pixel < 6F;
                this.dragging = true;
                this.editor.session.commands.begin();
                return true;
            }
        }
        return false;
    }

    @Override
    protected boolean subMouseReleased(UIContext context)
    {
        if (this.dragging)
        {
            this.dragging = false;
            this.editor.session.commands.end();
            this.editor.refill();
        }
        this.panning = false;
        return super.subMouseReleased(context);
    }

    @Override
    protected boolean subMouseScrolled(UIContext context)
    {
        if (!this.area.isInside(context))
        {
            return false;
        }
        this.zoom = Math.max(0.25F, Math.min(16F, this.zoom * (context.mouseWheel > 0 ? 1.15F : 1F / 1.15F)));
        return true;
    }

    @Override
    public void render(UIContext context)
    {
        if (this.editor.session == null)
        {
            return;
        }
        MapType model = this.editor.document().source().getMap("model");
        int width = model.getList("texture").getInt(0);
        int height = model.getList("texture").getInt(1);
        this.pixel = Math.max(0.1F, Math.min((this.area.w - 20F) / width, (this.area.h - 20F) / height) * this.zoom);
        if (this.panning)
        {
            this.panX += context.mouseX - this.mouseX;
            this.panY += context.mouseY - this.mouseY;
            this.mouseX = context.mouseX;
            this.mouseY = context.mouseY;
        }
        context.batcher.text("UV", this.area.x + 8, this.area.y + 8, 0xFFFFFFFF);
        context.batcher.text(width + " x " + height, this.area.x + 32, this.area.y + 8, 0xFF8794A6);
        this.imageX = this.area.mx() - width * this.pixel / 2F + this.panX;
        this.imageY = this.area.my() - height * this.pixel / 2F + this.panY;
        context.batcher.clip(this.area, context);
        context.batcher.box(this.imageX, this.imageY, this.imageX + width * this.pixel, this.imageY + height * this.pixel, 0xFF303038);
        if (this.editor.panel.preview.texture() != null)
        {
            Texture texture = BBSModClient.getTextures().getTexture(this.editor.panel.preview.texture());
            context.batcher.fullTexturedBox(texture, this.imageX, this.imageY, width * this.pixel, height * this.pixel);
        }
        if (this.editor.session.cube >= 0)
        {
            if (this.dragging)
            {
                float dx = Math.round((context.mouseX - this.mouseX) / this.pixel);
                float dy = Math.round((context.mouseY - this.mouseY) / this.pixel);
                ModelUV uv = new ModelUV();
                uv.fromData(this.before.toData());
                if (this.resizing)
                {
                    uv.size.add(dx, dy);
                }
                else
                {
                    uv.origin.add(dx, dy);
                }
                this.editor.session.commands.update(root -> root.getMap("model").getMap("groups").getMap(this.editor.session.bone)
                    .getList("cubes").getMap(this.editor.session.cube).getMap("uvs").put(FACES[this.face], uv.toData()));
                this.editor.edited();
            }
            for (int i = 0; i < FACES.length; i++)
            {
                ModelUV uv = this.face(i);
                int x = (int) (this.imageX + Math.min(uv.sx(), uv.ex()) * this.pixel);
                int y = (int) (this.imageY + Math.min(uv.sy(), uv.ey()) * this.pixel);
                int x2 = (int) (this.imageX + Math.max(uv.sx(), uv.ex()) * this.pixel);
                int y2 = (int) (this.imageY + Math.max(uv.sy(), uv.ey()) * this.pixel);
                context.batcher.box(x, y, x2, y2, i == this.face ? 0x503C9FFF : 0x183C9FFF);
                context.batcher.outline(x, y, x2, y2, i == this.face ? 0xFFFFFFFF : 0xFF3C9FFF);
            }
        }
        context.batcher.unclip(context);
        super.render(context);
    }
}
