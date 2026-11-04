package mchorse.bbs_mod.cubic.animation.controller;

import mchorse.bbs_mod.cubic.animation.controller.ControllerProfile.Clip;
import mchorse.bbs_mod.cubic.animation.controller.ControllerProfile.Definition;
import mchorse.bbs_mod.cubic.animation.controller.ControllerProfile.Layer;
import mchorse.bbs_mod.cubic.animation.controller.ControllerProfile.State;
import mchorse.bbs_mod.cubic.animation.controller.ControllerProfile.Transition;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Tick-driven state machines with bounded recursion and render-time interpolation. */
public final class ControllerRuntime
{
    public final ControllerContext context = new ControllerContext();
    private final ControllerProfile profile;
    private final Map<String, Machine> machines = new LinkedHashMap<>();
    private final Map<String, Clock> clocks = new HashMap<>();
    private final Set<String> visited = new HashSet<>();
    private final Set<String> activeClips = new HashSet<>();
    private List<Sample> samples = List.of();
    private boolean initialized;
    private long ticks;
    private long blendCounter;
    private final Map<String, Float> previousWeights = new HashMap<>();

    public record Fade(long id, double elapsed, float duration, boolean incoming, boolean shortest, boolean frozen)
    {
        public float factor(float partialTick)
        {
            return this.duration <= 0F ? 1F : (float) Math.max(0D, Math.min(1D, (this.elapsed + (this.frozen ? 0D : partialTick / 20D)) / this.duration));
        }
    }
    public record Sample(String animation, double time, double step, float weight, double stateTime, Clip clip, List<Fade> fades, String path, float previousWeight)
    {
    }
    private static final class Clock
    {
        double time;
        double step = 0.05D;
        double delay;
        boolean started;
    }
    private static final class Machine
    {
        String state;
        double elapsed;
        double blendElapsed;
        float blendDuration;
        long blendId;
        boolean shortest;
        List<Sample> previous = List.of();
        List<Sample> output = List.of();
        long visited = -1L;
    }

    public ControllerRuntime(ControllerProfile profile)
    {
        this.profile = profile;
    }

    public long ticks()
    {
        return this.ticks;
    }

    public Map<String, String> states()
    {
        Map<String, String> states = new LinkedHashMap<>();
        this.machines.forEach((name, machine) -> states.put(name, machine.state));
        return states;
    }

    public void tick()
    {
        this.context.beginFrame();
        if (!this.initialized)
        {
            this.run(this.profile.initialize);
            this.initialized = true;
        }
        this.run(this.profile.preAnimation);
        this.visited.clear();
        this.activeClips.clear();
        List<Sample> output = new ArrayList<>();
        this.layers(this.profile.roots, "root", 1F, 0D, output, new HashSet<>());
        this.clocks.keySet().retainAll(this.activeClips);
        this.machines.entrySet().removeIf(entry -> !this.visited.contains(entry.getKey()));
        List<Sample> interpolated = new ArrayList<>(output.size());
        Map<String, Float> nextWeights = new HashMap<>();
        for (Sample sample : output)
        {
            StringBuilder key = new StringBuilder(sample.path());
            for (Fade fade : sample.fades()) key.append('/').append(fade.id()).append(fade.incoming() ? 'i' : 'o');
            String id = key.toString();
            float previous = this.previousWeights.getOrDefault(id, sample.weight());
            interpolated.add(new Sample(sample.animation(), sample.time(), sample.step(), sample.weight(), sample.stateTime(), sample.clip(), sample.fades(), sample.path(), previous));
            nextWeights.put(id, sample.weight());
        }
        this.previousWeights.clear();
        this.previousWeights.putAll(nextWeights);
        this.samples = List.copyOf(interpolated);
        this.ticks++;
    }

    public List<Sample> samples(float partialTick)
    {
        List<Sample> result = new ArrayList<>();
        for (Sample sample : this.layers(partialTick))
        {
            result.add(new Sample(sample.animation(), sample.time(), sample.step(), this.visibleWeight(sample, partialTick), sample.stateTime(), sample.clip(), List.of(), sample.path(), sample.previousWeight()));
        }
        return result;
    }

