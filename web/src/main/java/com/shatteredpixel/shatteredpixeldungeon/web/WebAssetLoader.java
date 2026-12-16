package com.shatteredpixel.shatteredpixeldungeon.web;

import com.badlogic.gdx.Gdx;
import com.github.xpenatan.gdx.teavm.backends.web.WebFileHandle;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import org.teavm.jso.JSBody;
import org.teavm.jso.JSFunctor;
import org.teavm.jso.JSObject;
import org.teavm.jso.typedarrays.ArrayBuffer;
import org.teavm.jso.typedarrays.Int8Array;

public final class WebAssetLoader {

	private WebAssetLoader() {
	}

	@JSFunctor
	public interface BootPackCallback extends JSObject {
		void onResult(Int8Array data);
	}

	@JSFunctor
	private interface FetchCallback extends JSObject {
		void onResult(ArrayBuffer buffer);
	}

	private static final HashMap<String, ArrayList<Runnable>> IN_FLIGHT = new HashMap<>();

	public static void takePreloadedBootPack(BootPackCallback callback) {
		takeBootPackJs(callback);
	}

	public static boolean unpackBootPack(Int8Array raw) {
		if (raw == null || raw.getLength() < 8) {
			return false;
		}
		byte[] data = raw.copyToJavaArray();
		if (data.length < 8
				|| data[0] != 'S' || data[1] != 'P'
				|| data[2] != 'D' || data[3] != 'B') {
			return false;
		}

		int pos = 4;
		int fileCount = readIntBE(data, pos);
		pos += 4;
		if (fileCount <= 0 || fileCount > 5000) {
			return false;
		}

		for (int i = 0; i < fileCount; i++) {
			if (pos + 2 > data.length) {
				return false;
			}
			int pathLen = ((data[pos] & 0xFF) << 8) | (data[pos + 1] & 0xFF);
			pos += 2;
			if (pathLen <= 0 || pos + pathLen + 4 > data.length) {
				return false;
			}
			String relPath = new String(data, pos, pathLen, StandardCharsets.UTF_8);
			pos += pathLen;

			int contentLen = readIntBE(data, pos);
			pos += 4;
			if (contentLen < 0 || pos + contentLen > data.length) {
				return false;
			}
			byte[] fileBytes = new byte[contentLen];
			if (contentLen > 0) {
				System.arraycopy(data, pos, fileBytes, 0, contentLen);
				pos += contentLen;
			}
			writeInternalFile(relPath, fileBytes);
		}
		return true;
	}

	public static void fetchFilesParallel(String[] relPaths, Runnable onComplete) {
		if (relPaths == null || relPaths.length == 0) {
			if (onComplete != null) onComplete.run();
			return;
		}

		ArrayList<String> missing = new ArrayList<>();
		for (String rawPath : relPaths) {
			if (rawPath == null || rawPath.isEmpty()) continue;
			String path = normalizePath(rawPath);
			if (!Gdx.files.internal(path).exists()) {
				missing.add(path);
			}
		}

		if (missing.isEmpty()) {
			if (onComplete != null) onComplete.run();
			return;
		}

		final int[] remaining = { missing.size() };
		final boolean[] finished = { false };

		Runnable markOneDone = () -> {
			if (finished[0]) return;
			remaining[0]--;
			if (remaining[0] <= 0) {
				finished[0] = true;
				if (onComplete != null) {
					Gdx.app.postRunnable(onComplete);
				}
			}
		};

		for (String path : missing) {
			ArrayList<Runnable> waiters = IN_FLIGHT.get(path);
			if (waiters != null) {
				waiters.add(markOneDone);
				continue;
			}

			final ArrayList<Runnable> newWaiters = new ArrayList<>();
			newWaiters.add(markOneDone);
			IN_FLIGHT.put(path, newWaiters);

			String url = resolveAssetUrl(path);
			fetchBinaryJs(url, buffer -> {
				if (buffer != null) {
					Int8Array view = new Int8Array(buffer);
					writeInternalFile(path, view.copyToJavaArray());
				}
				ArrayList<Runnable> doneWaiters = IN_FLIGHT.remove(path);
				if (doneWaiters != null) {
					for (Runnable r : doneWaiters) {
						r.run();
					}
				}
			});
		}
	}

	public static String resolveAssetUrl(String relPath) {
		return resolveAssetUrlJs(normalizePath(relPath));
	}

	private static String normalizePath(String path) {
		String p = path.trim().replace('\\', '/');
		while (p.startsWith("/")) {
			p = p.substring(1);
		}
		return p;
	}

	private static void writeInternalFile(String relPath, byte[] bytes) {
		WebFileHandle fh = (WebFileHandle) Gdx.files.internal(normalizePath(relPath));
		try (OutputStream out = fh.write(false, Math.max(256, bytes.length))) {
			out.write(bytes);
		} catch (Exception e) {
			throw new RuntimeException("Failed to write web asset into memory storage: " + relPath, e);
		}
	}

	private static int readIntBE(byte[] b, int off) {
		return ((b[off] & 0xFF) << 24)
				| ((b[off + 1] & 0xFF) << 16)
				| ((b[off + 2] & 0xFF) << 8)
				| (b[off + 3] & 0xFF);
	}

	@JSBody(params = { "relPath" }, script =
			"return new URL('assets/' + relPath, document.baseURI).href;")
	private static native String resolveAssetUrlJs(String relPath);

	@JSBody(params = { "url", "cb" }, script =
			"fetch(url, { credentials: 'same-origin' })" +
			"  .then(function(r) { return r.ok ? r.arrayBuffer() : null; })" +
			"  .then(function(buf) { cb(buf); })" +
			"  .catch(function() { cb(null); });")
	private static native void fetchBinaryJs(String url, FetchCallback cb);

	@JSBody(params = { "cb" }, script =
			"var p = window.__spdBootPackPromise;" +
			"if (!p && typeof DecompressionStream !== 'undefined') {" +
			"  var url = new URL('assets/boot.pack.gz', document.baseURI).href;" +
			"  p = fetch(url).then(function(r) {" +
			"    if (!r.ok || !r.body) return null;" +
			"    var ds = new DecompressionStream('gzip');" +
			"    return new Response(r.body.pipeThrough(ds)).arrayBuffer();" +
			"  }).catch(function() { return null; });" +
			"}" +
			"if (!p) { cb(null); return; }" +
			"window.__spdBootPackPromise = null;" +
			"p.then(function(buf) { cb(buf ? new Int8Array(buf) : null); })" +
			" .catch(function() { cb(null); });")
	private static native void takeBootPackJs(BootPackCallback cb);
}
