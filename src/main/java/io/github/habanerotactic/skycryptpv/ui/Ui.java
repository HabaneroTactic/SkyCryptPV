package io.github.habanerotactic.skycryptpv.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

// draws in its own units instead of gui pixels, so text and corners stay sharp at any gui scale.
// keep coordinates even, they land exactly on real pixels then
public final class Ui {

	public static final String MOD = "skycrypt-pv";

	public static final int PANEL = 0xF0171B22;
	public static final int CARD = 0xFF1A2027;
	public static final int EDGE = 0xFF0A0C10;
	public static final int LINE = 0xFF272F38;
	public static final int BUTTON = 0xFF2A323B;
	public static final int BUTTON_HOVER = 0xFF36404B;
	public static final int FIELD = 0xFF0D1115;
	public static final int TEXT = 0xFFF1F5F4;
	public static final int DIM = 0xFFA3AEB9;
	public static final int GREEN = 0xFF8FE0A4;
	public static final int GREEN_BG = 0xFF1F4A2C;
	public static final int ACCENT = 0xFF6FDCA6;
	public static final int ACCENT_BG = 0xFF1F7A52;
	public static final int YELLOW = 0xFFF6D27A;
	public static final int YELLOW_BG = 0xFF574312;
	public static final int RED = 0xFFF7A8A4;
	public static final int RED_BG = 0xFF5A2222;
	public static final int BLUE = 0xFF9CCBF5;
	public static final int BLUE_BG = 0xFF1D3F60;
	public static final int PINK = 0xFFF0A8DC;
	public static final int PINK_BG = 0xFF572348;

	public enum Face { BODY, HEAD, TITLE }

	// sizes the fonts and corners were made for
	private static final float[] SCALES = {1, 1.5F, 2, 2.5F, 3, 4};

	private record Key(Face face, int scale, String text) {
	}

	private record Line(FormattedCharSequence chars, int width) {
	}

	private static final Map<Key, Line> LINES = new HashMap<>();
	private static final Map<String, Identifier> IDS = new HashMap<>();
	private static GuiGraphicsExtractor graphics;
	// real pixels per unit
	private static float scale = 1;
	private static int variant = 100;

	private Ui() {
	}

	public static float guiScale() {
		return Minecraft.getInstance().getWindow().getGuiScale();
	}

	// closest sharp size to what was asked for
	public static float snap(float pixelsPerUnit) {
		float best = SCALES[0];
		for (float s : SCALES) {
			if (Math.abs(s - pixelsPerUnit) < Math.abs(best - pixelsPerUnit)) {
				best = s;
			}
		}
		return best;
	}

	// next size up or down
	public static float step(float current, int direction) {
		for (int i = 0; i < SCALES.length; i++) {
			if (SCALES[i] == snap(current)) {
				return SCALES[Math.clamp(i + direction, 0, SCALES.length - 1)];
			}
		}
		return current;
	}

	// biggest sharp size that fits, or squashed if even the smallest doesn't
	public static float fit(int width, int height, int screenWidth, int screenHeight) {
		float gui = guiScale();
		float room = Math.min((screenWidth * gui - 16) / width, (screenHeight * gui - 16) / height);
		float best = Math.min(room, SCALES[0]);
		for (float s : SCALES) {
			if (s <= room && s <= Math.max(1, gui)) {
				best = s;
			}
		}
		return best;
	}

	// so widgets can measure text before anything is drawn
	public static void measureAt(float pixelsPerUnit) {
		variant = Math.round(snap(pixelsPerUnit) * 100);
	}

	public static void begin(GuiGraphicsExtractor g, float guiX, float guiY, float pixelsPerUnit) {
		graphics = g;
		scale = pixelsPerUnit;
		variant = Math.round(snap(pixelsPerUnit) * 100);
		float gui = guiScale();
		g.pose().pushMatrix();
		g.pose().translate(Math.round(guiX * gui) / gui, Math.round(guiY * gui) / gui);
		g.pose().scale(pixelsPerUnit / gui, pixelsPerUnit / gui);
	}

	public static void end() {
		graphics.pose().popMatrix();
	}

