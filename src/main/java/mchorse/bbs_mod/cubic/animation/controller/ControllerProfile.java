package mchorse.bbs_mod.cubic.animation.controller;

import mchorse.bbs_mod.cubic.animation.ActionsConfig;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Shared immutable controller definitions. Contains no actor state or game dependencies. */
public final class ControllerProfile
{
    public final ControllerMolangParser parser = new ControllerMolangParser();
    public final Map<String, Definition> controllers = new LinkedHashMap<>();
    public final Map<String, Clip> clips = new LinkedHashMap<>();
    public final List<Layer> roots;
    public final List<ControllerScript> initialize;
    public final List<ControllerScript> preAnimation;
    /** Runs after the states of a tick, for what depends on something that they have just changed. */
    public final List<ControllerScript> settle;
    public final Set<String> nativeEvents;
    public final Set<String> directRoles;
    public final Map<String, String> aliases = new LinkedHashMap<>();
    public final MapType settings;
    public final Map<String, MapType> attachments = new LinkedHashMap<>();
    /** The bones that are seen from the eyes, and when; empty when the profile has no pose for the first person. */
    public final Map<String, ControllerScript> firstPerson = new LinkedHashMap<>();
    public final ControllerHeldItems heldItems;
    public final ActionsConfig roleDefaults = new ActionsConfig();

    public record Layer(String name, ControllerScript weight)
    {
    }
    public record Transition(String target, ControllerScript condition)
    {
    }
    public record State(List<Layer> layers, List<Transition> transitions, List<ControllerScript> entry,
        List<ControllerScript> exit, ControllerBlend blend, boolean shortest)
        {
        }
    public record Definition(String initial, Map<String, State> states)
    {
    }
    public record Event(double time, List<ControllerScript> scripts)
    {
    }
    /** The update scripts carry variables from tick to tick while the clip plays: drawing cannot change them. */
    public record Clip(String name, double duration, boolean loop, boolean hold, ControllerScript time, ControllerScript weight, ControllerScript startDelay, List<Event> events, List<ControllerScript> update)
    {
    }

    public ControllerProfile(MapType data)
    {
        this.settings = data.getMap("pack_settings").copy().asMap();
        MapType attachments = data.getMap("attachments");
        for (String key : attachments.keys()) this.attachments.put(key, attachments.getMap(key).copy().asMap());
        this.roleDefaults.fromData(data.getMap("role_defaults"));
        MapType aliases = data.getMap("aliases");
        for (String key : aliases.keys()) this.aliases.put(key, aliases.getString(key));
        this.heldItems = new ControllerHeldItems(data.getMap("held_items"), this::compile);
        MapType firstPerson = data.getMap("first_person");
        for (String key : firstPerson.keys()) this.firstPerson.put(key, this.compile(firstPerson.get(key)));
        MapType scripts = data.getMap("scripts");
        this.initialize = this.scripts(scripts.getList("initialize"));
        this.preAnimation = this.scripts(scripts.getList("pre_animation"));
        this.settle = this.scripts(scripts.getList("settle"));
        this.roots = this.layers(scripts.getList("animate"));
        Set<String> handledEvents = new LinkedHashSet<>();
        for (BaseType event : data.getList("native_events")) handledEvents.add(event.asString());
        this.nativeEvents = Set.copyOf(handledEvents);
        Set<String> direct = new LinkedHashSet<>();
        for (BaseType role : data.getList("direct_roles")) direct.add(role.asString());
        this.directRoles = Set.copyOf(direct);
        MapType clips = data.getMap("clips");
        for (String key : clips.keys())
        {
            MapType clip = clips.getMap(key);
            List<Event> events = new ArrayList<>();
            MapType timeline = clip.getMap("timeline");
            for (String time : timeline.keys())
            {
                BaseType value = timeline.get(time);
                events.add(new Event(Double.parseDouble(time), value.isList() ? this.scripts(value.asList()) : List.of(this.compile(value))));
            }
            events.sort(Comparator.comparingDouble(Event::time));
            this.clips.put(key, new Clip(clip.getString("name"), clip.getDouble("duration", 1D),
                clip.getBool("loop"), clip.getBool("hold"), this.optional(clip, "anim_time_update"), this.optional(clip, "blend_weight"), this.optional(clip, "start_delay"), List.copyOf(events),
                this.scripts(clip.getList("update"))));
        }
        MapType controllers = data.getMap("controllers");
        for (String key : controllers.keys())
        {
            MapType controller = controllers.getMap(key);
            Map<String, State> states = new LinkedHashMap<>();
            MapType rawStates = controller.getMap("states");
            for (String name : rawStates.keys())
            {
                MapType state = rawStates.getMap(name);
                List<Transition> transitions = new ArrayList<>();
                for (BaseType transition : state.getList("transitions"))
                {
                    for (String target : transition.asMap().keys())
                    {
                        if (!rawStates.has(target)) throw new IllegalArgumentException("Unknown controller state: " + target);
                        transitions.add(new Transition(target, this.compile(transition.asMap().get(target))));
                    }
                }
                states.put(name, new State(this.layers(state.getList("animations")), List.copyOf(transitions),
                    this.scripts(state.getList("on_entry")), this.scripts(state.getList("on_exit")), ControllerBlend.fromData(state.get("blend_transition")), state.getBool("blend_via_shortest_path")));
            }
            String initial = controller.getString("initial_state", "default");
            if (!states.containsKey(initial)) throw new IllegalArgumentException("Missing initial state: " + key);
            this.controllers.put(key, new Definition(initial, Map.copyOf(states)));
        }
    }

    private ControllerScript optional(MapType data, String name)
    {
        return data.has(name) ? this.compile(data.get(name)) : null;
    }

    private ControllerScript compile(BaseType data)
    {
        return this.parser.compile(data.isString() ? data.asString() : data.asNumeric().doubleValue() + "");
    }

    private List<ControllerScript> scripts(ListType values)
    {
        List<ControllerScript> scripts = new ArrayList<>();
        for (BaseType value : values) scripts.add(this.compile(value));
        return List.copyOf(scripts);
    }

    private List<Layer> layers(ListType values)
    {
        List<Layer> layers = new ArrayList<>();
        for (BaseType value : values)
        {
            if (value.isString()) layers.add(new Layer(value.asString(), this.parser.compile("1")));
            else for (String key : value.asMap().keys()) layers.add(new Layer(key, this.compile(value.asMap().get(key))));
        }
        return List.copyOf(layers);
    }
}
