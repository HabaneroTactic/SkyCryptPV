package io.github.habanerotactic.skycryptpv.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

// tooltips in our style. minecraft still gets them too so the narrator can read them
public final class UiTips {

	private final Map<AbstractWidget, String> tips = new HashMap<>();

	public void clear() {
		tips.clear();
	}

	public void put(AbstractWidget widget, String text) {
		widget.setTooltip(Tooltip.create(Component.literal(text)));
		widget.setTooltipDelay(Duration.ofDays(1));
		tips.put(widget, text);
	}

	// width and height are how much room there is, in the window's units
	public void draw(GuiGraphicsExtractor graphics, UiWindow window, int width, int height, int mouseX, int mouseY) {
		boolean keyboard = Minecraft.getInstance().getLastInputType().isKeyboard();
		tips.forEach((widget, text) -> {
			if (widget.visible && (keyboard ? widget.isFocused() : widget.isHovered())) {
				int x = (int) window.unitX(keyboard ? widget.getX() : mouseX);
				int y = (int) window.unitY(keyboard ? widget.getBottom() : mouseY);
				window.begin(graphics);
				Ui.tooltip(Ui.wrap(text, 300), Ui.TEXT, x, y, width, height);
				Ui.end();
			}
		});
	}

}
