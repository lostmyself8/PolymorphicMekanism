package com.jerry.polymek.client.qio;

import com.illusivesoulworks.polymorph.api.PolymorphApi;
import com.illusivesoulworks.polymorph.api.client.base.IRecipesWidget;
import com.illusivesoulworks.polymorph.client.recipe.RecipesWidget;
import mekanism.client.gui.IGuiWrapper;
import mekanism.client.gui.qio.GuiQIOItemViewer;
import org.jetbrains.annotations.Nullable;

/**
 * Registers one context-aware Polymorph widget for both kinds of QIO dashboard.
 */
public final class QIOClientIntegration {

    private QIOClientIntegration() {
    }

    public static void register() {
        PolymorphApi.client().registerWidget(screen -> screen instanceof GuiQIOItemViewer<?> qio
                ? new QIORecipesWidgetImpl(qio) : null);
    }

    /**
     * Resolves the current screen's coordinator after native window transfer; it is absent before widget initialization.
     */
    public static @Nullable QIORecipesWidget recipesWidget(IGuiWrapper gui) {
        IRecipesWidget current = RecipesWidget.get().orElse(null);
        return current instanceof QIORecipesWidget view && view.isFor(gui) ? view : null;
    }
}
