package io.github.habanerotactic.skycryptpv.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;

// a centred window. turns its own units into gui positions for the widgets inside
public class UiWindow {

	public final int width;
	public final int height;
	public float x;
	public float y;
	public float scale = 1;

	public UiWindow(int width, int height) {
		this.width = width;
		this.height = height;
	}

	public void centre(int screenWidth, int screenHeight) {
		scale = Ui.fit(width, height, screenWidth, screenHeight);
		Ui.measureAt(scale);
		x = (screenWidth - width * perUnit()) / 2;
		y = (screenHeight - height * perUnit()) / 2;
	}

	// gui pixels per unit
	public float perUnit() {
		return scale / Ui.guiScale();
	}

	public void begin(GuiGraphicsExtractor graphics) {
		Ui.begin(graphics, x, y, scale);
	}

	public int guiX(int unit) {
		return Math.round(x + unit * perUnit());
	}

	public int guiY(int unit) {
		return Math.round(y + unit * perUnit());
	}

	public double unitX(double gui) {
		return (gui - x) / perUnit();
	}

	public double unitY(double gui) {
		return (gui - y) / perUnit();
	}

}
