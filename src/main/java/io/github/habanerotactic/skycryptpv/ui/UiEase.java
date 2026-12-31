package io.github.habanerotactic.skycryptpv.ui;

// a number that slides to where it should be. quick at first, then settles, same speed at any fps
public class UiEase {

	private final float speed;
	private float value;
	private boolean started;
	private long last;

	public UiEase(float speed) {
		this.speed = speed;
	}

	// starts somewhere else, so it slides the first time too
	public UiEase(float speed, float from) {
		this.speed = speed;
		value = from;
		started = true;
	}

	// call once a frame. the first time it's just there already
	public float to(float target) {
		long now = System.nanoTime();
		if (started && last != 0) {
			float ms = Math.min(50, (now - last) / 1_000_000F);
			value += (target - value) * (1 - (float) Math.exp(-ms / speed));
		}
		if (!started || Math.abs(target - value) < 0.004F) {
			value = target;
		}
		started = true;
		last = now;
		return value;
	}

	public void jump(float to) {
		value = to;
		started = true;
		last = System.nanoTime();
	}

}
