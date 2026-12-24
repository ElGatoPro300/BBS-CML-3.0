package mchorse.bbs_mod.modifiers.types.outlinegeometry;

import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineStructureNotices;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierColor;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineFace;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryColorMode;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryModifier;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryModifierType;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineTextureMode;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierModeRows;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierChoiceStrip;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.modifiers.ui.timeline.ModifierAnimatableSink;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * Inspector for {@link OutlineGeometryModifier}: the color mode, the main color, the width, the rainbow, the colors of the
 * six sides and the filters. In a film or an animation state the colors, the width and the rainbow are keyed through the
 * animatable sink; the mode and the filters are stored on the modifier either way (they are not keyed).
 */
public class UIOutlineGeometryModifierPanel extends UIModifierPanel
{
    /** One icon per color mode, in the order of OutlineGeometryColorMode: solid, faces, rainbow, gradient. */
    private static final Icon[] MODE_ICONS = {Icons.COLOR, Icons.SHAPES, Icons.SPHERE, Icons.FADING};

    public final UIModifierChoiceStrip mode;
    /** Around the form, a value in between, or around every cube: one keyed number, whose value in between is given with {@link #innerOpacity}. */
    public final UIModifierChoiceStrip perCube;
    public final UITrackpad innerOpacity;
    private final ModifierModeRows modeRows = new ModifierModeRows();
    private UISection styleSection;
    private UIElement[] styleRows;
    private UIElement innerOpacityRow;

    /* The sections of the color modes: only the one of the stored mode is mounted */
    private UIElement rainbowSection;
    private UIElement rainbowTransformSection;
    private UIElement facesSection;
    private UIElement gradientSection;
    private OutlineGeometryColorMode shownMode;
    public final UIColor color;
    public final UITrackpad width;
    public final UITrackpad rainbowSpeed;
    public final UITrackpad rainbowScale;
    public final UIToggle rainbowGradient;
    public final UITrackpad rainbowPhase;
    public final UIToggle deterministic;
    public final Map<OutlineFace, UIColor> faces = new EnumMap<>(OutlineFace.class);
    public final UITrackpad minBlock;
    public final UIToggle omitInner;
    public final UIToggle alphaMask;
    public final UIToggle flatWalls;
    public final UIToggle luminous;
    public final UITrackpad glow;
    public final UITrackpad glowRadius;
    public final UICirculate textureMode;
    public final UITrackpad textureMix;
    public final UIButton pickTexture;
    private final UIElement textureRow = new UIElement().h(20);
    private final UIOutlineGradientEditor gradient;
    private final UIOutlineTransformGrid rainbowGrid;

    /** What the outline of a structure form could not do (see {@link OutlineStructureNotices}); in the column only while it is so. */
    private final UIText structureFaces = new UIText().color(Colors.ORANGE, true);
    private final UIText structureBlockEntities = new UIText().color(Colors.ORANGE, true);

    private OutlineGeometryModifier outline;
    private boolean suppressSync;