    public List<Sample> layers(float partialTick)
    {
        List<Sample> result = new ArrayList<>();
        for (Sample sample : this.samples)
        {
            double time = sample.time() + sample.step() * partialTick;
            Clip clip = sample.clip();
            double duration = Math.max(0.0001D, clip.duration());
            if (clip.loop()) time = ((time % duration) + duration) % duration;
            else time = Math.min(duration, Math.max(0D, time));
            float weight = sample.previousWeight() + (sample.weight() - sample.previousWeight()) * partialTick;
            result.add(new Sample(sample.animation(), time, sample.step(), weight, sample.stateTime() + partialTick / 20D, clip, sample.fades(), sample.path(), weight));
        }
        return result;
    }

    private void run(List<ControllerScript> scripts)
    {
        for (ControllerScript script : scripts) script.evaluate(this.context);
    }

    private void layers(List<Layer> layers, String path, float weight, double stateTime, List<Sample> output, Set<String> stack)
    {
        if (stack.size() > 32) throw new IllegalStateException("Controller nesting exceeds 32");
        this.context.stateTime = stateTime;
        for (int i = 0; i < layers.size(); i++)
        {
            Layer layer = layers.get(i);
            float amount = (float) layer.weight().number(this.context) * weight;
            if (!Float.isFinite(amount) || amount <= 0F) continue;
            String identifier = this.profile.aliases.getOrDefault(layer.name(), layer.name());
            if (this.profile.controllers.containsKey(identifier))
            {
                if (!stack.add(identifier)) throw new IllegalStateException("Cyclic controller: " + identifier);
                for (Sample sample : this.controller(identifier, stack)) output.add(this.weight(sample, amount, path + "/" + i));
                stack.remove(identifier);
            }
            else
            {
                Clip clip = this.profile.clips.get(layer.name());
                if (clip == null) continue;
                String key = path + "/" + i + "/" + layer.name();
                this.activeClips.add(key);
                Clock clock = this.clocks.get(key);
                boolean starting = clock == null;
                if (starting)
                {
                    clock = new Clock();
                    this.clocks.put(key, clock);
                    clock.delay = clip.startDelay() == null ? 0D : Math.max(0D, clip.startDelay().number(this.context));
                }
                this.context.animationTime = clock.time;
                this.context.stateTime = stateTime;
                if (clock.delay > 0D)
                {
                    clock.delay = Math.max(0D, clock.delay - 0.05D);
                    continue;
                }
                starting = !clock.started;
                clock.started = true;
                double before = starting ? -0.000001D : clock.time;
                if (clip.time() != null)
                {
                    double next = clip.time().number(this.context);
                    clock.step = starting ? 0D : next - clock.time;
                    clock.time = Double.isFinite(next) ? next : 0D;
                }
                else if (!starting) clock.time += clock.step;
                float blend = clip.weight() == null ? 1F : (float) clip.weight().number(this.context);
                this.events(clip, before, clock.time);
                if (Float.isFinite(blend) && blend > 0F && (clip.loop() || clip.hold() || clock.time <= clip.duration()))
                {
                    output.add(new Sample(clip.name(), clock.time, clock.step, amount * blend, stateTime, clip, List.of(), key, amount * blend));
                }
            }
            this.context.stateTime = stateTime;
        }
    }

