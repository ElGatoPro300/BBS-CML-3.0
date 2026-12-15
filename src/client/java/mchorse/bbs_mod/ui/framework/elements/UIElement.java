package mchorse.bbs_mod.ui.framework.elements;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.collab.permissions.ReadOnlyOverlay;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.context.UIContextMenu;
import mchorse.bbs_mod.ui.framework.elements.events.EventManager;
import mchorse.bbs_mod.ui.framework.elements.events.UIAddedEvent;
import mchorse.bbs_mod.ui.framework.elements.events.UIRemovedEvent;
import mchorse.bbs_mod.ui.framework.elements.utils.EventPropagation;
import mchorse.bbs_mod.ui.framework.tooltips.ITooltip;
import mchorse.bbs_mod.ui.framework.tooltips.LabelTooltip;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.animation.UIAppearance;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.keys.KeybindManager;
import mchorse.bbs_mod.ui.utils.resizers.Flex;
import mchorse.bbs_mod.ui.utils.resizers.IResizer;
import mchorse.bbs_mod.ui.utils.resizers.Margin;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.undo.IUndoElement;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class UIElement implements IUIElement, IUndoElement, IUIFlexLayout
{
    private String undoId = "";
    private final UIAppearance appearance = new UIAppearance();

    /**
     * Area of this element (i.e. position and size)
     */
    public Area area = new Area();

    /**
     * Element's margin (it's used only by layout resizers)
     */
    public final Margin margin = new Margin();

    /**
     * Flex resizer of this class
     */
    protected Flex flex = new Flex();

    /**
     * Resizer of this class
     */
    protected IResizer resizer = this.flex;

    /**
     * Tooltip instance
     */
    public ITooltip tooltip;

    /**
     * Keybind manager
     */
    private KeybindManager keybinds;

    /**
     * Context menu supplier
     */
    private Supplier<UIContextMenu> contextSupplier;

    /**
     * Context menu options
     */
    private List<Consumer<ContextMenuManager>> contextOptions;

    /**
     * Whether this element can be culled if it's out of viewport
     */
    public boolean culled = true;

    /**
     * Whether this element is a container
     */
    protected boolean container;

    /**
     * Determines how mouse events will be propagated
     */
    protected EventPropagation mousePropagation = EventPropagation.PASS;

    /**
     * Determines how keyboard events will be propagated
     */
    protected EventPropagation keyboardPropagation = EventPropagation.PASS;

    /**
     * Parent GUI element
     */
    protected UIElement parent;

    /**
     * Children elements
     */
    private List<IUIElement> children = new ArrayList<>();

    /**
     * Whether this element is enabled (can handle any input)
     */
    protected boolean enabled = true;

    /**
     * Whether this element is visible
     */
    protected boolean visible = true;

    protected EventManager events = new EventManager();

    /**
     * Custom data that can be stored within this UI element
     */
    private Map<String, Object> customData;

    public EventManager getEvents()
    {
        return this.events;
    }

    /* Hierarchy management */

    public UIBaseMenu.UIRootElement getRoot()
    {
        return UIElementTree.getRoot(this);
    }

    public UIContext getContext()
    {
        UIContext context = BBSModClient.getWindows().contextFor(this);

        if (context != null)
        {
            return context;
        }

        UIBaseMenu.UIRootElement root = this.getRoot();

        return root == null ? null : root.getContext();
    }

    public UIElement getParent()
    {
        return this.parent;
    }

    public <T extends UIElement> T getParent(Class<T> clazz)
    {
        return UIElementTree.getParent(this, clazz);
    }

    public boolean hasParent()
    {
        return this.parent != null;
    }

    public boolean isDescendant(UIElement element)
    {
        return UIElementTree.isDescendant(this, element);
    }

    public List<IUIElement> getChildren()
    {
        return this.children;
    }

    public <T> List<T> getChildren(Class<T> clazz)
    {
        return this.getChildren(clazz, new ArrayList<>());
    }

    public <T> List<T> getChildren(Class<T> clazz, List<T> list)
    {
        return this.getChildren(clazz, list, false);
    }

    public <T> List<T> getChildren(Class<T> clazz, List<T> list, boolean includeItself)
    {
        return UIElementTree.getChildren(this, clazz, list, includeItself);
    }

    public <T> void visitChildren(Class<T> clazz, boolean includeItself, Consumer<T> consumer)
    {
        UIElementTree.visitChildren(this, clazz, includeItself, consumer);
    }

    public void prepend(IUIElement element)
    {
        if (element != null)
        {
            this.children.add(0, element);
            this.markChild(element);
        }
    }

    public void add(IUIElement element)
    {
        if (element != null)
        {
            this.children.add(element);
            this.markChild(element);
        }
    }

    public void add(IUIElement... elements)
    {
        for (IUIElement element : elements)
        {
            if (element != null)
            {
                this.children.add(element);
                this.markChild(element);
            }
        }
    }

    public void addAfter(IUIElement target, IUIElement element)
    {
        int index = this.children.indexOf(target);

        if (index != -1 && element != null)
        {
            if (index + 1 >= this.children.size())
            {
                this.children.add(element);
            }
            else
            {
                this.children.add(index + 1, element);
            }

            this.markChild(element);
        }
    }

    public void addBefore(IUIElement target, IUIElement element)
    {
        int index = this.children.indexOf(target);

        if (index != -1 && element != null)
        {
            this.children.add(index, element);

            this.markChild(element);
        }
    }

    private void markChild(IUIElement element)
    {
        if (element instanceof UIElement)
        {
            UIElement child = (UIElement) element;

            child.parent = this;
            child.onAdd(this);

            if (this.resizer != null)
            {
                this.resizer.add(this, child);
            }
        }
    }

    public void removeAll()
    {
        for (IUIElement uiElement : this.children)
        {
            if (uiElement instanceof UIElement)
            {
                UIElement element = (UIElement) uiElement;

                if (this.resizer != null)
                {
                    this.resizer.remove(this, element);
                }

                element.onRemove(element.parent);
                element.parent = null;
            }
        }

        this.children.clear();
    }

    public void removeFromParent()
    {
        if (this.hasParent())
        {
            this.parent.remove(this);
        }
    }

    public void remove(IUIElement element)
    {
        this.children.remove(element);
    }

    public void remove(UIElement element)
    {
        if (this.children.remove(element))
        {
            if (this.resizer != null)
            {
                this.resizer.remove(this, element);
            }

            element.onRemove(element.parent);
            element.parent = null;
        }
    }

    protected void onAdd(UIElement parent)
    {
        this.events.emit(new UIAddedEvent(this));

        for (IUITreeEventListener listener : this.getChildren(IUITreeEventListener.class))
        {
            listener.onAddedToTree(this);
        }
    }

    protected void onRemove(UIElement parent)
    {
        this.events.emit(new UIRemovedEvent(this));

        for (IUITreeEventListener listener : this.getChildren(IUITreeEventListener.class))
        {
            listener.onRemovedFromTree(this);
        }
    }

    public UIElement eventPropagataion(EventPropagation propagation)
    {
        return this.mouseEventPropagataion(propagation).keyboardEventPropagataion(propagation);
    }

    public UIElement mouseEventPropagataion(EventPropagation propagation)
    {
        this.mousePropagation = propagation;

        return this;
    }

    public UIElement keyboardEventPropagataion(EventPropagation propagation)
    {
        this.keyboardPropagation = propagation;

        return this;
    }

    /* Custom data */

    public Object getCustomValue(String key)
    {
        return this.customData == null ? null : this.customData.get(key);
    }

    public void setCustomValue(String key, Object value)
    {
        if (this.customData == null)
        {
            this.customData = new HashMap<>();
        }

        this.customData.put(key, value);
    }

    /* Setters */

    public UIElement removeTooltip()
    {
        this.tooltip = null;

        return this;
    }

    public UIElement tooltip(ITooltip tooltip)
    {
        this.tooltip = tooltip;

        return this;
    }

    public UIElement tooltip(IKey label)
    {
        return this.tooltip(label, Direction.BOTTOM);
    }

    public UIElement tooltip(IKey label, Direction direction)
    {
        return this.tooltip(new LabelTooltip(label, direction));
    }

    public UIElement tooltip(IKey label, int width, Direction direction)
    {
        return this.tooltip(new LabelTooltip(label, width, direction));
    }

    public UIElement noCulling()
    {
        this.culled = false;

        return this;
    }

    /* Keybind manager */

    public KeybindManager keys()
    {
        if (this.keybinds == null)
        {
            this.keybinds = new KeybindManager();
        }

        return this.keybinds;
    }

    /* Container stuff */

    public UIElement markContainer()
    {
        this.container = true;

        return this;
    }

    public boolean isContainer()
    {
        return this.container;
    }

    public UIElement getParentContainer()
    {
        UIElement element = this.getParent();

        while (element != null && !element.isContainer())
        {
            element = element.getParent();
        }

        return element;
    }

    public void resetContext()
    {
        this.contextOptions = null;
    }

    public UIElement context(Supplier<UIContextMenu> supplier)
    {
        if (supplier != null)
        {
            this.contextSupplier = supplier;
        }

        return this;
    }

    public UIElement context(Consumer<ContextMenuManager> consumer)
    {
        if (consumer != null)
        {
            if (this.contextOptions == null)
            {
                this.contextOptions = new ArrayList<>();
            }

            this.contextOptions.add(consumer);
        }

        return this;
    }

    public UIContextMenu createContextMenu(UIContext context)
    {
        if (ReadOnlyOverlay.isInsideShield(this))
        {
            return null;
        }

        if (this.contextSupplier != null)
        {
            return this.contextSupplier.get();
        }

        if (this.contextOptions == null)
        {
            return null;
        }

        ContextMenuManager manager = new ContextMenuManager();

        for (Consumer<ContextMenuManager> consumer : this.contextOptions)
        {
            consumer.accept(manager);
        }

        return manager.create();
    }

    /* Resizer methods */

    @Override
    public Flex getFlex()
    {
        return this.flex;
    }

    @Override
    public Margin getMargin()
    {
        return this.margin;
    }

    @Override
    public UIElement asUIElement()
    {
        return this;
    }

    public IResizer resizer()
    {
        return this.resizer;
    }

    public UIElement resizer(IResizer resizer)
    {
        this.resizer = resizer;

        return this;
    }

    /* Enabled methods */

    @Override
    public boolean isEnabled()
    {
        return this.enabled && this.visible;
    }

    public void setEnabled(boolean enabled)
    {
        this.enabled = enabled;
    }

    @Override
    public boolean isVisible()
    {
        return this.visible;
    }

    public void setVisible(boolean visible)
    {
        this.visible = visible;
    }

    public void toggleVisible()
    {
        this.setVisible(!this.visible);
    }

    public boolean canBeSeen()
    {
        return UIElementTree.canBeSeen(this);
    }

    @Override
    public void resize()
    {
        if (this.resizer != null)
        {
            this.resizer.apply(this.area);
        }

        this.afterResizeApplied();

        for (IUIElement element : this.children)
        {
            element.resize();
        }

        if (this.resizer != null)
        {
            this.resizer.postApply(this.area);
        }
    }

    protected void afterResizeApplied()
    {}

    public void clickItself()
    {
        this.clickItself(this.getContext());
    }

    public void clickItself(int mouseButton)
    {
        this.clickItself(this.getContext(), mouseButton);
    }

    public void clickItself(UIContext context)
    {
        this.clickItself(context, 0);
    }

    public void clickItself(UIContext context, int mouseButton)
    {
        if (!this.isEnabled())
        {
            return;
        }

        int mouseX = context.mouseX;
        int mouseY = context.mouseY;
        int button = context.mouseButton;

        context.mouseX = this.area.x + 1;
        context.mouseY = this.area.y + 1;
        context.mouseButton = mouseButton;

        this.mouseClicked(context);

        context.mouseX = mouseX;
        context.mouseY = mouseY;
        context.mouseButton = button;
    }

    /* Handling input events
     *
     * These methods are final to prevent changing the pipeline. You're free to
     * subclass children*, sub* or misc. event handling methods! */

    @Override
    public final IUIElement mouseClicked(UIContext context)
    {
        IUIElement element = this.childrenMouseClicked(context);

        if (element != null)
        {
            return element;
        }

        return this.subMouseClicked(context) || this.keybindsMouseClicked(context) || this.mouseClickedContextMenu(context) || this.cantPropagate(this.mousePropagation, context) ? this : null;
    }

    @Override
    public final IUIElement mouseScrolled(UIContext context)
    {
        IUIElement element = this.childrenMouseScrolled(context);

        if (element != null)
        {
            return element;
        }

        return this.subMouseScrolled(context) || this.cantPropagate(this.mousePropagation, context) ? this : null;
    }

    @Override
    public final IUIElement mouseReleased(UIContext context)
    {
        IUIElement element = this.childrenMouseReleased(context);

        if (element != null)
        {
            return element;
        }

        return this.subMouseReleased(context) || this.blocksMouseRelease(context) ? this : null;
    }

    @Override
    public final IUIElement keyPressed(UIContext context)
    {
        IUIElement element = this.childrenKeyPressed(context);

        if (element != null)
        {
            return element;
        }

        return this.subKeyPressed(context) || this.keybindsKeyPressed(context) || this.cantPropagate(this.keyboardPropagation, context) ? this : null;
    }

    @Override
    public final IUIElement textInput(UIContext context)
    {
        IUIElement element = this.childrenTextInput(context);

        if (element != null)
        {
            return element;
        }

        return this.subTextInput(context) || this.cantPropagate(this.keyboardPropagation, context) ? this : null;
    }

    /* Handling children input events */

    private IUIElement dispatchToChildren(UIContext context, BiFunction<IUIElement, UIContext, IUIElement> dispatcher)
    {
        for (int i = this.children.size() - 1; i >= 0; i--)
        {
            IUIElement element = this.children.get(i);

            if (element.isEnabled())
            {
                IUIElement handled = dispatcher.apply(element, context);

                if (handled != null)
                {
                    return handled;
                }
            }
        }

        return null;
    }

    protected IUIElement childrenMouseClicked(UIContext context)
    {
        return this.dispatchToChildren(context, IUIElement::mouseClicked);
    }

    protected IUIElement childrenMouseScrolled(UIContext context)
    {
        return this.dispatchToChildren(context, IUIElement::mouseScrolled);
    }

    protected IUIElement childrenMouseReleased(UIContext context)
    {
        return this.dispatchToChildren(context, IUIElement::mouseReleased);
    }

    protected IUIElement childrenKeyPressed(UIContext context)
    {
        return this.dispatchToChildren(context, IUIElement::keyPressed);
    }

    protected IUIElement childrenTextInput(UIContext context)
    {
        return this.dispatchToChildren(context, IUIElement::textInput);
    }

    /* Subclasses' input event handling */

    protected boolean subMouseClicked(UIContext context)
    {
        return false;
    }

    protected boolean subMouseScrolled(UIContext context)
    {
        return false;
    }

    protected boolean subMouseReleased(UIContext context)
    {
        return false;
    }

    protected boolean subKeyPressed(UIContext context)
    {
        return false;
    }

    protected boolean subTextInput(UIContext context)
    {
        return false;
    }

    /* Misc. input event handling */

    protected boolean mouseClickedContextMenu(UIContext context)
    {
        if (this.area.isInside(context) && context.mouseButton == 1 && !context.hasContextMenu())
        {
            UIContextMenu menu = this.createContextMenu(context);

            if (menu != null && !menu.isEmpty())
            {
                context.setContextMenu(menu);

                return true;
            }
        }

        return false;
    }

    protected boolean keybindsMouseClicked(UIContext context)
    {
        return this.keybinds != null && this.keybinds.checkMouse(context, this.area.isInside(context));
    }

    protected boolean keybindsKeyPressed(UIContext context)
    {
        return this.keybinds != null && this.keybinds.check(context, this.area.isInside(context));
    }

    /** Whether a release of the mouse stops at this element. By default as any other mouse event; an element may let it through so a drag that began elsewhere can end. */
    protected boolean blocksMouseRelease(UIContext context)
    {
        return this.cantPropagate(this.mousePropagation, context);
    }

    protected boolean cantPropagate(EventPropagation propagation, UIContext context)
    {
        if (propagation == EventPropagation.BLOCK)
        {
            return true;
        }

        return propagation == EventPropagation.BLOCK_INSIDE && this.area.isInside(context);
    }

    /* Rendering */

    public void restartAppearance()
    {
        this.appearance.restart();
    }

    public final void renderAnimated(UIContext context)
    {
        this.appearance.render(this, context);
    }

    @Override
    public boolean canBeRendered(Area viewport)
    {
        return !this.culled || viewport.intersects(this.area);
    }

    @Override
    public void render(UIContext context)
    {
        if (this.keybinds != null && this.isEnabled())
        {
            this.keybinds.add(context, this.area.isInside(context));
        }

        if (this.tooltip != null && this.area.isInside(context))
        {
            context.tooltip.set(context, this);
        }
        else if ((this.container || this.mousePropagation != EventPropagation.PASS) && this.area.isInside(context))
        {
            context.resetTooltip();
        }

        for (IUIElement element : this.children)
        {
            if (element.isVisible() && element.canBeRendered(context.getViewport()))
            {
                if (element instanceof UIElement child)
                {
                    child.renderAnimated(context);
                }
                else
                {
                    element.render(context);
                }
            }
        }
    }

    public void renderTooltip(UIContext context, Area area)
    {
        context.tooltip.render(this.tooltip, context);
    }

    public void renderLockedArea(UIContext context)
    {
        if (!this.isEnabled())
        {
            this.area.render(context.batcher, Colors.A50);

            context.batcher.outlinedIcon(Icons.LOCKED, this.area.mx(), this.area.my(), 0.5F, 0.5F);
        }
    }

    /* IUndoElement implementation */

    @Override
    public String getUndoId()
    {
        return this.undoId;
    }

    public void setUndoId(String undoId)
    {
        this.undoId = undoId;
    }

    @Override
    public void applyUndoData(MapType data)
    {}

    public void applyAllUndoData(MapType data)
    {
        UIElementTree.applyAllUndoData(this, data);
    }

    @Override
    public void collectUndoData(MapType data)
    {}

    /** Applies the undo data again, only to the elements of the type (the ones that an undo rebuilt after the first pass get theirs this way) */
    public <T extends IUndoElement> void applyAllUndoData(MapType data, Class<T> clazz)
    {
        UIElementTree.applyAllUndoData(this, data, clazz);
    }

    public MapType collectAllUndoData()
    {
        return UIElementTree.collectAllUndoData(this);
    }
}
