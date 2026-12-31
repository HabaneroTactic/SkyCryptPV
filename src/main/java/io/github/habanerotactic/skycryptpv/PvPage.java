package io.github.habanerotactic.skycryptpv;

import com.mojang.blaze3d.platform.cursor.CursorType;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import de.keksuccino.rinku.Rinku;
import de.keksuccino.rinku.RinkuBrowser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.util.Util;
import org.cef.browser.CefBrowser;
import org.cef.event.CefMouseWheelEvent;
import org.cef.misc.CefCursorType;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.awt.Rectangle;
import java.nio.ByteBuffer;

// rinku's browser with the bits the viewer needs
public class PvPage extends RinkuBrowser {

	private static final int FPS = 30;

	private volatile long lastPaint = Util.getMillis();
	private volatile CursorType cursor = CursorTypes.ARROW;

	private PvPage(String url) {
		super(Rinku.getClient(), url, false);
		// the viewer has its own shortcuts
		useBrowserControls(false);
		// rinku changes the cursor by itself, but then it also changes while you're over the toolbar
		setCursorChangeListener(id -> cursor = toCursor(CefCursorType.fromId(id)));
	}

	// has to be on the render thread
	public static PvPage create(String url) {
		PvPage page = new PvPage(url);
		page.setCloseAllowed();
		page.createImmediately();
		page.setWindowlessFrameRate(FPS);
		return page;
	}

	public void setActive(boolean on) {
		setWindowlessFrameRate(on ? FPS : 1);
	}

	public long lastPaint() {
		return lastPaint;
	}

	public CursorType cursor() {
		return cursor;
	}

	@Nullable
	public GpuTexture texture() {
		return isTextureReady() ? getRenderer().getTexture() : null;
	}

	@Nullable
	public GpuTextureView textureView() {
		return isTextureReady() ? Minecraft.getInstance().getTextureManager().getTexture(getTextureIdentifier()).getTextureView() : null;
	}

	@Override
	public void onPaint(CefBrowser browser, boolean popup, Rectangle[] dirtyRects, ByteBuffer buffer, int width, int height) {
		super.onPaint(browser, popup, dirtyRects, buffer, width, height);
		lastPaint = Util.getMillis();
	}

	public void repaint() {
		invalidate();
	}

	// by exact pixels (positive = up). rinku's own scroll only does big steps, which is useless on trackpads
	public void scroll(int x, int y, int pixels) {
		if (pixels == 0) {
			return;
		}
		CefMouseWheelEvent event = new CefMouseWheelEvent(CefMouseWheelEvent.WHEEL_UNIT_SCROLL, x, y, pixels, 0);
		event.amount = 1;
		sendMouseWheelEvent(event);
	}

	public void mousePressed(MouseButtonEvent event) {
		sendMousePress((int) event.x(), (int) event.y(), event.button());
	}

	public void mouseReleased(MouseButtonEvent event) {
		sendMouseRelease((int) event.x(), (int) event.y(), event.button());
	}

	public void keyPressed(KeyEvent event) {
		sendKeyPress(event.key(), event.scancode(), event.modifiers());
	}

	public void keyReleased(KeyEvent event) {
		sendKeyRelease(event.key(), event.scancode(), event.modifiers());
	}

	public void charTyped(CharacterEvent event) {
		for (char c : Character.toChars(event.codepoint())) {
			sendKeyTyped(c, 0);
		}
	}

	private static CursorType toCursor(CefCursorType type) {
		return switch (type.glfwId) {
			case GLFW.GLFW_IBEAM_CURSOR -> CursorTypes.IBEAM;
			case GLFW.GLFW_CROSSHAIR_CURSOR -> CursorTypes.CROSSHAIR;
			case GLFW.GLFW_POINTING_HAND_CURSOR -> CursorTypes.POINTING_HAND;
			case GLFW.GLFW_RESIZE_NS_CURSOR -> CursorTypes.RESIZE_NS;
			case GLFW.GLFW_RESIZE_EW_CURSOR -> CursorTypes.RESIZE_EW;
			case GLFW.GLFW_RESIZE_ALL_CURSOR -> CursorTypes.RESIZE_ALL;
			case GLFW.GLFW_NOT_ALLOWED_CURSOR -> CursorTypes.NOT_ALLOWED;
			default -> CursorTypes.ARROW;
		};
	}

}
