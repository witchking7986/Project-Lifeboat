package com.shatteredpixel.shatteredpixeldungeon.web;

import com.badlogic.gdx.audio.Music;
import com.badlogic.gdx.files.FileHandle;
import com.github.xpenatan.gdx.teavm.backends.web.webaudio.howler.HowlTeaAudio;

public class StreamingWebAudio extends HowlTeaAudio {

	@Override
	public Music newMusic(FileHandle file) {
		return new StreamingHowlMusic(file.path());
	}
}
