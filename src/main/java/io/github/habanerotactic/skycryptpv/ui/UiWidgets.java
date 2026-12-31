package io.github.habanerotactic.skycryptpv.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

// normal minecraft widgets underneath, so tab, enter and the narrator still work
public final class UiWidgets {

	private UiWidgets() {
	}

	private abstract static class Base extends AbstractButton {
		final UiWindow window;
		final int ux;
		final int uy;
		final int uw;
		final int uh;
		private final UiEase hover = new UiEase(35);

		Base(UiWindow window, int x, int y, int w, int h, String name) {
			super(window.guiX(x), window.guiY(y), window.guiX(x + w) - window.guiX(x), window.guiY(y + h) - window.guiY(y), Component.literal(name));
			this.window = window;
			ux = x;
			uy = y;
			uw = w;
			uh = h;
		}

		abstract void draw();

		int background(int normal, int hovered) {
			return Ui.mix(normal, hovered, hover.to(active && isHovered() ? 1 : 0));
		}

		@Override
		protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
			window.begin(graphics);
			if (isFocused() && Minecraft.getInstance().getLastInputType().isKeyboard()) {
				Ui.round(ux - 2, uy - 2, uw + 4, uh + 4, 8, Ui.ACCENT);
			}
			draw();
			Ui.end();
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}

	public static class TextButton extends Base {
		private final Ui.Face face;
		private final boolean accent;
		private final Runnable press;

		public TextButton(UiWindow window, int x, int y, int w, int h, String name, Ui.Face face, boolean accent, Runnable press) {
			super(window, x, y, w, h, name);
			this.face = face;
			this.accent = accent;
			this.press = press;
		}

		@Override
		void draw() {
			Ui.box(ux, uy, uw, uh, 6, accent ? background(Ui.ACCENT_BG, 0xFF279363) : background(Ui.BUTTON, Ui.BUTTON_HOVER));
			Ui.textCentre(face, getMessage().getString(), ux + uw / 2, uy + uh / 2 + (face == Ui.Face.BODY ? 4 : 5), Ui.TEXT);
		}

		@Override
		public void onPress(InputWithModifiers input) {
			press.run();
		}
	}

	// one of a row of buttons. the screen draws the backs first, then the highlight, then these on top
	public static class Tab extends Base {
		private final Runnable press;

		public Tab(UiWindow window, int x, int y, int w, int h, String name, Runnable press) {
			super(window, x, y, w, h, name);
			this.press = press;
		}

		public void back() {
			Ui.box(ux, uy, uw, uh, 6, background(Ui.BUTTON, Ui.BUTTON_HOVER));
		}

		@Override
		void draw() {
			Ui.textCentre(Ui.Face.HEAD, getMessage().getString(), ux + uw / 2, uy + uh / 2 + 5, Ui.TEXT);
		}

		@Override
		public void onPress(InputWithModifiers input) {
			press.run();
		}
	}

	// square button with a white icon on it
	public static class IconButton extends Base {
		private final Runnable press;
		private String icon;
		private int colour = Ui.TEXT;

		public IconButton(UiWindow window, int x, int y, int size, String icon, String name, Runnable press) {
			super(window, x, y, size, size, name);
			this.icon = icon;
			this.press = press;
		}

		public void setIcon(String icon, int colour) {
			this.icon = icon;
			this.colour = colour;
		}

		@Override
		void draw() {
			Ui.box(ux, uy, uw, uh, 6, background(Ui.BUTTON, Ui.BUTTON_HOVER));
			Ui.icon(icon, ux + (uw - 24) / 2, uy + (uh - 24) / 2, 24, active ? colour : 0xFF4A5663);
		}

		@Override
		public void onPress(InputWithModifiers input) {
			press.run();
		}
	}

	public static class Toggle extends Base {
		private final String name;
		private final Consumer<Boolean> set;
		private final UiEase knob = new UiEase(45);
		private boolean on;

		public Toggle(UiWindow window, int right, int middle, String name, boolean on, Consumer<Boolean> set) {
			super(window, right - 40, middle - 11, 40, 22, name);
			this.name = name;
			this.set = set;
			this.on = on;
			label();
		}

		private void label() {
			setMessage(Component.literal(name + ": " + (on ? "on" : "off")));
		}

		@Override
		void draw() {
			float at = knob.to(on ? 1 : 0);
			Ui.box(ux, uy, uw, uh, 6, Ui.mix(background(Ui.BUTTON, Ui.BUTTON_HOVER), Ui.ACCENT_BG, at));
			Ui.push(at * 18, 0);
			Ui.fill(ux + 6, uy + 6, 10, 10, Ui.mix(0xFF8B97A3, 0xFFD9FFEC, at));
			Ui.pop();
		}

		@Override
		public void onPress(InputWithModifiers input) {
			on = !on;
			label();
			set.accept(on);
		}
	}

	// two options side by side
	public static class Choice extends Base {
		private final String name;
		private final String first;
		private final String second;
		private final int split;
		private final Consumer<Boolean> set;
		private final UiEase slide = new UiEase(45);
		private boolean isFirst;

		public Choice(UiWindow window, int right, int middle, String name, String first, String second, boolean isFirst, Consumer<Boolean> set) {
			super(window, right - size(first) - size(second), middle - 13, size(first) + size(second), 26, name);
			this.name = name;
			this.first = first;
			this.second = second;
			this.isFirst = isFirst;
			this.set = set;
			split = size(first);
			label();
		}

		private static int size(String text) {
			return Ui.even(Ui.width(Ui.Face.BODY, text)) + 22;
		}

		private void label() {
			setMessage(Component.literal(name + ": " + (isFirst ? first : second)));
		}

