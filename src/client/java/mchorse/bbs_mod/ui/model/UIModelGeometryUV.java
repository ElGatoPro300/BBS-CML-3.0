package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelUV;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.utils.UITabStrip;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import org.joml.Vector2f;

/** Texture-space selection, pixel-snapped UV movement and corner resizing. */
final class UIModelGeometryUV extends UIElement
{
    private static final String[] FACES = {"front", "right", "back", "left", "top", "bottom"};
    final UITabStrip faces = new UITabStrip(ScrollDirection.HORIZONTAL);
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
    private boolean resizeLeft;
    private boolean resizeTop;
    private boolean panning;
    private ModelUV before;

    UIModelGeometryUV(UIModelGeometryEditor editor)
    {
        this.editor = editor;
        this.faces.active(() -> this.face).hoverLabels(UIModelGeometryUV::label);
        for (int i = 0; i < FACES.length; i++)
        {
            int selected = i;
            UIButton tab = new UIButton(label(i), button ->
            {
                this.face = selected;
                this.editor.refill();
            });
            tab.color(0x00000000, 0x403C9FFF);
            tab.w(1F / FACES.length).h(20);
            this.faces.addTab(tab);
        }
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

    UIElement createPanel(UIScrollView properties)
    {
        UIElement panel = new UIElement()
        {
            @Override
            public void resize()
            {
                super.resize();
                int canvas = Math.max(0, Math.min(this.area.w + 20, this.area.h - 112));
                UIModelGeometryUV.this.relative(this).y(20).w(1F).h(canvas);
                properties.relative(this).y(20 + canvas).w(1F).h(92);
                UIModelGeometryUV.this.resize();
                properties.resize();
            }
        };
        this.faces.relative(panel).w(1F).h(20);
        panel.add(this.faces, this, properties);
        return panel;
    }

    void fillProperties(UIScrollView properties)
    {
        for (int i = 0; i < FACES.length; i++)
        {
            this.faces.getTab(i).w(this.editor.panel.getContext().batcher.getFont().getWidth(label(i).get()) + 6);
        }
        this.faces.resize();
        if (this.editor.session.cube < 0)
        {
            return;
        }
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
            fields[i].tooltip(switch (i)
            {
                case 0 -> UIKeys.GENERAL_X;
                case 1 -> UIKeys.GENERAL_Y;
                case 2 -> UIKeys.CAMERA_PANELS_IMAGE_WIDTH;
                default -> UIKeys.CAMERA_PANELS_IMAGE_HEIGHT;
            });
        }
        properties.add(UI.row(fields));
        UIIcon rotate = this.icon(Icons.REFRESH, UIKeys.TRANSFORMS_ROTATE, () -> this.mutateFace(0));
        UIIcon flipH = this.icon(Icons.HORIZONTAL_ARROW, UIKeys.GIZMO_FLIP_HORIZONTAL, () -> this.mutateFace(1));
        UIIcon flipV = this.icon(Icons.VERTICAL_ARROW, UIKeys.GIZMO_FLIP_VERTICAL, () -> this.mutateFace(2));
        UIIcon box = this.icon(Icons.BLOCK, UIKeys.MODELS_GEOMETRY_BOX_UV, () ->
        {
            this.editor.edit(cube ->
            {
                ModelCube model = new ModelCube();
                model.fromData(cube);
                model.setupBoxUV(new Vector2f(), false);
                cube.put("uvs", model.toData().getMap("uvs"));
            });
            this.editor.refill();
        });
        UIIcon fit = new UIIcon(Icons.FULLSCREEN, button ->
        {
            this.zoom = 1F;
            this.panX = this.panY = 0F;
        });
        fit.tooltip(UIKeys.TEX_FIT_VIEW);
        UIIcon texture = new UIIcon(Icons.IMAGE, button -> this.editor.panel.pickTexture());
        texture.tooltip(UIKeys.FORMS_EDITOR_MODEL_PICK_TEXTURE);
        properties.add(UI.iconRow(rotate, flipH, flipV, box, fit, texture));
        properties.add(new TextureEntry());
    }

