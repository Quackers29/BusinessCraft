package com.quackers29.businesscraft.ui.builders;

import com.quackers29.businesscraft.ui.grid.TextAlignment;
import com.quackers29.businesscraft.ui.components.basic.BCButton;
import com.quackers29.businesscraft.ui.components.basic.BCLabel;
import com.quackers29.businesscraft.ui.modal.core.BCPopupScreen;
import com.quackers29.businesscraft.ui.theme.UiTheme;
import net.minecraft.client.gui.components.Button;

import java.util.function.Consumer;

/**
 * Factory class for creating BusinessCraft UI components with consistent styling.
 */
public class BCComponentFactory {
    private static final int STANDARD_BUTTON_HEIGHT = UiTheme.BUTTON_HEIGHT;

    /**
     * Creates a primary button with consistent styling.
     *
     * @param translationKey The translation key for the button text
     * @param onPress The action to perform when pressed
     * @param width The width of the button
     * @return A styled primary button
     */
    public static BCButton createPrimaryButton(String translationKey, Consumer<Button> onPress, int width) {
        BCButton button = new BCButton(translationKey, onPress, width, STANDARD_BUTTON_HEIGHT);
        button.withType(BCButton.ButtonType.PRIMARY);
        return button;
    }

    /**
     * Creates a secondary button with consistent styling.
     *
     * @param translationKey The translation key for the button text
     * @param onPress The action to perform when pressed
     * @param width The width of the button
     * @return A styled secondary button
     */
    public static BCButton createSecondaryButton(String translationKey, Consumer<Button> onPress, int width) {
        BCButton button = new BCButton(translationKey, onPress, width, STANDARD_BUTTON_HEIGHT);
        button.withType(BCButton.ButtonType.SECONDARY);
        return button;
    }

    /**
     * Creates a header label with consistent styling using the theme system.
     *
     * @param translationKey The translation key for the label text
     * @param width The width of the label
     * @return A styled header label
     */
    public static BCLabel createHeaderLabel(String translationKey, int width) {
        BCLabel label = new BCLabel(translationKey, width, 12);
        label.withTextColor(UiTheme.GOLD)
              .withAlignment(TextAlignment.CENTER)
              .withShadow(false);
        return label;
    }

    /**
     * Create a popup for string input
     *
     * @param title The title of the popup
     * @param initialValue The initial value for the input field
     * @param resultCallback Callback that receives the result when the popup is closed
     * @return A new BCPopupScreen configured for string input
     */
    public static BCPopupScreen createStringInputPopup(String title, String initialValue, Consumer<BCPopupScreen.PopupResult> resultCallback) {
        BCPopupScreen popup = BCPopupScreen.createStringInputPopup(title, resultCallback);
        if (initialValue != null) {
            popup.setInitialValue(initialValue);
        }
        return popup;
    }
}