		@Override
		void draw() {
			float at = slide.to(isFirst ? 0 : 1);
			Ui.box(ux, uy, uw, uh, 6, background(Ui.BUTTON, Ui.BUTTON_HOVER));
			Ui.push(at * (split - 2), 0);
			Ui.round(ux + 2, uy + 2, Math.round(split + (uw - split * 2) * at) - 2, uh - 4, 4, Ui.ACCENT_BG);
			Ui.pop();
			Ui.textCentre(Ui.Face.BODY, first, ux + split / 2, uy + 17, Ui.TEXT);
			Ui.textCentre(Ui.Face.BODY, second, ux + split + (uw - split) / 2, uy + 17, Ui.TEXT);
		}

		@Override
		public void onClick(MouseButtonEvent event, boolean doubleClick) {
			boolean clickedFirst = window.unitX(event.x()) < ux + split;
			if (clickedFirst != isFirst) {
				flip();
			}
		}

		@Override
		public void onPress(InputWithModifiers input) {
			flip();
		}

		private void flip() {
			isFirst = !isFirst;
			label();
			set.accept(isFirst);
		}
	}

	// slider that snaps to steps, with the value on its right
	public static class Slider extends AbstractSliderButton {
		private final UiWindow window;
		private final int ux;
		private final int uy;
		private final int uw;
		private final String name;
		private final int min;
		private final int max;
		private final int step;
		private final IntFunction<String> format;
		private final IntConsumer set;
		private final UiEase slide = new UiEase(35);

		public Slider(UiWindow window, int x, int middle, int w, String name, int min, int max, int step, int value,
				IntFunction<String> format, IntConsumer set) {
			super(window.guiX(x), window.guiY(middle - 11), window.guiX(x + w) - window.guiX(x), window.guiY(middle + 11) - window.guiY(middle - 11),
					Component.empty(), (Math.clamp(value, min, max) - min) / (double) (max - min));
			this.window = window;
			ux = x;
			uy = middle;
			uw = w;
			this.name = name;
			this.min = min;
			this.max = max;
			this.step = step;
			this.format = format;
			this.set = set;
			updateMessage();
		}

		private int current() {
			int raw = (int) Math.round(min + value * (max - min));
			return Math.clamp(Math.round(raw / (float) step) * step, min, max);
		}

		@Override
		public void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
			window.begin(graphics);
			float knob = slide.to((int) Math.round((current() - min) / (double) (max - min) * (uw - 12) / 2) * 2);
			Ui.round(ux, uy - 4, uw, 8, 4, Ui.FIELD);
			Ui.round(ux, uy - 4, Math.round(knob) + 8, 8, 4, Ui.ACCENT_BG);
			Ui.push(knob, 0);
			Ui.box(ux, uy - 9, 14, 18, 4, isHoveredOrFocused() ? 0xFFFFFFFF : 0xFFD9FFEC);
			Ui.pop();
			Ui.textRight(format.apply(current()), ux + uw + 74, uy + 4, Ui.ACCENT);
			Ui.end();
		}

		@Override
		protected void updateMessage() {
			setMessage(Component.literal(name + ": " + format.apply(current())));
		}

		@Override
		protected void applyValue() {
			set.accept(current());
		}
	}

	public static class TextField extends EditBox {
		private final UiWindow window;
		private final int ux;
		private final int uy;
		private final int uw;
		private final String placeholder;
		private int from;

		public TextField(UiWindow window, int right, int middle, int w, String name, String value, String placeholder, int limit) {
			super(Minecraft.getInstance().font, window.guiX(right - w), window.guiY(middle - 14),
					window.guiX(right) - window.guiX(right - w), window.guiY(middle + 14) - window.guiY(middle - 14), Component.literal(name));
			this.window = window;
			ux = right - w;
			uy = middle - 14;
			uw = w;
			this.placeholder = placeholder;
			setMaxLength(limit);
			setValue(value);
		}

		private static int measure(String text) {
			return Ui.width(Ui.Face.BODY, text);
		}

		@Override
		public void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
			window.begin(graphics);
			Ui.round(ux, uy, uw, 28, 6, isFocused() ? Ui.ACCENT : Ui.EDGE);
			Ui.round(ux + 2, uy + 2, uw - 4, 24, 4, Ui.FIELD);
			String value = getValue();
			int cursor = Math.min(getCursorPosition(), value.length());
			int room = uw - 20;
			// keep the cursor in view
			from = Math.min(from, cursor);
			while (from < cursor && measure(value.substring(from, cursor)) > room) {
				from++;
			}
			int to = value.length();
			while (to > cursor && measure(value.substring(from, to)) > room) {
				to--;
			}
			if (value.isEmpty()) {
				Ui.text(placeholder, ux + 10, uy + 18, Ui.DIM);
			}
			boolean selected = isFocused() && !getHighlighted().isEmpty();
			Ui.text(value.substring(from, to), ux + 10, uy + 18, selected ? Ui.ACCENT : Ui.TEXT);
			if (isFocused() && System.currentTimeMillis() / 500 % 2 == 0) {
				Ui.fill(ux + 10 + Ui.even(measure(value.substring(from, cursor))), uy + 7, 2, 14, Ui.ACCENT);
			}
			Ui.end();
		}

		@Override
		public void onClick(MouseButtonEvent event, boolean doubleClick) {
			String value = getValue();
			double at = window.unitX(event.x()) - ux - 10;
			int index = from;
			while (index < value.length() && measure(value.substring(from, index + 1)) <= at + 3) {
				index++;
			}
			moveCursorTo(index, false);
		}
	}

}