    private UIIcon icon(Icon image, IKey label, Runnable action)
    {
        UIIcon icon = new UIIcon(image, button -> action.run());
        icon.tooltip(label);
        icon.setEnabled(this.editor.editable());
        return icon;
    }

    private final class TextureEntry extends UIElement
    {
        TextureEntry()
        {
            this.h(30);
            this.tooltip(UIKeys.FORMS_EDITOR_MODEL_PICK_TEXTURE);
        }

        @Override
        protected boolean subMouseClicked(UIContext context)
        {
            if (this.area.isInside(context) && context.mouseButton == 0)
            {
                UIModelGeometryUV.this.editor.panel.pickTexture();
                return true;
            }
            return false;
        }

        @Override
        public void render(UIContext context)
        {
            this.area.render(context.batcher, this.area.isInside(context) ? 0x503C9FFF : 0x50151922);
            Link link = UIModelGeometryUV.this.editor.panel.preview.texture();
            if (link != null)
            {
                Texture texture = BBSModClient.getTextures().getTexture(link);
                context.batcher.fullTexturedBox(texture, this.area.x + 2, this.area.y + 2, 26, 26);
                String name = link.path.substring(link.path.lastIndexOf('/') + 1);
                context.batcher.textShadow(context.batcher.getFont().limitToWidth(name, this.area.w - 36), this.area.x + 34, this.area.y + 4, 0xFFFFFFFF);
                MapType model = UIModelGeometryUV.this.editor.document().source().getMap("model");
                context.batcher.text(model.getList("texture").getInt(0) + " x " + model.getList("texture").getInt(1), this.area.x + 34, this.area.y + 17, 0xFF8794A6);
            }
            else
            {
                context.batcher.text(UIKeys.FORMS_EDITOR_MODEL_PICK_TEXTURE.get(), this.area.x + 4, this.area.y + 10, 0xFFCCCCCC);
            }
            super.render(context);
        }
    }

    private void mutateFace(int operation)
    {
        ModelUV uv = this.face(this.face);
        if (operation == 0)
        {
            uv.rotation = (uv.rotation + 90F) % 360F;
        }
        else if (operation == 1)
        {
            uv.origin.x += uv.size.x;
            uv.size.x = -uv.size.x;
        }
        else
        {
            uv.origin.y += uv.size.y;
            uv.size.y = -uv.size.y;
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
                this.resizeLeft = Math.abs(x - uv.sx()) * this.pixel < 6F;
                this.resizeTop = Math.abs(y - uv.sy()) * this.pixel < 6F;
                this.resizing = (this.resizeLeft || Math.abs(x - uv.ex()) * this.pixel < 6F)
                    && (this.resizeTop || Math.abs(y - uv.ey()) * this.pixel < 6F);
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
        this.imageX = this.area.mx() - width * this.pixel / 2F + this.panX;
        this.imageY = this.area.my() - height * this.pixel / 2F + this.panY;
        context.batcher.clip(this.area, context);
        context.batcher.iconArea(Icons.CHECKBOARD, 0xFF343840, (int) this.imageX, (int) this.imageY, (int) (width * this.pixel), (int) (height * this.pixel));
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
                    uv.origin.add(this.resizeLeft ? dx : 0F, this.resizeTop ? dy : 0F);
                    uv.size.add(this.resizeLeft ? -dx : dx, this.resizeTop ? -dy : dy);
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
                if (i == this.face)
                {
                    for (int cornerX : new int[]{x, x2})
                    {
                        for (int cornerY : new int[]{y, y2})
                        {
                            context.batcher.box(cornerX - 2, cornerY - 2, cornerX + 2, cornerY + 2, 0xFFFFFFFF);
                        }
                    }
                }
            }
        }
        context.batcher.unclip(context);
        super.render(context);
    }
}
