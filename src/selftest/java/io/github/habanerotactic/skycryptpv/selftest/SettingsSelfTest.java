package io.github.habanerotactic.skycryptpv.selftest;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.habanerotactic.skycryptpv.PvBrowser;
import io.github.habanerotactic.skycryptpv.PvConfig;
import io.github.habanerotactic.skycryptpv.PvSettingsScreen;
import io.github.habanerotactic.skycryptpv.SkyCryptPV;
import io.github.habanerotactic.skycryptpv.SkyCryptScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Supplier;

// clicks everything in the settings screen. ./gradlew runSelftest -Ptestmode=settings
public class SettingsSelfTest implements ClientModInitializer {

	private static final Logger LOG = LoggerFactory.getLogger("SettingsTest");
	private final Path file = FabricLoader.getInstance().getConfigDir().resolve("skycrypt-pv.properties");
	private byte[] saved;
	private int shotIn;
	private boolean sliding;
	private boolean opening;
	private int step;
	private long since;

	@Override
	public void onInitializeClient() {
		if (!"settings".equals(System.getProperty("skycryptpv.selftest.mode"))) {
			return;
		}
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			try {
				tick(mc);
			} catch (Throwable t) {
				LOG.error("TEST FAIL in step {}", step, t);
				stop(mc);
			}
		});
	}

	private static float ease(Screen screen, String name) throws ReflectiveOperationException {
		var field = screen.getClass().getDeclaredField(name);
		field.setAccessible(true);
		var value = field.get(screen).getClass().getDeclaredField("value");
		value.setAccessible(true);
		return value.getFloat(field.get(screen));
	}

	private void tick(Minecraft mc) throws Exception {
		if (opening && mc.gui.screen() instanceof SkyCryptScreen screen && ease(screen, "opening") < 1) {
			opening = false;
			shot(mc, "6b-opening");
			float at = ease(screen, "opening");
			check("viewer slides up (" + at + ")", at > 0 && at < 1);
		}
		// one tick after the clicks everything is still sliding
		if (sliding) {
			sliding = false;
			shot(mc, "1b-sliding");
			float bar = ease(mc.gui.screen(), "previewBar");
			check("preview slides (" + bar + ")", bar > 0 && bar < 1);
			float size = ease(mc.gui.screen(), "previewSize");
			check("preview size slides (" + size + ")", size > 60 && size < 80);
		}
		if (shotIn > 0 && --shotIn == 0) {
			shot(mc, "5-loading");
		}
		if (step == 0) {
			if (mc.gui.screen() instanceof TitleScreen && mc.gui.overlay() == null) {
				saved = Files.readAllBytes(file);
				PvConfig.simpleMode = false;
				PvConfig.panelSize = 80;
				PvConfig.zoom = 1;
				PvConfig.roundedCorners = true;
				PvConfig.buttonItem = "minecraft:ender_eye";
				PvConfig.defaultPlayer = "";
				scale(mc, 2);
				mc.gui.setScreen(new PvSettingsScreen(null));
				mouse(mc, 1, 1);
				next();
			}
			return;
		}
		if (System.currentTimeMillis() - since < 900) {
			return;
		}
		switch (step) {
			case 1 -> {
				shot(mc, "1-normal");
				flips(mc, "Style: ", 0.9, 0.1, () -> PvConfig.simpleMode);
				flips(mc, "Rounded corners", 0.5, 0.5, () -> PvConfig.roundedCorners);
				flips(mc, "Keep browser warm", 0.5, 0.5, () -> PvConfig.keepWarm);
				flips(mc, "/pv opens", 0.9, 0.1, () -> PvConfig.overridePv);
				flips(mc, "Click names in chat", 0.5, 0.5, () -> PvConfig.chatPlainClick);
				flips(mc, "Chat hint", 0.5, 0.5, () -> PvConfig.chatHint);
				flips(mc, "Look hint", 0.5, 0.5, () -> PvConfig.lookHint);
				click(mc, "Size", 0.99);
				check("size to full screen", PvConfig.panelSize == 100);
				click(mc, "Size", 0.01);
				check("size to 60", PvConfig.panelSize == 60);
				click(mc, "Page zoom", 0.01);
				check("zoom to 50", PvConfig.zoom == 0.5);
				click(mc, "Page zoom", 0.99);
				check("zoom to 200", PvConfig.zoom == 2);
				click(mc, "Page zoom", 0.5);
				LOG.info("TEST zoom in the middle is {}", PvConfig.zoom);
				click(mc, "Style: ", 0.1);
				((EditBox) find(mc, "Default /pv")).setValue("Refraction");
				((EditBox) find(mc, "Button item")).setValue("minecraft:not_a_thing");
				sliding = true;
				next();
			}
			case 2 -> {
				shot(mc, "2-changed");
				check("and gets there", ease(mc.gui.screen(), "previewBar") == 0 && ease(mc.gui.screen(), "previewSize") == 60);
				click(mc, "Change", 0.5);
				check("change opens key binds", mc.gui.screen() instanceof KeyBindsScreen);
				mc.gui.screen().onClose();
				check("and comes back", mc.gui.screen() instanceof PvSettingsScreen);
				check("typed name kept", ((EditBox) find(mc, "Default /pv")).getValue().equals("Refraction"));
				scale(mc, 4);
				next();
			}
			case 3 -> {
				shot(mc, "3-gui-scale-4");
				scale(mc, 3);
				AbstractWidget w = find(mc, "Keep browser warm");
				mouse(mc, w.getX() + w.getWidth() / 2.0, w.getY() + w.getHeight() / 2.0);
				next();
			}
			case 4 -> {
				shot(mc, "4-tooltip-scale-3");
				int missing = 0;
				for (var child : mc.gui.screen().children()) {
					if (child instanceof AbstractWidget w && w.getMessage().getString().isBlank()) {
						missing++;
					}
				}
				check("every widget has a name for the narrator", missing == 0);
				click(mc, "Done", 0.5);
				check("done closes it", !(mc.gui.screen() instanceof PvSettingsScreen));
				PvConfig.defaultPlayer = "";
				PvConfig.panelSize = 100;
				PvConfig.load();
				check("saved to the file", PvConfig.defaultPlayer.equals("Refraction") && PvConfig.panelSize == 60 && PvConfig.simpleMode);
				check("unknown item goes back to the ender eye", PvConfig.buttonItem.equals("minecraft:ender_eye"));
				// the viewer has to be in a world, otherwise there's no game behind it
				String id = "pvtest-" + System.currentTimeMillis();
				mc.createWorldOpenFlows().createFreshLevel(id,
						new LevelSettings(id, GameType.CREATIVE, LevelSettings.DifficultySettings.DEFAULT, true, WorldDataConfiguration.DEFAULT),
						WorldOptions.testWorldWithRandomSeed(), WorldPresets::createTestWorldDimensions, new TitleScreen());
				next();
			}
			case 5 -> {
				if (mc.player == null || mc.gui.screen() != null || !PvBrowser.isReady() || System.currentTimeMillis() - since < 6000) {
					return;
				}
				// the viewer on its own, simple style and full screen
				scale(mc, 2);
				PvConfig.simpleMode = true;
				PvConfig.panelSize = 100;
				PvConfig.zoom = 1;
				mc.gui.setScreen(new SkyCryptScreen(SkyCryptPV.statsUrl("HabaneroTactic", null)));
				mouse(mc, 1, 1);
				next();
			}
			case 6 -> {
				if (!loaded(mc)) {
					return;
				}
				shot(mc, "6-simple");
				click(mc, "Close", 0.5);
				check("x closes the viewer when it's on top of the page", !(mc.gui.screen() instanceof SkyCryptScreen));
				PvConfig.simpleMode = false;
				PvConfig.panelSize = 80;
				mc.gui.setScreen(new SkyCryptScreen(SkyCryptPV.statsUrl("HabaneroTactic", null)));
				opening = true;
				next();
			}
			case 7 -> {
				if (!loaded(mc)) {
					return;
				}
				double before = PvConfig.zoom;
				click(mc, "Zoom in", 0.5);
				check("zoom button", PvConfig.zoom > before);
				click(mc, "Zoom out", 0.5);
				boolean starred = PvConfig.isFavourite("HabaneroTactic");
				click(mc, "Favourite", 0.5);
				check("star button", PvConfig.isFavourite("HabaneroTactic") != starred);
				click(mc, "Favourite", 0.5);
				mc.gui.screen().keyPressed(new net.minecraft.client.input.KeyEvent(org.lwjgl.glfw.GLFW.GLFW_KEY_F, 0, org.lwjgl.glfw.GLFW.GLFW_MOD_SUPER));
				click(mc, "Find", 0.5);
				check("clicking the find box keeps it focused", find(mc, "Find").isFocused());
				AbstractWidget w = find(mc, "Favourite");
				mouse(mc, w.getX() + w.getWidth() / 2.0, w.getY() + w.getHeight() / 2.0);
				next();
			}
			case 8 -> {
				shot(mc, "7-toolbar");
				scale(mc, 4);
				next();
			}
			case 9 -> {
				shot(mc, "8-toolbar-scale-4");
				PvConfig.panelSize = 60;
				scale(mc, 2);
				mouse(mc, 1, 1);
				next();
			}
			case 10 -> {
				shot(mc, "9-size-60");
				PvConfig.panelSize = 100;
				scale(mc, 2);
				next();
			}
			case 11 -> {
				shot(mc, "10-full-screen");
				PvConfig.panelSize = 80;
				PvConfig.roundedCorners = false;
				scale(mc, 2);
				next();
			}
			case 12 -> {
				shot(mc, "11-square");
				PvConfig.roundedCorners = true;
				scale(mc, 2);
				Screen viewer = mc.gui.screen();
				AbstractWidget back = find(mc, "Back");
				clickAt(viewer, viewer.width / 2.0, back.getY() + 1);
				check("clicking the toolbar doesn't close it", mc.gui.screen() == viewer);
				clickAt(viewer, back.getX() - 10, back.getY() + 5);
				check("clicking next to the toolbar closes it", mc.gui.screen() != viewer);
				mc.gui.setScreen(new SkyCryptScreen(SkyCryptPV.statsUrl("HabaneroTactic", null)));
				mouse(mc, 1, 1);
				((SkyCryptScreen) mc.gui.screen()).load(SkyCryptPV.statsUrl("Refraction", null));
				shotIn = 2;
				next();
			}
			case 13 -> {
				LOG.info("TEST DONE");
				stop(mc);
			}
			default -> {
			}
		}
	}

	private boolean loaded(Minecraft mc) {
		if (System.currentTimeMillis() - since > 45_000) {
			throw new IllegalStateException("page didn't load");
		}
		return mc.gui.screen() instanceof SkyCryptScreen screen && screen.browser() != null && PvBrowser.pendingUrl() == null
				&& System.currentTimeMillis() - since > (screen.browser().isLoading() ? 20_000 : 4000); // ads can hang forever
	}

	private void flips(Minecraft mc, String name, double first, double second, Supplier<Boolean> value) {
		boolean before = value.get();
		click(mc, name, before ? first : second);
		boolean once = value.get();
		click(mc, name, once ? first : second);
		check(name + " flips and flips back", once != before && value.get() == before);
	}

	private static AbstractWidget find(Minecraft mc, String name) {
		for (var child : mc.gui.screen().children()) {
			if (child instanceof AbstractWidget w && w.getMessage().getString().startsWith(name)) {
				return w;
			}
		}
		throw new IllegalStateException("no widget called " + name);
	}

	private static void clickAt(Screen screen, double x, double y) {
		MouseButtonEvent event = new MouseButtonEvent(x, y, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
		screen.mouseClicked(event, false);
		screen.mouseReleased(event);
	}

	private static void click(Minecraft mc, String name, double across) {
		AbstractWidget w = find(mc, name);
		Screen screen = mc.gui.screen();
		MouseButtonEvent event = new MouseButtonEvent(w.getX() + w.getWidth() * across, w.getY() + w.getHeight() / 2.0,
				new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
		screen.mouseClicked(event, false);
		screen.mouseReleased(event);
	}

	private static void scale(Minecraft mc, int scale) {
		mc.options.guiScale().set(scale);
		mc.resizeGui();
	}

	private static void mouse(Minecraft mc, double x, double y) throws ReflectiveOperationException {
		double toScreen = mc.getWindow().getGuiScale() * mc.getWindow().getScreenWidth() / (double) mc.getWindow().getWidth();
		for (String name : new String[]{"xpos", "ypos"}) {
			var field = net.minecraft.client.MouseHandler.class.getDeclaredField(name);
			field.setAccessible(true);
			field.setDouble(mc.mouseHandler, (name.equals("xpos") ? x : y) * toScreen);
		}
	}

	private void next() {
		step++;
		since = System.currentTimeMillis();
	}

	private static void check(String what, boolean ok) {
		if (ok) {
			LOG.info("TEST OK: {}", what);
		} else {
			LOG.error("TEST FAIL: {}", what);
		}
	}

	private static void shot(Minecraft mc, String name) {
		Screenshot.grab(mc.gameDirectory, "settings-" + name + ".png", mc.gameRenderer.mainRenderTarget(), 1, message -> { });
	}

	// put the dev config back how it was
	private void stop(Minecraft mc) {
		step = 99;
		try {
			if (saved != null) {
				Files.write(file, saved);
			}
		} catch (java.io.IOException e) {
			LOG.warn("couldn't restore the config", e);
		}
		mc.options.guiScale().set(0);
		mc.stop();
	}

}
