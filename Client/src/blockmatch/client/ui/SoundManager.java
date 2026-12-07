package blockmatch.client.ui;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import java.util.EnumMap;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * 효과음과 배경음악 재생. 음원 파일 없이 프로그램에서 직접 파형을 만든다.
 * 소리 장치를 여는 일은 시간이 걸릴 수 있어 전용 데몬 스레드에서 하므로 화면과 게임 진행을 막지 않는다.
 * 소리 장치가 없거나 열 수 없으면 소리만 내지 않는다.
 * 음소거는 효과음과 배경음악 모두에 적용되며, 프로그램이 켜져 있는 동안 유지된다.
 */
final class SoundManager {
    enum Sound { PLACE, BURST, MULTI, MULTI3, VICTORY, DEFEAT, COUNT, GO, TURN_UP, TURN_DOWN }

    private static final float SAMPLE_RATE = 44_100f;
    /** 같은 소리를 겹쳐 낼 수 있는 수. */
    private static final int VOICES = 3;
    /** 아주 짧은 소리는 일부 장치에서 들리지 않으므로 뒤에 무음을 채운다. */
    private static final double MIN_SECONDS = 0.25;

    private static final ScheduledExecutorService THREAD = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "game-sound");
        thread.setDaemon(true);
        return thread;
    });
    /** 아래 값은 THREAD에서만 읽고 쓴다. */
    private static final Map<Sound, Clip[]> CLIPS = new EnumMap<>(Sound.class);
    private static final Map<Sound, Integer> NEXT = new EnumMap<>(Sound.class);
    private static boolean unavailable;
    /** 곡마다 한 번만 만들어 둔 반복 재생용 클립. */
    private static final Map<BackgroundMusic.Track, Clip> MUSIC = new EnumMap<>(BackgroundMusic.Track.class);
    private static BackgroundMusic.Track currentTrack = BackgroundMusic.SELECTED;
    /** 남은 시간이 적어지면 곡을 바꾸는 예약. 게임이 끝나거나 새로 시작하면 취소한다. */
    private static ScheduledFuture<?> hurryTask;
    /** 메인 화면이거나 게임이 진행 중이라 배경음악이 나와야 하면 true. 음소거를 풀면 이 값에 따라 다시 재생한다. */
    private static boolean musicWanted;
    /** 버튼(EDT)이 바꾸고 THREAD가 읽는다. */
    private static volatile boolean muted;

    private SoundManager() {
    }

    /** 첫 소리가 늦지 않도록 미리 만들어 둔다. */
    static void preload() {
        THREAD.execute(SoundManager::load);
    }

    static boolean isMuted() {
        return muted;
    }

    static void setMuted(boolean value) {
        muted = value;
        THREAD.execute(() -> {
            if (value) {
                CLIPS.values().forEach(voices -> {
                    for (Clip clip : voices) {
                        clip.stop();
                    }
                });
            }
            updateMusic();
        });
    }

    /**
     * 배경음악을 처음부터 반복 재생하고, 남은 시간이 HURRY_SECONDS가 되면 긴박한 곡으로 바꾼다.
     * 음소거 중이면 풀 때 그 시점의 곡을 재생한다.
     *
     * @param remainingSeconds 게임의 남은 시간. 이미 HURRY_SECONDS 이하면 긴박한 곡부터 재생한다.
     */
    static void startMusic(int remainingSeconds) {
        THREAD.execute(() -> {
            cancelHurry();
            musicWanted = true;
            int untilHurry = remainingSeconds - BackgroundMusic.HURRY_SECONDS;
            if (untilHurry > 0) {
                play(BackgroundMusic.SELECTED);
                hurryTask = THREAD.schedule(() -> play(BackgroundMusic.HURRY), untilHurry, TimeUnit.SECONDS);
            } else {
                play(BackgroundMusic.HURRY);
            }
        });
    }

    /** 메인 화면 곡을 처음부터 반복 재생한다. 게임이 시작되면 startMusic이 게임 곡으로 바꾼다. */
    static void startMenuMusic() {
        THREAD.execute(() -> {
            cancelHurry();
            musicWanted = true;
            play(BackgroundMusic.MENU);
        });
    }

    static void stopMusic() {
        THREAD.execute(() -> {
            cancelHurry();
            musicWanted = false;
            updateMusic();
        });
    }

    private static void cancelHurry() {
        if (hurryTask != null) {
            hurryTask.cancel(false);
            hurryTask = null;
        }
    }

    /** 재생 중인 곡을 멈추고 track을 처음부터 재생한다. */
    private static void play(BackgroundMusic.Track track) {
        MUSIC.values().forEach(Clip::stop);
        currentTrack = track;
        Clip clip = MUSIC.get(track);
        if (clip != null) {
            clip.setFramePosition(0);
        }
        updateMusic();
    }

    private static void updateMusic() {
        if (!musicWanted || muted) {
            MUSIC.values().forEach(Clip::stop);
            return;
        }
        try {
            Clip music = MUSIC.get(currentTrack);
            if (music == null) {
                byte[] data = toBytes(BackgroundMusic.synthesize(currentTrack), false);
                music = AudioSystem.getClip();
                music.open(new AudioFormat(SAMPLE_RATE, 16, 1, true, false), data, 0, data.length);
                MUSIC.put(currentTrack, music);
            }
            if (!music.isRunning()) {
                music.loop(Clip.LOOP_CONTINUOUSLY);
            }
        } catch (Exception e) {
            System.out.println("배경음악을 사용할 수 없습니다: " + e.getMessage());
        }
    }

    /**
     * delayMillis 뒤에 소리를 낸다. 바로 돌아온다.
     *
     * @param gain 음량 조절(dB). 0이면 원래 크기, 음수면 작게
     */
    static void play(Sound sound, float gain, int delayMillis) {
        THREAD.schedule(() -> start(sound, gain), delayMillis, TimeUnit.MILLISECONDS);
    }

    private static void load() {
        if (unavailable || !CLIPS.isEmpty()) {
            return;
        }
        try {
            AudioFormat format = new AudioFormat(SAMPLE_RATE, 16, 1, true, false);
            for (Sound sound : Sound.values()) {
                byte[] data = toBytes(synthesize(sound), true);
                Clip[] voices = new Clip[VOICES];
                for (int i = 0; i < VOICES; i++) {
                    voices[i] = AudioSystem.getClip();
                    voices[i].open(format, data, 0, data.length);
                }
                CLIPS.put(sound, voices);
                NEXT.put(sound, 0);
            }
        } catch (Exception e) {
            unavailable = true;
            System.out.println("효과음을 사용할 수 없습니다: " + e.getMessage());
        }
    }

    private static void start(Sound sound, float gain) {
        load();
        Clip[] voices = CLIPS.get(sound);
        if (muted || unavailable || voices == null) {
            return;
        }
        try {
            int index = NEXT.get(sound);
            NEXT.put(sound, (index + 1) % VOICES);
            Clip clip = voices[index];
            clip.stop();
            clip.setFramePosition(0);
            if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                FloatControl control = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
                control.setValue(Math.max(control.getMinimum(), Math.min(control.getMaximum(), gain)));
            }
            clip.start();
        } catch (RuntimeException e) {
            System.out.println("효과음 재생 실패: " + e.getMessage());
        }
    }

    /** -1~1 범위의 파형. 소리 장치 없이도 만들 수 있다. */
    static double[] synthesize(Sound sound) {
        // 놓기와 줄 삭제 효과음은 EffectSounds에서 고른 것을 쓴다. CLASSIC이면 아래의 처음 소리를 쓴다.
        EffectSounds.Style place = EffectSounds.PLACE_STYLE;
        EffectSounds.Style clear = EffectSounds.CLEAR_STYLE;
        if (sound == Sound.PLACE && place != EffectSounds.Style.CLASSIC) {
            return quieter(EffectSounds.place(place));
        }
        if (sound == Sound.BURST && clear != EffectSounds.Style.CLASSIC) {
            return quieter(EffectSounds.burst(clear));
        }
        if (sound == Sound.MULTI && clear != EffectSounds.Style.CLASSIC) {
            return quieter(EffectSounds.multi(clear, 2));
        }
        if (sound == Sound.MULTI3 && clear != EffectSounds.Style.CLASSIC) {
            return quieter(EffectSounds.multi(clear, 3));
        }
        Random random = new Random(7);
        return switch (sound) {
            // 나무 블록을 내려놓는 짧은 "톡".
            case PLACE -> {
                double[] wave = silence(0.09);
                addSweep(wave, 0, 430, 190, 0.45, 0.022);
                addNoise(wave, random, 0.12, 0.004, 0.5);
                yield wave;
            }
            // 부서지는 잡음, 낮은 울림, 작은 파편 소리.
            case BURST -> {
                double[] wave = silence(0.30);
                addNoise(wave, random, 0.38, 0.055, 0.35);
                addSweep(wave, 0, 170, 60, 0.35, 0.07);
                for (int i = 0; i < 7; i++) {
                    double at = 0.015 + random.nextDouble() * 0.13;
                    double pitch = 1800 + random.nextDouble() * 1800;
                    addSweep(wave, at, pitch, pitch * 0.9, 0.09, 0.015);
                }
                yield wave;
            }
            // 여러 줄을 지웠을 때 올라가는 네 음.
            case MULTI -> {
                double[] wave = silence(0.50);
                double[] notes = {1046.5, 1318.5, 1568.0, 2093.0};
                for (int i = 0; i < notes.length; i++) {
                    addSweep(wave, i * 0.065, notes[i], notes[i], 0.22, 0.09);
                }
                yield wave;
            }
            // 세 줄 이상의 전용 소리가 없는 효과음은 두 줄과 같은 소리를 쓴다.
            case MULTI3 -> synthesize(Sound.MULTI);
            // 이겼을 때: 빠르게 올라가는 네 음 뒤에 밝은 화음이 길게 울리고, 높은 반짝임이 흩어진다.
            case VICTORY -> {
                double[] wave = silence(1.6);
                double[] run = {523.3, 659.3, 784.0, 1046.5};
                for (int i = 0; i < run.length; i++) {
                    addSweep(wave, i * 0.09, run[i], run[i], 0.20, 0.12);
                }
                for (double note : run) {
                    addSweep(wave, 0.40, note, note, 0.11, 0.55);
                    addSweep(wave, 0.40, note * 2, note * 2, 0.03, 0.30);
                }
                for (int i = 0; i < 6; i++) {
                    double pitch = 2600 + random.nextDouble() * 1800;
                    addSweep(wave, 0.45 + i * 0.11, pitch, pitch, 0.05, 0.05);
                }
                yield wave;
            }
            // 3, 2, 1을 셀 때의 짧은 "삑".
            case COUNT -> {
                double[] wave = silence(0.30);
                addSweep(wave, 0, 660, 660, 0.30, 0.08);
                yield wave;
            }
            // 시작할 때: 한 옥타브 높게 길게 울리는 "삐-".
            case GO -> {
                double[] wave = silence(0.70);
                addSweep(wave, 0, 1320, 1320, 0.26, 0.22);
                addSweep(wave, 0, 990, 990, 0.14, 0.22);
                yield wave;
            }
            // 내가 역전했을 때: 8비트 게임의 파워업처럼 빠르게 치솟고 마지막 음이 울린다.
            case TURN_UP -> {
                double[] wave = silence(0.75);
                double[] notes = {523.3, 659.3, 784.0, 1046.5, 1318.5, 1568.0};
                for (int i = 0; i < notes.length; i++) {
                    addSquare(wave, i * 0.045, notes[i], 0.040, 0.045);
                }
                addSquare(wave, 0.27, 2093.0, 0.040, 0.34);
                addSquare(wave, 0.27, 1046.5, 0.025, 0.34);
                yield wave;
            }
            // 역전당했을 때: 같은 음색으로 내려가고 낮은 음에서 끝난다.
            case TURN_DOWN -> {
                double[] wave = silence(0.75);
                double[] notes = {784.0, 622.3, 523.3, 415.3, 329.6};
                for (int i = 0; i < notes.length; i++) {
                    addSquare(wave, i * 0.07, notes[i], 0.040, 0.07);
                }
                addSquare(wave, 0.35, 261.6, 0.048, 0.32);
                yield wave;
            }
            // 졌을 때: 낮게 반음씩 내려가는 세 음과 마지막에 길게 늘어지며 처지는 음.
            case DEFEAT -> {
                double[] wave = silence(1.9);
                double[] notes = {392.0, 370.0, 349.2};
                for (int i = 0; i < notes.length; i++) {
                    addSweep(wave, i * 0.32, notes[i], notes[i], 0.20, 0.22);
                    addSweep(wave, i * 0.32, notes[i] / 2, notes[i] / 2, 0.10, 0.22);
                }
                addSweep(wave, 0.96, 330.0, 247.0, 0.22, 0.60);
                addSweep(wave, 0.96, 165.0, 123.5, 0.12, 0.60);
                yield wave;
            }
        };
    }

    private static double[] quieter(double[] wave) {
        for (int i = 0; i < wave.length; i++) {
            wave[i] *= EffectSounds.VOLUME;
        }
        return wave;
    }

    private static double[] silence(double seconds) {
        return new double[(int) (SAMPLE_RATE * Math.max(seconds, MIN_SECONDS))];
    }

    /** at초부터 seconds초 동안 8비트 느낌의 사각파를 더한다. 뒤로 갈수록 작아진다. */
    private static void addSquare(double[] wave, double at, double frequency, double volume, double seconds) {
        int first = (int) (at * SAMPLE_RATE);
        int last = Math.min(wave.length, first + (int) (seconds * SAMPLE_RATE));
        for (int i = first; i < last; i++) {
            double t = (i - first) / (double) SAMPLE_RATE;
            double edge = Math.min(1, Math.min(t / 0.003, (seconds - t) / 0.008));
            wave[i] += Math.signum(Math.sin(2 * Math.PI * frequency * t)) * volume * edge * (1 - 0.6 * t / seconds);
        }
    }

    /** at초부터 높이가 from에서 to로 바뀌며 decay초 단위로 작아지는 사인파를 더한다. */
    private static void addSweep(double[] wave, double at, double from, double to, double volume, double decay) {
        int first = (int) (at * SAMPLE_RATE);
        double phase = 0;
        for (int i = first; i < wave.length; i++) {
            double t = (i - first) / (double) SAMPLE_RATE;
            double frequency = to + (from - to) * Math.exp(-t / decay);
            phase += 2 * Math.PI * frequency / SAMPLE_RATE;
            double attack = Math.min(1, t / 0.002);
            wave[i] += Math.sin(phase) * volume * attack * Math.exp(-t / decay);
        }
    }

    /** 낮은 음 위주로 거른 잡음을 더한다. smoothing이 1에 가까울수록 날카롭다. */
    private static void addNoise(double[] wave, Random random, double volume, double decay, double smoothing) {
        double previous = 0;
        for (int i = 0; i < wave.length; i++) {
            double t = i / (double) SAMPLE_RATE;
            previous += smoothing * (random.nextDouble() * 2 - 1 - previous);
            wave[i] += previous * volume * Math.min(1, t / 0.001) * Math.exp(-t / decay);
        }
    }

    /**
     * 16비트 리틀 엔디언으로 바꾼다. 효과음은 끝에서 딸깍거리지 않도록 마지막 5ms를 줄인다.
     * 반복하는 배경음악은 이어지는 곳이 끊기지 않도록 줄이지 않는다.
     */
    static byte[] toBytes(double[] wave, boolean fadeOut) {
        int fade = fadeOut ? (int) (SAMPLE_RATE * 0.005) : 0;
        byte[] data = new byte[wave.length * 2];
        for (int i = 0; i < wave.length; i++) {
            double out = fade == 0 ? 1 : Math.min(1, (wave.length - 1 - i) / (double) fade);
            int value = (int) Math.round(Math.max(-1, Math.min(1, wave[i] * out)) * Short.MAX_VALUE);
            data[i * 2] = (byte) value;
            data[i * 2 + 1] = (byte) (value >> 8);
        }
        return data;
    }
}
