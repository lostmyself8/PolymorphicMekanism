package com.jerry.polymek.client.recipe;

import com.illusivesoulworks.polymorph.api.client.widget.AbstractRecipesWidget;
import com.illusivesoulworks.polymorph.api.client.base.ITickingRecipesWidget;
import com.illusivesoulworks.polymorph.api.common.base.IRecipePair;
import com.illusivesoulworks.polymorph.common.impl.RecipePair;
import com.illusivesoulworks.polymorph.platform.Services;
import com.jerry.polymek.common.PolymekLang;
import com.jerry.polymek.common.network.RecipeNetwork;
import com.jerry.polymek.common.network.RecipeQueryPayload;
import com.jerry.polymek.common.network.RecipeSelectPayload;
import com.jerry.polymek.common.network.RecipeSnapshot;
import com.jerry.polymek.common.network.RecipeSnapshots;
import com.jerry.polymek.common.recipe.RecipeTargetKey;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;

import mekanism.api.text.ILangEntry;
import mekanism.client.gui.GuiMekanism;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Reuses Polymorph's picker while scoping every request and response to one real native recipe context.
 */
public abstract class ContextualRecipesWidget extends AbstractRecipesWidget implements ITickingRecipesWidget {

    private final Consumer<RecipeSnapshot> snapshotReceiver = this::acceptSnapshot;
    private final Tooltip lockedTooltip = Tooltip.create(PolymekLang.RECIPE_LOCKED.translate());
    private @Nullable RecipeTargetKey lastTarget;
    private List<ItemStack> lastInput = List.of();
    private @Nullable RecipeSnapshot acceptedSnapshot;
    private @Nullable Tooltip choiceTooltip;
    private boolean initialized;
    private boolean dirty = true;
    private int ticksSinceQuery = 20;

    protected ContextualRecipesWidget(AbstractContainerScreen<?> screen) {
        super(screen);
    }

    public final boolean isFor(AbstractContainerScreen<?> screen) {
        return containerScreen == screen;
    }

    /** Routes a successful JEI transfer to the same still-open menu and its active native workbench. */
    public final void selectTransferredRecipe(AbstractContainerMenu menu, ResourceLocation recipe) {
        if (menu == containerScreen.getMenu()) {
            selectRecipe(recipe);
        }
    }

    /**
     * Returns null while this screen has no active recipe context, such as a closed QIO crafting window.
     */
    protected abstract @Nullable RecipeTargetKey targetKey();

    /**
     * Supplies current input stacks and relevant item components; copies are kept to detect actual changes.
     */
    protected abstract List<ItemStack> inputStacks();

    /**
     * Allows hosts to suppress presentation from live inputs without discarding their remembered recipe context.
     */
    protected boolean mayPresentPicker() {
        return true;
    }

    /**
     * Uses the confirmed edit lock unless the native container synchronizes it independently of recipe replies.
     */
    protected boolean isPickerEditable() {
        return acceptedSnapshot != null && acceptedSnapshot.editable();
    }

    /**
     * Rechecks the recipe source and native edit lock before rendering or handling input.
     */
    protected final boolean enforcePickerPresentation() {
        if (!initialized) {
            return false;
        }
        RecipeTargetKey key = refreshContext();
        boolean present = key != null && acceptedSnapshot != null
                && acceptedSnapshot.matchesPresentationContext(containerScreen.getMenu().containerId, key, lastInput)
                && acceptedSnapshot.requiresChoice() && mayPresentPicker();
        openButton.visible = present;
        openButton.active = present && isPickerEditable();
        openButton.setTooltip(openButton.active ? choiceTooltip : lockedTooltip);
        if (!openButton.active) {
            selectionWidget.setActive(false);
        }
        return present;
    }

    /**
     * Refreshes exact inputs immediately, preserving presentation only for the same recipe source and target.
     */
    private @Nullable RecipeTargetKey refreshContext() {
        RecipeTargetKey key = targetKey();
        List<ItemStack> input = key == null ? List.of() : inputStacks();
        if (!Objects.equals(key, lastTarget) || !RecipeSnapshot.inputsMatch(lastInput, input)) {
            lastTarget = key;
            lastInput = input.stream().map(ItemStack::copy).toList();
            if (key != null && acceptedSnapshot != null
                    && acceptedSnapshot.matchesPresentationContext(containerScreen.getMenu().containerId, key, lastInput)) {
                dirty = true;
                ticksSinceQuery = 20;
            } else {
                invalidatePicker();
            }
        }
        return key;
    }

    private void invalidatePicker() {
        acceptedSnapshot = null;
        choiceTooltip = null;
        dirty = true;
        ticksSinceQuery = 20;
        super.setRecipesList(Set.of(), null);
        openButton.visible = false;
        openButton.active = false;
        selectionWidget.setActive(false);
    }

    /**
     * Prevents native views from presenting the previous window's snapshot before the new context is initialized.
     */
    protected final boolean hasPickerContext(RecipeTargetKey key) {
        return initialized && key.equals(refreshContext()) && acceptedSnapshot != null
                && acceptedSnapshot.matchesPresentationContext(containerScreen.getMenu().containerId, key, lastInput);
    }

    /**
     * Synchronizes both offsets and real hit boxes immediately; Polymorph's offset setters alone wait until render.
     */
    protected final void synchronizePickerPosition(int relativeX, int relativeY) {
        int left = Services.CLIENT_PLATFORM.getScreenLeft(containerScreen);
        int top = Services.CLIENT_PLATFORM.getScreenTop(containerScreen);
        openButton.setOffsets(relativeX, relativeY);
        openButton.setPosition(left + relativeX, top + relativeY);
        selectionWidget.setOffsets(relativeX + xOffset, relativeY + yOffset);
        selectionWidget.setPosition(left + relativeX + xOffset, top + relativeY + yOffset);
    }