    public UIOutlineGeometryModifierPanel()
    {
        /* Not keyed: stored on the modifier in a film too */
        this.mode = new UIModifierChoiceStrip((b) ->
        {
            if (this.outline != null && !this.suppressSync)
            {
                this.outline.colorMode.set(OutlineGeometryColorMode.values()[b.getValue()].id);
                this.refreshModeSections();
            }
        });

        for (OutlineGeometryColorMode colorMode : OutlineGeometryColorMode.values())
        {
            this.mode.option(MODE_ICONS[colorMode.ordinal()], UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_MODE_VALUE.get(colorMode.id));
        }

        this.perCube = new UIModifierChoiceStrip((b) -> this.writePerCube(b.getValue()));
        this.perCube.option(Icons.OUTLINE, UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_PER_CUBE_VALUE.get("form"));
        this.perCube.option(Icons.FADING, UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_PER_CUBE_VALUE.get("mix"));
        this.perCube.option(Icons.LIMB, UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_PER_CUBE_VALUE.get("cubes"));

        /* The row stays while it is dragged to an end: the strip shows the choice it got to */
        this.innerOpacity = this.keyedFloat(OutlineGeometryModifier.class, OutlineGeometryModifier.PER_CUBE, (m, v) ->
        {
            m.perCube.set(v);
            this.perCube.setValue(perCubeIndex(v));
        });

        this.color = new UIColor((c) -> this.writeMain(c)).withAlpha();
        this.color.picker.gesture(this::beginGesture, this::endGesture);

        this.width = this.keyedFloat(OutlineGeometryModifier.class, "width", (m, v) -> m.width.set(v));

        this.rainbowSpeed = this.keyedFloat(OutlineGeometryModifier.class, "rainbow_speed", (m, v) -> m.rainbowSpeed.set(v));

        this.rainbowScale = this.keyedFloat(OutlineGeometryModifier.class, "rainbow_scale", (m, v) -> m.rainbowScale.set(v));

        /* Keyed like the other rainbow values: held between keys */
        this.rainbowGradient = new UIToggle(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_RAINBOW_GRADIENT_LABEL, false, (b) ->
        {
            if (this.outline == null || this.suppressSync)
            {
                return;
            }

            if (this.animatableSink != null)
            {
                this.animatableSink.writeBoolean("rainbow_gradient", b.getValue());
            }
            else
            {
                this.outline.rainbowGradient.set(b.getValue());
            }
        });

        this.rainbowPhase = this.keyedFloat(OutlineGeometryModifier.class, "rainbow_phase", (m, v) -> m.rainbowPhase.set(v));

        /* Keyed like the other rainbow values: held between keys */
        this.deterministic = new UIToggle(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_DETERMINISTIC, true, (b) ->
        {
            if (this.outline == null || this.suppressSync)
            {
                return;
            }

            if (this.animatableSink != null)
            {
                this.animatableSink.writeBoolean("deterministic", b.getValue());
            }
            else
            {
                this.outline.deterministic.set(b.getValue());
            }
        });

        for (OutlineFace face : OutlineFace.values())
        {
            UIColor picker = new UIColor((c) -> this.writeFace(face, c)).withAlpha();

            picker.picker.gesture(this::beginGesture, this::endGesture);

            picker.direction(Direction.LEFT);
            this.faces.put(face, picker);
        }

        /* The filters are stored values */
        this.minBlock = new UITrackpad((v) ->
        {
            if (this.outline != null && !this.suppressSync)
            {
                this.outline.minBlock.set(v.floatValue());
            }
        });

        this.omitInner = this.storedToggle(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_OMIT_INNER, false, (m, v) -> m.omitInner.set(v));

        this.alphaMask = this.storedToggle(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_ALPHA_MASK, true, (m, v) -> m.alphaMask.set(v));

        this.flatWalls = this.storedToggle(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_FLAT_WALLS, true, (m, v) -> m.flatWalls.set(v));

        /* Not keyed: the mode is stored on the modifier in a film too */
        this.textureMode = new UICirculate((b) ->
        {
            if (this.outline != null && !this.suppressSync)
            {
                this.outline.textureMode.set(OutlineTextureMode.values()[b.getValue()].id);
            }
        });

        for (OutlineTextureMode texture : OutlineTextureMode.values())
        {
            this.textureMode.addLabel(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TEXTURE_MODE_VALUE.get(texture.id));
        }

        this.textureMix = this.keyedFloat(OutlineGeometryModifier.class, "texture_mix", (m, v) -> m.textureMix.set(v));

        /* The image is keyed like the texture tracks of the forms; in the form editor it is the stored one */
        this.pickTexture = new UIButton(UIKeys.FORMS_EDITORS_BILLBOARD_PICK_TEXTURE, (b) ->
        {
            if (this.outline == null)
            {
                return;
            }

            Link current = this.animatableSink != null ? this.animatableSink.readLink(OutlineGeometryModifier.TEXTURE, this.outline.texture.get()) : this.outline.texture.get();

            UITexturePicker.open(b.getContext(), current, (link) ->
            {
                if (this.animatableSink != null)
                {
                    this.animatableSink.writeLink(OutlineGeometryModifier.TEXTURE, link);
                }
                else
                {
                    this.outline.texture.set(link);
                }
            });
        });

        this.mountTextureRow();

        /* Not keyed: stored on the modifier in a film too */
        this.luminous = this.storedToggle(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_LUMINOUS, true, (m, v) -> m.luminous.set(v));
        this.glow = this.keyedFloat(OutlineGeometryModifier.class, "glow", (m, v) -> m.glow.set(v));
        this.glowRadius = this.keyedFloat(OutlineGeometryModifier.class, "glow_radius", (m, v) -> m.glowRadius.set(v));
        this.gradient = new UIOutlineGradientEditor(this);
        this.rainbowGrid = new UIOutlineTransformGrid(this, OutlineGeometryModifier.RAINBOW_TRANSFORM, "rainbow");

        this.configureControls();

        this.mountLayout();
    }