    private List<Sample> controller(String identifier, Set<String> stack)
    {
        this.visited.add(identifier);
        Machine machine = this.machines.computeIfAbsent(identifier, key -> new Machine());
        if (machine.visited == this.ticks) return machine.output;
        machine.visited = this.ticks;
        Definition definition = this.profile.controllers.get(identifier);
        if (machine.state == null)
        {
            machine.state = definition.initial();
            this.context.stateTime = 0D;
            this.run(definition.states().get(machine.state).entry());
        }
        else
        {
            machine.elapsed += 0.05D;
            machine.blendElapsed += 0.05D;
        }
        State state = definition.states().get(machine.state);
        this.context.stateTime = machine.elapsed;
        this.context.anyFinished = machine.output.stream().anyMatch(this::finished);
        this.context.allFinished = !machine.output.isEmpty() && machine.output.stream().allMatch(this::finished);
        for (Transition transition : state.transitions())
        {
            if (!ControllerContext.truth(transition.condition().evaluate(this.context))) continue;
            this.run(state.exit());
            List<Sample> previous = new ArrayList<>();
            for (Sample sample : machine.output)
            {
                if (Math.abs(this.visibleWeight(sample, 1F)) < 0.000001F) continue;
                List<Fade> frozen = new ArrayList<>();
                for (Fade fade : sample.fades()) frozen.add(new Fade(fade.id(), fade.elapsed() + (fade.frozen() ? 0D : 0.05D), fade.duration(), fade.incoming(), fade.shortest(), true));
                previous.add(new Sample(sample.animation(), sample.time() + sample.step(), sample.step(), sample.weight(), sample.stateTime() + 0.05D, sample.clip(), List.copyOf(frozen), sample.path(), sample.weight()));
            }
            machine.previous = List.copyOf(previous);
            machine.blendDuration = state.blend();
            machine.shortest = state.shortest();
            machine.blendId = this.blendCounter++;
            machine.blendElapsed = 0D;
            this.clocks.keySet().removeIf(key -> key.startsWith(identifier + "/"));
            machine.state = transition.target();
            machine.elapsed = 0D;
            this.context.stateTime = 0D;
            state = definition.states().get(machine.state);
            this.run(state.entry());
            break;
        }
        List<Sample> output = new ArrayList<>();
        this.layers(state.layers(), identifier + "/" + machine.state, 1F, machine.elapsed, output, stack);
        float factor = machine.blendDuration <= 0F ? 1F : (float) Math.min(1D, machine.blendElapsed / machine.blendDuration);
        if (factor < 1F)
        {
            List<Sample> blended = new ArrayList<>();
            for (Sample sample : machine.previous)
            {
                double time = sample.time() + sample.step() * machine.blendElapsed * 20D;
                Sample advancing = new Sample(sample.animation(), time, sample.step(), sample.weight(), sample.stateTime() + machine.blendElapsed, sample.clip(), sample.fades(), sample.path(), sample.weight());
                blended.add(this.fade(advancing, new Fade(machine.blendId, machine.blendElapsed, machine.blendDuration, false, machine.shortest, false)));
            }
            for (Sample sample : output) blended.add(this.fade(sample, new Fade(machine.blendId, machine.blendElapsed, machine.blendDuration, true, machine.shortest, false)));
            output = blended;
        }
        else machine.previous = List.of();
        machine.output = List.copyOf(output);
        return machine.output;
    }

    private Sample weight(Sample sample, float amount, String path)
    {
        return new Sample(sample.animation(), sample.time(), sample.step(), sample.weight() * amount, sample.stateTime(), sample.clip(), sample.fades(), path + "/" + sample.path(), sample.weight() * amount);
    }

    private Sample fade(Sample sample, Fade fade)
    {
        List<Fade> fades = new ArrayList<>(sample.fades());
        fades.add(fade);
        return new Sample(sample.animation(), sample.time(), sample.step(), sample.weight(), sample.stateTime(), sample.clip(), List.copyOf(fades), sample.path(), sample.weight());
    }

    private float visibleWeight(Sample sample, float partialTick)
    {
        float weight = sample.weight();
        for (Fade fade : sample.fades())
        {
            float factor = fade.factor(partialTick);
            weight *= fade.incoming() ? factor : 1F - factor;
        }
        return weight;
    }

    private boolean finished(Sample sample)
    {
        double duration = Math.max(0.0001D, sample.clip().duration());
        if (!sample.clip().loop()) return sample.time() + Math.max(0D, sample.step()) + 0.000001D >= duration;
        return Math.floor((sample.time() + Math.max(0D, sample.step())) / duration) > Math.floor(sample.time() / duration);
    }

    private void events(Clip clip, double before, double after)
    {
        if (after < before || clip.events().isEmpty()) return;
        double duration = Math.max(0.0001D, clip.duration());
        long first = clip.loop() ? Math.max(0L, (long) Math.floor(before / duration)) : 0L;
        long last = clip.loop() ? Math.max(0L, (long) Math.floor(after / duration)) : 0L;
        for (long cycle = first; cycle <= Math.min(last, first + 1024L); cycle++)
        {
            for (ControllerProfile.Event event : clip.events())
            {
                double time = cycle * duration + event.time();
                if (time > before && time <= after) this.run(event.scripts());
            }
        }
    }
}