    /**
     * Draws only the picker contents at the caller's existing pose and depth, for native window ownership.
     */
    protected final void renderPickerContents(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (enforcePickerPresentation()) {
            super.render(graphics, mouseX, mouseY, partialTick);
        }
    }

    /**
     * Renders the button through a Mekanism-owned element while keeping this widget's selection panel.
     */
    protected final void renderNativePickerButton(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (enforcePickerPresentation()) {
            synchronizePickerPosition(getXPos(), getYPos());
            openButton.render(graphics, mouseX, mouseY, partialTick);
        }
    }

    /**
     * Reports whether the native host should expose the button's hit target.
     */
    protected final boolean hasVisiblePickerButton() {
        return enforcePickerPresentation();
    }

    /**
     * Forwards a click from the native host to Polymorph's existing button action.
     */
    protected final boolean clickNativePickerButton(double mouseX, double mouseY, int button) {
        if (!enforcePickerPresentation() || !openButton.active) {
            return false;
        }
        synchronizePickerPosition(getXPos(), getYPos());
        return openButton.mouseClicked(mouseX, mouseY, button);
    }

    /**
     * Forwards picker-panel clicks without making the detached selector button a second hit target.
     */
    protected final boolean clickPickerSelectionOnly(double mouseX, double mouseY, int button) {
        if (!enforcePickerPresentation() || !openButton.active) {
            return false;
        }
        synchronizePickerPosition(getXPos(), getYPos());
        // Let the native control receive this click and toggle the panel, even while it is already expanded.
        // Mekanism first dispatches its windows, so the button cannot receive a click through a window above it.
        if (openButton.isMouseOver(mouseX, mouseY)) {
            return false;
        }
        if (selectionWidget.mouseClicked(mouseX, mouseY, button)) {
            selectionWidget.setActive(false);
            return true;
        }
        if (selectionWidget.isActive()) {
            selectionWidget.setActive(false);
            return true;
        }
        return false;
    }

    /**
     * Handles one picker click after its native owner has established position, focus, and hit testing.
     */
    protected final void clickPickerContents(double mouseX, double mouseY, int button) {
        if (enforcePickerPresentation() && openButton.active) {
            super.mouseClicked(mouseX, mouseY, button);
        }
    }

    @Override
    public void initChildWidgets() {
        super.initChildWidgets();
        openButton = new MekanismOpenSelectionButton(containerScreen, getXPos(), getYPos(),
                button -> selectionWidget.setActive(!selectionWidget.isActive()));
        initialized = true;
        invalidatePicker();
        RecipeSnapshots.receiveWith(snapshotReceiver);
        tick();
    }

    @Override
    public void tick() {
        if (!initialized || Minecraft.getInstance().screen != containerScreen) {
            return;
        }
        RecipeTargetKey key = refreshContext();
        if (key == null) {
            return;
        }
        resetWidgetOffsets();
        enforcePickerPresentation();
        ticksSinceQuery++;
        if ((dirty && ticksSinceQuery >= 2) || ticksSinceQuery >= 20) {
            RecipeNetwork.CHANNEL.sendToServer(new RecipeQueryPayload(containerScreen.getMenu().containerId, key));
            ticksSinceQuery = 0;
            // A throttled or stale response must not defer a changed input until the next periodic poll.
            dirty = true;
        }
    }

    /**
     * The framework's unscoped packets may invalidate a view but cannot overwrite a contextual snapshot.
     */
    @Override
    public void setRecipesList(Set<IRecipePair> ignored, ResourceLocation selected) {
        dirty = true;
    }

    private void acceptSnapshot(RecipeSnapshot snapshot) {
        if (!initialized || Minecraft.getInstance().screen != containerScreen) {
            return;
        }
        RecipeTargetKey key = refreshContext();
        if (key == null || !snapshot.matchesContext(containerScreen.getMenu().containerId, key, lastInput)) {
            return;
        }
        acceptedSnapshot = snapshot;
        dirty = false;
        ticksSinceQuery = 0;
        Set<IRecipePair> choices = new TreeSet<>();
        snapshot.options().forEach(option -> choices.add(new RecipePair(option.id(), option.output())));
        super.setRecipesList(choices, snapshot.selected().orElse(null));
        boolean missingSelection = snapshot.hasMissingSelection();
        ILangEntry tooltip = missingSelection
                ? (choices.isEmpty() ? PolymekLang.RECIPE_MISSING_NO_MATCH : PolymekLang.RECIPE_MISSING_CHOOSE)
                : PolymekLang.RECIPE_CHOOSE;
        choiceTooltip = Tooltip.create(tooltip.translate());
        enforcePickerPresentation();
    }

    @Override
    public void selectRecipe(ResourceLocation recipe) {
        RecipeTargetKey key = targetKey();
        if (key != null) {
            // JEI may choose a recipe before the initial snapshot arrives; the server remains authoritative.
            RecipeNetwork.CHANNEL.sendToServer(new RecipeSelectPayload(containerScreen.getMenu().containerId, key, recipe));
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (enforcePickerPresentation()) {
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, containerScreen instanceof GuiMekanism<?> ? GuiMekanism.maxZOffset + 200 : 200);
            selectionWidget.render(graphics, mouseX, mouseY, partialTick);
            graphics.pose().popPose();
        }
    }
}