    /** The limits, tips and key markers of the controls the constructor made. */
    private void configureControls()
    {
        this.color.direction(Direction.LEFT);
        this.width.limit(0D, OutlineGeometryStyle.MAX_WIDTH);
        this.rainbowSpeed.limit(0D, OutlineGeometryStyle.MAX_SPEED);

        /* No upper bound on the control (it would be a slider): the style takes the scale to its range */
        this.rainbowScale.limit(OutlineGeometryStyle.MIN_SCALE);
        this.minBlock.limit(0D, OutlineGeometryStyle.MAX_MIN_BLOCK);

        /* A tip on every option; the ones a shader pack changes are marked with a star in their label and say what it changes */
        this.mode.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TIP.get("mode"));
        this.perCube.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TIP.get("per_cube"));
        this.innerOpacity.limit(OutlineGeometryStyle.AROUND_FORM, OutlineGeometryStyle.AROUND_CUBES);
        this.innerOpacity.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_PER_CUBE_DESCRIPTION);
        this.color.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TIP.get("color"));
        this.width.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TIP.get("width"));
        this.rainbowSpeed.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TIP.get("rainbow_speed"));
        this.rainbowScale.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TIP.get("rainbow_scale"));
        this.rainbowGradient.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TIP.get("rainbow_gradient"));
        this.rainbowPhase.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TIP.get("rainbow_phase"));
        this.deterministic.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TIP.get("deterministic"));
        this.minBlock.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TIP.get("min_block"));
        this.omitInner.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TIP.get("omit_inner"));
        this.alphaMask.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TIP.get("alpha_mask"));
        this.flatWalls.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TIP.get("flat_walls"));

        for (UIColor picker : this.faces.values())
        {
            picker.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TIP.get("face"));
        }

        this.textureMix.limit(0D, 1D);
        this.textureMode.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TIP.get("texture_mode"));
        this.textureMix.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TIP.get("texture_mix"));
        this.pickTexture.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TIP.get("texture"));
        this.glow.limit((double) OutlineGeometryStyle.MIN_GLOW, (double) OutlineGeometryStyle.MAX_GLOW);
        this.glow.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TIP.get("glow"));
        this.glowRadius.limit(0D, OutlineGeometryStyle.MAX_GLOW_RADIUS);
        this.glowRadius.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TIP.get("glow_radius"));
        this.luminous.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TIP.get("luminous"));

        /* What the keyed controls that are not trackpads write, for the key markers of the sections */
        this.keyedParams(this.color, "color_r", "color_g", "color_b", "color_a");
        this.keyedParams(this.perCube, OutlineGeometryModifier.PER_CUBE);
        this.keyedParams(this.rainbowGradient, "rainbow_gradient");
        this.keyedParams(this.deterministic, "deterministic");
        this.keyedParams(this.pickTexture, OutlineGeometryModifier.TEXTURE);

        for (OutlineFace face : OutlineFace.values())
        {
            String prefix = "face_" + face.id + "_";

            this.keyedParams(this.faces.get(face), prefix + "r", prefix + "g", prefix + "b", prefix + "a");
        }
    }

    /** The row of the image: the button that picks it and an X that goes back to the texture of the form. */
    private void mountTextureRow()
    {
        /* The X goes back to the texture of the form: the stored image is cleared, a keyed one gets a key with no image */
        UIIcon clearTexture = new UIIcon(Icons.CLOSE, (b) ->
        {
            if (this.outline == null)
            {
                return;
            }

            if (this.animatableSink != null)
            {
                this.animatableSink.clearLink(OutlineGeometryModifier.TEXTURE);
            }
            else
            {
                this.outline.texture.set(null);
            }
        });

        clearTexture.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_CLEAR_TEXTURE);
        this.pickTexture.relative(this.textureRow).xy(0, 0).w(1F, -22).h(20);
        clearTexture.relative(this.textureRow).x(1F, -20).y(0).wh(20, 20);
        this.textureRow.add(this.pickTexture, clearTexture);
    }

    /** A toggle of a stored (not keyed) value of the modifier; nothing is written while the panel fills itself. */
    private UIToggle storedToggle(IKey label, boolean value, BiConsumer<OutlineGeometryModifier, Boolean> write)
    {
        return new UIToggle(label, value, (b) ->
        {
            if (this.outline != null && !this.suppressSync)
            {
                write.accept(this.outline, b.getValue());
            }
        });
    }

    /** For the editors of the gradient and of the rainbow transform, which live beside this panel. */
    UITrackpad floatTrackpad(String param, BiConsumer<OutlineGeometryModifier, Float> write)
    {
        return this.keyedFloat(OutlineGeometryModifier.class, param, write);
    }

    @Override
    protected boolean showsTypeControl(UIElement element)
    {
        if (element == this.rainbowSection || element == this.rainbowTransformSection)
        {
            return this.shownMode == OutlineGeometryColorMode.RAINBOW;
        }

        if (element == this.facesSection)
        {
            return this.shownMode == OutlineGeometryColorMode.FACES;
        }

        if (element == this.gradientSection)
        {
            return this.shownMode == OutlineGeometryColorMode.GRADIENT;
        }

        return true;
    }

    /** The color mode is stored, so the sections of the other modes are left out (as the particle editor does). */
    private void refreshModeSections()
    {
        OutlineGeometryColorMode mode = this.outline == null ? null : this.outline.getColorMode();

        if (mode != this.shownMode)
        {
            this.shownMode = mode;
            this.remountTypeControls();
        }
    }

    @Override
    protected void addTypeControls()
    {
        this.innerOpacityRow = UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_INNER_OPACITY, this.innerOpacity);
        this.styleRows = new UIElement[] {
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_MODE, this.mode),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_PER_CUBE, this.perCube),
            this.innerOpacityRow,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_COLOR, this.color),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_WIDTH, this.width),
            this.luminous
        };
        this.styleSection = UIModifierSections.section("outline_geometry.style", UIKeys.C_MODIFIER_TYPE.get(OutlineGeometryModifierType.ID), true, this.styleRows);
        this.addTypeControl(this.styleSection);

        /* The rainbow and the transform that lays it over the model, apart: the grid alone is as tall as the five rows */
        this.rainbowSection = UIModifierSections.section(
            "outline_geometry.rainbow", UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_RAINBOW_SECTION, false,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_RAINBOW_SPEED, this.rainbowSpeed),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_RAINBOW_SCALE, this.rainbowScale),
            this.rainbowGradient,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_RAINBOW_PHASE, this.rainbowPhase),
            this.deterministic
        );
        this.rainbowTransformSection = UIModifierSections.section(
            "outline_geometry.rainbow_transform", UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_RAINBOW_TRANSFORM_GROUP, false,
            this.rainbowGrid.rows()
        );
        this.addTypeControl(this.rainbowSection);
        this.addTypeControl(this.rainbowTransformSection);

        UIElement[] rows = new UIElement[OutlineFace.values().length];

        for (OutlineFace face : OutlineFace.values())
        {
            rows[face.ordinal()] = UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_FACE.get(face.id), this.faces.get(face));
        }

        this.facesSection = UIModifierSections.section(
            "outline_geometry.faces", UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_FACES_SECTION, false, rows
        );
        this.gradientSection = this.gradient.section();
        this.addTypeControl(this.facesSection);
        this.addTypeControl(this.gradientSection);
        this.addTypeControl(UIModifierSections.section(
            "outline_geometry.texture", UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TEXTURE_SECTION, false,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TEXTURE_MODE, this.textureMode),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TEXTURE_MIX, this.textureMix),
            this.textureRow
        ));
        this.addTypeControl(UIModifierSections.section(
            "outline_geometry.glow", UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_GLOW_SECTION, false,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_GLOW, this.glow),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_GLOW_RADIUS, this.glowRadius)
        ));
        this.addTypeControl(UIModifierSections.section(
            "outline_geometry.filters", UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_FILTERS_SECTION, false,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_MIN_BLOCK, this.minBlock),
            this.omitInner,
            this.alphaMask,
            this.flatWalls
        ));
    }

    @Override
    public void render(UIContext context)
    {
        this.syncStructureNotices();
        super.render(context);
    }

    /** Says what the outline of a structure form left out (too many faces, too many block entities), and takes the notice away when it is so no more. */
    private void syncStructureNotices()
    {
        boolean structure = this.form instanceof StructureForm;
        int faces = structure ? OutlineStructureNotices.facesLimit(this.form) : 0;
        int entities = structure ? OutlineStructureNotices.blockEntitiesLimit(this.form) : -1;
        boolean changed = this.syncNotice(this.structureFaces, faces > 0 ? UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_NOTICE_STRUCTURE_FACES.format(faces) : null);

        changed |= this.syncNotice(this.structureBlockEntities, entities >= 0 ? UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_NOTICE_STRUCTURE_BLOCK_ENTITIES.format(entities) : null);

        if (changed)
        {
            this.relayout();
        }
    }

    /** @return whether the notice was put in the column or taken out of it */
    private boolean syncNotice(UIText text, IKey key)
    {
        boolean mounted = text.getParent() == this;

        if (key == null)
        {
            text.removeFromParent();

            return mounted;
        }

        text.text(key);

        if (!mounted)
        {
            this.prepend(text);
        }

        return !mounted;
    }

    @Override
    public void fill(Modifier modifier)
    {
        this.outline = modifier instanceof OutlineGeometryModifier ? (OutlineGeometryModifier) modifier : null;
        this.gradient.bind(this.outline);
        this.rainbowGrid.bind(this.outline);
        super.fill(modifier);
    }

    @Override
    protected void fillTypeFields()
    {
        if (this.outline == null)
        {
            return;
        }

        this.suppressSync = true;

        try
        {
            this.mode.setValue(this.outline.getColorMode().ordinal());
            this.fillPerCube();
            this.refreshModeSections();
            this.color.setColor(this.readMain());

            for (OutlineFace face : OutlineFace.values())
            {
                this.faces.get(face).setColor(this.readFace(face));
            }

            this.rainbowGradient.setValue(this.animatableSink != null ? this.animatableSink.readBoolean("rainbow_gradient", this.outline.rainbowGradient.get()) : this.outline.rainbowGradient.get());
            this.deterministic.setValue(this.animatableSink != null ? this.animatableSink.readBoolean("deterministic", this.outline.deterministic.get()) : this.outline.deterministic.get());
            this.minBlock.setValue(this.outline.minBlock.get());
            this.omitInner.setValue(this.outline.omitInner.get());
            this.alphaMask.setValue(this.outline.alphaMask.get());
            this.flatWalls.setValue(this.outline.flatWalls.get());
            this.luminous.setValue(this.outline.luminous.get());
            this.textureMode.setValue(this.outline.getTextureMode().ordinal());
        }
        finally
        {
            this.suppressSync = false;
        }

        this.width.setValue(this.read("width", this.outline.width.get()));
        this.rainbowSpeed.setValue(this.read("rainbow_speed", this.outline.rainbowSpeed.get()));
        this.rainbowScale.setValue(this.read("rainbow_scale", this.outline.rainbowScale.get()));
        this.rainbowPhase.setValue(this.read("rainbow_phase", this.outline.rainbowPhase.get()));
        this.textureMix.setValue(this.read("texture_mix", this.outline.textureMix.get()));
        this.glow.setValue(this.read("glow", this.outline.glow.get()));
        this.glowRadius.setValue(this.read("glow_radius", this.outline.glowRadius.get()));
        this.gradient.fillFields();
        this.rainbowGrid.fill();
    }

    float read(String param, float stored)
    {
        return this.animatableSink != null ? this.animatableSink.readFloat(param, stored) : stored;
    }

    private int readMain()
    {
        return ModifierColor.pack(
            this.read("color_r", this.outline.colorR.get()), this.read("color_g", this.outline.colorG.get()),
            this.read("color_b", this.outline.colorB.get()), this.read("color_a", this.outline.colorA.get())
        );
    }

    private int readFace(OutlineFace face)
    {
        return ModifierColor.pack(
            this.read(face.paramId("r"), this.outline.faceChannel(face, 0).get()),
            this.read(face.paramId("g"), this.outline.faceChannel(face, 1).get()),
            this.read(face.paramId("b"), this.outline.faceChannel(face, 2).get()),
            this.read(face.paramId("a"), this.outline.faceChannel(face, 3).get())
        );
    }

    /** The sink of the timeline that keys the values; {@code null} in the form editor, where they are stored. */
    ModifierAnimatableSink sink()
    {
        return this.animatableSink;
    }

    /** Lays the inspector out again after a part of it was rebuilt, keeping the scroll. */
    void relayout()
    {
        this.relayoutInspectorKeepingScroll();
    }

    /** The option of the strip that a value is: one of the two ends, or in between. */
    private static int perCubeIndex(float value)
    {
        float snapped = OutlineGeometryStyle.snapPerCube(value);

        return snapped <= OutlineGeometryStyle.AROUND_FORM ? 0 : snapped >= OutlineGeometryStyle.AROUND_CUBES ? 2 : 1;
    }

    private float readPerCube()
    {
        return this.read(OutlineGeometryModifier.PER_CUBE, this.outline.perCube.get());
    }

    /** Shows the value, and the control of the opacity of the inner lines: in a film it is dimmed at the two ends, in the form editor it is left out. */
    private void fillPerCube()
    {
        float value = this.readPerCube();
        int index = perCubeIndex(value);
        boolean mixed = index == 1;

        this.perCube.setValue(index);
        this.innerOpacity.setValue(value);

        if (this.styleSection == null)
        {
            return;
        }

        boolean changed = this.modeRows.layout(this.styleSection, this.styleRows, (row) -> mixed || this.animatableSink != null || row != this.innerOpacityRow);

        this.modeRows.dim(!mixed, this.innerOpacityRow);

        if (changed)
        {
            this.relayoutInspectorKeepingScroll();
        }
    }

    private void writePerCube(int index)
    {
        if (this.suppressSync || this.outline == null)
        {
            return;
        }

        float current = this.readPerCube();
        /* A value that is in between already is kept */
        float value = index == 0 ? OutlineGeometryStyle.AROUND_FORM : index == 2 ? OutlineGeometryStyle.AROUND_CUBES : perCubeIndex(current) == 1 ? current : OutlineGeometryStyle.DEFAULT_PER_CUBE_MIX;

        if (this.animatableSink != null)
        {
            this.animatableSink.writeFloat(OutlineGeometryModifier.PER_CUBE, value);
        }
        else
        {
            this.outline.perCube.set(value);
        }

        this.fillPerCube();
    }

    private void writeMain(int argb)
    {
        if (this.suppressSync || this.outline == null)
        {
            return;
        }

        if (this.animatableSink != null)
        {
            this.writeChannels("color_", argb);
        }
        else
        {
            this.outline.setColor(argb);
        }
    }

    private void writeFace(OutlineFace face, int argb)
    {
        if (this.suppressSync || this.outline == null)
        {
            return;
        }

        if (this.animatableSink != null)
        {
            this.writeChannels("face_" + face.id + "_", argb);
        }
        else
        {
            this.outline.setFaceColor(face, argb);
        }
    }

    /** Writes the four channels of a packed color through the sink, to the params that begin with {@code prefix}. */
    void writeChannels(String prefix, int argb)
    {
        this.oneStep(() ->
        {
            this.animatableSink.writeFloat(prefix + "r", ModifierColor.red(argb));
            this.animatableSink.writeFloat(prefix + "g", ModifierColor.green(argb));
            this.animatableSink.writeFloat(prefix + "b", ModifierColor.blue(argb));
            this.animatableSink.writeFloat(prefix + "a", ModifierColor.alpha(argb));
        });
    }
}
