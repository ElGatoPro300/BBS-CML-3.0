package mchorse.bbs_mod.cubic.model;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.animation.Animations;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelMesh;
import mchorse.bbs_mod.forms.shape.ShapeMesh;
import mchorse.bbs_mod.forms.shape.ShapeSpec;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.resources.Link;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.function.Supplier;

/** The models of the shape forms, which are made when they are asked for and have no files. The forms that look the same share one. */
public final class ShapeModels
{
    private static final Link WHITE = Link.assets("textures/pixel.png");
    private static final String GROUP = "shape";
    /** How many ticks a shape stays when nothing asks for it, and how many when there are more than a few: one that changes with keyframes leaves one behind in each frame. */
    private static final int KEEP = 200;
    private static final int KEEP_MANY = 10;
    private static final int MANY = 64;

    private final Map<String, Entry> entries = new HashMap<>();
    private final Supplier<MolangParser> parsers;
    private MolangParser parser;
    private int ticks;

    private static final class Entry
    {
        private final ModelInstance model;
        private int used;

        private Entry(ModelInstance model)
        {
            this.model = model;
        }
    }

    private static ModelInstance create(String id, ShapeSpec spec, MolangParser parser)
    {
        Model model = new Model(parser);
        ModelGroup group = new ModelGroup(GROUP);
        ModelMesh mesh = new ModelMesh();

        new ShapeMesh(spec).fill(mesh.baseData);
        group.meshes.add(mesh);
        model.textureWidth = 1;
        model.textureHeight = 1;
        model.topGroups.add(group);
        model.initialize();

        ModelInstance instance = new ModelInstance(id, model, new Animations(parser), WHITE);

        instance.poseGroup = GROUP;
        instance.culling = !spec.twoSided();
        instance.setup();

        return instance;
    }

    public ShapeModels(Supplier<MolangParser> parsers)
    {
        this.parsers = parsers;
    }

    /** @return the model of a {@link ShapeSpec#id()}, or {@code null} for a text that is not one */
    public synchronized ModelInstance get(String id)
    {
        Entry entry = this.entries.get(id);

        if (entry == null)
        {
            ShapeSpec spec = ShapeSpec.parse(id);

            if (spec == null)
            {
                return null;
            }

            if (this.parser == null)
            {
                this.parser = this.parsers.get();
            }

            entry = new Entry(create(id, spec, this.parser));
            this.entries.put(id, entry);
        }

        entry.used = this.ticks;

        return entry.model;
    }

    /** Lets go of the ones that nothing draws any more, between two frames. */
    public synchronized void tick()
    {
        int keep = this.entries.size() > MANY ? KEEP_MANY : KEEP;
        Iterator<Entry> iterator = this.entries.values().iterator();

        this.ticks += 1;

        while (iterator.hasNext())
        {
            Entry entry = iterator.next();

            if (this.ticks - entry.used > keep)
            {
                entry.model.delete();
                iterator.remove();
            }
        }
    }

    public synchronized void clear()
    {
        this.entries.values().forEach((entry) -> entry.model.delete());
        this.entries.clear();
    }
}