	// moves what's drawn until pop, by whole pixels so nothing goes blurry
	public static void push(float x, float y) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(Math.round(x * scale) / scale, Math.round(y * scale) / scale);
	}

	public static void pop() {
		graphics.pose().popMatrix();
	}

	// 0 = from, 1 = to
	public static int mix(int from, int to, float amount) {
		int colour = 0;
		for (int shift = 0; shift < 32; shift += 8) {
			int a = from >>> shift & 0xFF;
			int b = to >>> shift & 0xFF;
			colour |= Math.round(a + (b - a) * amount) << shift;
		}
		return colour;
	}

	// whole screen, for sliding up when it opens. 1 = below the bottom, 0 = there
	public static void pushScreen(GuiGraphicsExtractor g, float amount) {
		float gui = guiScale();
		g.pose().pushMatrix();
		g.pose().translate(0, Math.round(amount * g.guiHeight() * gui) / gui);
	}

	private static Line line(Face face, String text) {
		if (LINES.size() > 2000) {
			LINES.clear();
		}
		return LINES.computeIfAbsent(new Key(face, variant, text), key -> {
			Font font = Minecraft.getInstance().font;
			Identifier id = Identifier.fromNamespaceAndPath(MOD, face.name().toLowerCase(java.util.Locale.ROOT) + "_" + variant);
			FormattedCharSequence chars = Component.literal(text)
					.withStyle(Style.EMPTY.withFont(new FontDescription.Resource(id))).getVisualOrderText();
			return new Line(chars, font.width(chars));
		});
	}

	// fonts reload with resource packs
	public static void forgetText() {
		LINES.clear();
	}

	public static int width(Face face, String text) {
		return line(face, text).width;
	}

	// y is the bottom of the letters
	public static void text(Face face, String text, int x, int y, int colour) {
		// letters go blurry unless they start on a whole pixel
		graphics.pose().pushMatrix();
		graphics.pose().translate(Math.round(x * scale) / scale, Math.round(y * scale) / scale);
		graphics.text(Minecraft.getInstance().font, line(face, text).chars, 0, -7, colour, false);
		graphics.pose().popMatrix();
	}

	public static void text(String text, int x, int y, int colour) {
		text(Face.BODY, text, x, y, colour);
	}

	public static void textRight(String text, int right, int y, int colour) {
		text(text, right - even(width(Face.BODY, text)), y, colour);
	}

	public static void textCentre(Face face, String text, int centre, int y, int colour) {
		text(face, text, centre - width(face, text) / 4 * 2, y, colour);
	}

	public static String cut(String text, int width) {
		text = text.replace('\n', ' ');
		if (width(Face.BODY, text) <= width) {
			return text;
		}
		int low = 0;
		int high = text.length();
		while (low < high) {
			int mid = (low + high + 1) / 2;
			if (width(Face.BODY, text.substring(0, mid) + "...") <= width) {
				low = mid;
			} else {
				high = mid - 1;
			}
		}
		return text.substring(0, low).stripTrailing() + "...";
	}

	public static List<String> wrap(String text, int width) {
		List<String> lines = new ArrayList<>();
		for (String paragraph : text.split("\n")) {
			String line = "";
			for (String word : paragraph.split(" ")) {
				String longer = line.isEmpty() ? word : line + " " + word;
				if (!line.isEmpty() && width(Face.BODY, longer) > width) {
					lines.add(line);
					longer = word;
				}
				line = longer;
			}
			lines.add(line);
		}
		return lines;
	}

	// follows the mouse but stays inside the window
	public static void tooltip(List<String> lines, int firstColour, int mouseX, int mouseY, int windowWidth, int windowHeight) {
		int w = lines.stream().mapToInt(line -> width(Face.BODY, line)).max().orElse(0) / 2 * 2 + 26;
		int h = lines.size() * 18 + 14;
		int x = Math.min(mouseX / 2 * 2 + 14, windowWidth - w - 6);
		int y = Math.min(mouseY / 2 * 2 + 14, windowHeight - h - 6);
		round(x - 2, y - 2, w + 4, h + 4, 8, ACCENT_BG);
		round(x, y, w, h, 6, FIELD);
		for (int i = 0; i < lines.size(); i++) {
			text(lines.get(i), x + 12, y + 20 + i * 18, i == 0 ? firstColour : TEXT);
		}
	}

	public static int even(int n) {
		return n + (n & 1);
	}

	public static void fill(int x, int y, int w, int h, int colour) {
		graphics.fill(x, y, x + w, y + h, colour);
	}

	// any width, for bars that grow
	public static void fill(int x, int y, float w, int h, int colour) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(Math.round(w * scale) / scale, 1);
		graphics.fill(0, 0, 1, h, colour);
		graphics.pose().popMatrix();
	}

	// radius 4, 6 or 8
	public static void round(int x, int y, int w, int h, int radius, int colour) {
		graphics.blitSprite(RenderPipelines.GUI_TEXTURED, id("ui/r" + radius + "_" + variant), x, y, w, h, colour);
	}

	public static void box(int x, int y, int w, int h, int radius, int colour) {
		round(x, y, w, h, radius, EDGE);
		round(x + 2, y + 2, w - 4, h - 4, Math.max(4, radius - 2), colour);
	}

	// pixel art, only ever drawn at whole multiples so the pixels stay square
	public static void icon(String name, int x, int y, int size) {
		icon(name, x, y, size, -1);
	}

	public static void icon(String name, int x, int y, int size, int colour) {
		int times = Math.max(1, Math.round(size * scale / 18));
		float drawn = 18 * times / scale;
		graphics.pose().pushMatrix();
		float off = Math.round((size - drawn) / 2 * scale) / scale;
		graphics.pose().translate(x + off, y + off);
		graphics.pose().scale(times / scale, times / scale);
		graphics.blitSprite(RenderPipelines.GUI_TEXTURED, id("icon/" + name), 0, 0, 18, 18, colour);
		graphics.pose().popMatrix();
	}

	// returns its left side
	public static int pill(String text, int right, int middle, int colour, int background) {
		int w = even(width(Face.BODY, text)) + 14;
		round(right - w, middle - 9, w, 18, 8, background);
		text(text, right - w + 7, middle + 4, colour);
		return right - w;
	}

	public static GuiGraphicsExtractor graphics() {
		return graphics;
	}

	private static Identifier id(String path) {
		return IDS.computeIfAbsent(path, p -> Identifier.fromNamespaceAndPath(MOD, p));
	}

}
