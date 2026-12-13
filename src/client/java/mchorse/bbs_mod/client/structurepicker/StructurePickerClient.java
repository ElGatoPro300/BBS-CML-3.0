package mchorse.bbs_mod.client.structurepicker;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;

/** The client side of the structure picker: what is selected, how the mouse changes it, what the buttons do with it, and how it is drawn. */
public final class StructurePickerClient
{
    private static StructurePickerClient instance;

    private final StructurePickerSession session = new StructurePickerSession();
    private final StructurePickerGizmo gizmo = new StructurePickerGizmo();
    private final StructurePickerInput input = new StructurePickerInput(this.session, this.gizmo);
    private final StructurePickerRenderer renderer = new StructurePickerRenderer(this.session, this.gizmo, this.input);
    private final StructurePickerActions actions = new StructurePickerActions(this.session);

    private StructurePickerClient()
    {}

    public static StructurePickerClient get()
    {
        return instance;
    }

    public static void register()
    {
        instance = new StructurePickerClient();

        ClientTickEvents.END_CLIENT_TICK.register((client) -> instance.input.tick(client));
        WorldRenderEvents.LAST.register((context) -> instance.renderer.render(context));
    }

    public StructurePickerSession getSession()
    {
        return this.session;
    }

    public StructurePickerActions getActions()
    {
        return this.actions;
    }
}
