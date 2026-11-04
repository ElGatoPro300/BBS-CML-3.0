import mchorse.bbs_mod.cubic.animation.controller.ControllerContext;
import mchorse.bbs_mod.cubic.animation.controller.ControllerLayerMixer;
import mchorse.bbs_mod.cubic.animation.controller.ControllerProfile;
import mchorse.bbs_mod.cubic.animation.controller.ControllerRuntime;
import mchorse.bbs_mod.cubic.animation.controller.ControllerScript;
import mchorse.bbs_mod.data.DataToString;

import java.util.List;
import java.util.Map;

/** Control-flow, state-event, timing and actor-isolation regressions without a game window. */
public class BedrockControllerCheck
{
    public static void main(String[] args)
    {
        ControllerContext context = new ControllerContext();
        close(new ControllerScript("t.x=0;loop(10,{t.x=t.x+1;t.x<3?{continue;};t.x==5?{break;};});return t.x;").number(context), 5D, "Bounded loop control");
        close(new ControllerScript("v.x='hello';v.x=='hello'?{return 7;};return 2;").number(context), 7D, "Conditional string return");
        close(new ControllerScript("return t.missing??-1;").number(context), -1D, "Null coalescing");
        close(new ControllerScript("v.source.x=3;v.source.y=7;v.copy=v.source;v.source.x=8;return v.copy.x;").number(context), 3D, "Struct copy aliases source memory");
        close(new ControllerScript("return math.sin(90)+math.ease_out_cubic(0,1,0.5);").number(context), 1.875D, "Existing degree-based math");
        close(new ControllerScript("return 1||1/0;").number(context), 1D, "Boolean short circuit");
        context.set("v.distance", 2D);
        context.beginFrame();
        context.set("v.distance", 4D);
        try (ControllerContext.Scope scope = context.render(0.5F))
        {
            close(ControllerContext.number(context.get("v.distance")), 3D, "Script values are quantized to ticks");
            context.set("v.distance", 99D);
        }
        close(ControllerContext.number(context.get("v.distance")), 4D, "Render pass changed tick state");
        float[] left = ControllerLayerMixer.identity();
        float[] right = ControllerLayerMixer.identity();
        left[3] = 170F;
        right[3] = -170F;
        ControllerLayerMixer mixer = new ControllerLayerMixer();
        List<ControllerLayerMixer.Layer> angles = List.of(
            new ControllerLayerMixer.Layer(Map.of("arm", left), List.of(new ControllerRuntime.Fade(1L, 0.1D, 0.2F, false, true, false))),
            new ControllerLayerMixer.Layer(Map.of("arm", right), List.of(new ControllerRuntime.Fade(1L, 0.1D, 0.2F, true, true, false))));
        close(Math.abs(mixer.mix(angles, 0F).get("arm")[3]), 180D, "State rotation took the long path");
        ControllerProfile profile = new ControllerProfile(DataToString.mapFromString("""
            {"aliases":{"move":"controller.move"},"scripts":{"animate":["move"]},
             "clips":{"idle":{"name":"idle","duration":1,"loop":true},
                      "walk":{"name":"walk","duration":1,"loop":true,"timeline":{"0":"v.event=v.event+1;"}}},
             "controllers":{"controller.move":{"states":{
               "default":{"animations":["idle"],"blend_transition":0.2,"transitions":[{"walk":"v.move"}]},
               "walk":{"animations":["walk"],"on_entry":["v.entries=v.entries+1;"],"on_exit":["v.exits=v.exits+1;"],
                       "blend_transition":0.2,"transitions":[{"default":"!v.move"}]}}}}}
            """));
        ControllerRuntime first = new ControllerRuntime(profile);
        ControllerRuntime second = new ControllerRuntime(profile);
        first.tick();
        first.context.set("v.move", 1D);
        first.tick();
        close(ControllerContext.number(first.context.get("v.entries")), 1D, "State entry did not run once");
        close(ControllerContext.number(first.context.get("v.event")), 1D, "Zero-time timeline event missing");
        float a = first.samples(0F).stream().filter(sample -> sample.animation().equals("walk")).findFirst().orElseThrow().weight();
        float b = first.samples(0.5F).stream().filter(sample -> sample.animation().equals("walk")).findFirst().orElseThrow().weight();
        if (b <= a) throw new AssertionError("Blend weights are quantized to ticks");
        for (int i = 0; i < 24; i++) first.tick();
        close(ControllerContext.number(first.context.get("v.event")), 2D, "Loop timeline event repeated or skipped");
        first.context.set("v.move", 0D);
        first.tick();
        close(ControllerContext.number(first.context.get("v.exits")), 1D, "State exit missing");
        second.tick();
        close(ControllerContext.number(second.context.get("v.entries")), 0D, "Actor state leaked");
        ControllerRuntime weighted = new ControllerRuntime(new ControllerProfile(DataToString.mapFromString("""
            {"scripts":{"animate":[{"idle":"v.weight"}]},"clips":{"idle":{"name":"idle","duration":1,"loop":true}}}
            """)));
        weighted.context.set("v.weight", 0.25D);
        weighted.tick();
        weighted.context.set("v.weight", 0.75D);
        weighted.tick();
        close(weighted.samples(0F).get(0).weight(), 0.25D, "Script weight snapped by a whole tick");
        close(weighted.samples(0.5F).get(0).weight(), 0.5D, "Script weights are not interpolated between ticks");
        close(weighted.samples(1F).get(0).weight(), 0.75D, "Script weight endpoint changed");
        ControllerRuntime directions = new ControllerRuntime(new ControllerProfile(DataToString.mapFromString("""
            {"scripts":{"animate":[{"forward":"v.move"},{"backward":"-v.move"}]},
             "clips":{"forward":{"name":"forward","duration":1,"loop":true},"backward":{"name":"backward","duration":1,"loop":true}}}
            """)));
        directions.context.set("v.move", 1D);
        directions.tick();
        if (directions.samples(0.5F).size() != 1 || !directions.samples(0.5F).get(0).animation().equals("forward")) throw new AssertionError("Inactive backwards motion was subtracted from forward motion");
        System.out.println("PASS: strings, structs, nested return, short circuit, bounded loops, entries/exits, loop events, fractional fades and actor isolation");
    }

    private static void close(double actual, double expected, String message)
    {
        if (Math.abs(actual - expected) > 0.0001D) throw new AssertionError(message + ": " + actual + " != " + expected);
    }
}
