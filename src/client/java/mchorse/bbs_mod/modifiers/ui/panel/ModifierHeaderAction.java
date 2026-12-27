package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.icons.Icon;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * An icon that a type of modifier puts in the header of its inspector ({@link UIModifierPanel#createHeaderActions()}).
 *
 * @param action gets the context of the header: the panel has none while the catalog of the variables is in its place
 * @param lit    whether it is drawn as a selected one
 */
public record ModifierHeaderAction(Icon icon, IKey tooltip, Consumer<UIContext> action, BooleanSupplier lit)
{}
