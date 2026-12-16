package com.shatteredpixel.shatteredpixeldungeon.web;

import com.badlogic.gdx.audio.Music;
import org.teavm.jso.JSBody;
import org.teavm.jso.JSFunctor;
import org.teavm.jso.JSObject;

public class StreamingHowlMusic implements Music {

	@JSFunctor
	private interface EndCallback extends JSObject {
		void onEnd();
	}

	private JSObject howl;
	private boolean disposed = false;

	public StreamingHowlMusic(String relPath) {
		String url = WebAssetLoader.resolveAssetUrl(relPath);
		this.howl = createHowlJs(url);
	}

	@Override
	public void play() {
		if (disposed || howl == null) return;
		setWantPlayJs(howl, true);
		if (!isPlayingJs(howl)) {
			playJs(howl);
		}
	}

	@Override
	public void pause() {
		if (disposed || howl == null) return;
		setWantPlayJs(howl, false);
		pauseJs(howl);
	}

	@Override
	public void stop() {
		if (disposed || howl == null) return;
		setWantPlayJs(howl, false);
		stopJs(howl);
	}

	@Override
	public boolean isPlaying() {
		if (disposed || howl == null) return false;
		return isPlayingJs(howl);
	}

	@Override
	public void setLooping(boolean isLooping) {
		if (disposed || howl == null) return;
		setLoopJs(howl, isLooping);
	}

	@Override
	public boolean isLooping() {
		if (disposed || howl == null) return false;
		return getLoopJs(howl);
	}

	@Override
	public void setVolume(float volume) {
		if (disposed || howl == null) return;
		setVolumeJs(howl, volume);
	}

	@Override
	public float getVolume() {
		if (disposed || howl == null) return 0f;
		return getVolumeJs(howl);
	}

	@Override
	public void setPan(float pan, float volume) {
		if (disposed || howl == null) return;
		setPanJs(howl, pan, volume);
	}

	@Override
	public void setPosition(float position) {
		if (disposed || howl == null) return;
		setSeekJs(howl, position);
	}

	@Override
	public float getPosition() {
		if (disposed || howl == null) return 0f;
		return getSeekJs(howl);
	}

	@Override
	public void dispose() {
		if (disposed) return;
		disposed = true;
		if (howl != null) {
			disposeJs(howl);
			howl = null;
		}
	}

	@Override
	public void setOnCompletionListener(OnCompletionListener listener) {
		if (disposed || howl == null || listener == null) return;
		setOnEndJs(howl, () -> {
			if (!disposed) {
				listener.onCompletion(StreamingHowlMusic.this);
			}
		});
	}

	@JSBody(params = { "url" }, script =
			"var h = new Howl({" +
			"  src: [url]," +
			"  html5: true," +
			"  preload: true," +
			"  onloaderror: function() {}," +
			"  onplayerror: function() {" +
			"    h.once('unlock', function() {" +
			"      if (!h.__spdDisposed && h.__spdWantPlay) h.play();" +
			"    });" +
			"  }" +
			"});" +
			"h.__spdDisposed = false;" +
			"h.__spdWantPlay = false;" +
			"return h;")
	private static native JSObject createHowlJs(String url);

	@JSBody(params = { "h", "want" }, script = "h.__spdWantPlay = want;")
	private static native void setWantPlayJs(JSObject h, boolean want);

	@JSBody(params = { "h" }, script = "h.play();")
	private static native void playJs(JSObject h);

	@JSBody(params = { "h" }, script = "h.pause();")
	private static native void pauseJs(JSObject h);

	@JSBody(params = { "h" }, script = "h.stop();")
	private static native void stopJs(JSObject h);

	@JSBody(params = { "h" }, script = "return !!h.playing();")
	private static native boolean isPlayingJs(JSObject h);

	@JSBody(params = { "h", "loop" }, script = "h.loop(loop);")
	private static native void setLoopJs(JSObject h, boolean loop);

	@JSBody(params = { "h" }, script = "return !!h.loop();")
	private static native boolean getLoopJs(JSObject h);

	@JSBody(params = { "h", "vol" }, script = "h.volume(vol);")
	private static native void setVolumeJs(JSObject h, float vol);

	@JSBody(params = { "h" }, script = "var v = h.volume(); return typeof v === 'number' ? v : 1.0;")
	private static native float getVolumeJs(JSObject h);

	@JSBody(params = { "h", "pan", "vol" }, script = "if (h.stereo) h.stereo(pan); h.volume(vol);")
	private static native void setPanJs(JSObject h, float pan, float vol);

	@JSBody(params = { "h", "pos" }, script = "h.seek(pos);")
	private static native void setSeekJs(JSObject h, float pos);

	@JSBody(params = { "h" }, script = "var s = h.seek(); return typeof s === 'number' && !isNaN(s) ? s : 0;")
	private static native float getSeekJs(JSObject h);

	@JSBody(params = { "h" }, script =
			"h.__spdDisposed = true;" +
			"h.__spdWantPlay = false;" +
			"h.stop();" +
			"h.unload();")
	private static native void disposeJs(JSObject h);

	@JSBody(params = { "h", "cb" }, script = "h.on('end', function() { cb(); });")
	private static native void setOnEndJs(JSObject h, EndCallback cb);
}
