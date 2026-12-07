package blockmatch.client.ui;

import java.util.Random;

/**
 * 배경음악. 효과음처럼 음원 파일 없이 파형을 직접 만든다. 곡마다 8마디이며 끊김 없이 반복된다.
 * 메인 화면 곡은 MENU에서, 게임에서 쓸 곡은 SELECTED에서, 남은 시간이 얼마 없을 때 바꿔 트는 곡은 HURRY에서 고른다.
 */
final class BackgroundMusic {
    enum Track { BRIGHT, CALM, ARCADE, TENSE, HURRY_FAST, HURRY_CLOCK, HURRY_HEART, HURRY_SIREN,
            BOUNCE, MUSIC_BOX, LOFI, ADVENTURE,
            SUNNY, PICNIC, CANDY, BALLOON, SKIP }

    /** 메인 화면과, 게임 창에서 상대를 기다리는 동안 재생할 곡. */
    static final Track MENU = Track.BALLOON;
    /** 게임 중에 재생할 곡. */
    static final Track SELECTED = Track.ARCADE;
    /** 남은 시간이 HURRY_SECONDS 이하일 때 재생할 곡. */
    static final Track HURRY = Track.HURRY_FAST;
    static final int HURRY_SECONDS = 30;

    static final float SAMPLE_RATE = 44_100f;
    /** 효과음이 묻히지 않도록 맞추는 가장 큰 진폭. */
    private static final double PEAK = 0.22;
    /** 한 마디를 8분음표 8개로 나눈다. */
    private static final int STEPS = 8;

    private enum Wave { SINE, TRIANGLE, SQUARE }

    private BackgroundMusic() {
    }

    /** 한 번 반복할 분량의 -1~1 파형. 음 높이는 MIDI 번호(60 = 가운데 도)로 적는다. */
    static double[] synthesize(Track track) {
        double[] wave = switch (track) {
            case BRIGHT -> bright();
            case CALM -> calm();
            case ARCADE -> arcade();
            case TENSE -> tense();
            case HURRY_FAST -> hurryFast();
            case HURRY_CLOCK -> hurryClock();
            case HURRY_HEART -> hurryHeart();
            case HURRY_SIREN -> hurrySiren();
            case BOUNCE -> bounce();
            case MUSIC_BOX -> musicBox();
            case LOFI -> lofi();
            case ADVENTURE -> adventure();
            case SUNNY -> sunny();
            case PICNIC -> picnic();
            case CANDY -> candy();
            case BALLOON -> balloon();
            case SKIP -> skip();
        };
        double max = 0;
        for (double value : wave) {
            max = Math.max(max, Math.abs(value));
        }
        for (int i = 0; i < wave.length; i++) {
            wave[i] *= PEAK / max;
        }
        return wave;
    }

    /** 밝고 경쾌한 곡. 통통 튀는 멜로디와 가벼운 박자. (다장조, 112 BPM) */
    private static double[] bright() {
        Song song = new Song(112, 8);
        int[][] chords = {{60, 64, 67}, {55, 59, 62}, {57, 60, 64}, {53, 57, 60}};
        int[][] melody = {
                {76, 0, 79, 76, 72, 0, 74, 76}, {74, 0, 71, 0, 67, 71, 74, 0},
                {72, 0, 76, 72, 69, 0, 71, 72}, {69, 0, 72, 0, 77, 76, 74, 0},
                {76, 79, 84, 0, 79, 0, 76, 79}, {74, 0, 79, 74, 71, 0, 74, 79},
                {81, 0, 79, 76, 72, 0, 76, 0}, {77, 76, 74, 72, 74, 0, 79, 0}};
        playBright(song, chords, melody);
        return song.wave;
    }

    /** BRIGHT풍 반주: 세모파 멜로디, 베이스와 화음이 번갈아 나오는 쿵짝 박자. chords는 네 마디마다 반복한다. */
    private static void playBright(Song song, int[][] chords, int[][] melody) {
        for (int bar = 0; bar < 8; bar++) {
            int[] chord = chords[bar % 4];
            song.melody(bar, melody[bar], Wave.TRIANGLE, 0.30, 0.22);
            for (int beat = 0; beat < 4; beat++) {
                song.note(bar, beat * 2, chord[0] - 24 + (beat % 2) * 7, Wave.TRIANGLE, 0.34, 0.20);
                for (int pitch : chord) {
                    song.note(bar, beat * 2 + 1, pitch, Wave.SINE, 0.08, 0.10);
                }
                song.hat(bar, beat * 2 + 1, 0.07);
            }
            song.kick(bar, 0, 0.35);
            song.kick(bar, 4, 0.35);
        }
    }

    /** 잔잔한 곡. 긴 화음 위에 종소리 같은 분산화음, 북 없음. (바장조, 76 BPM) */
    private static double[] calm() {
        Song song = new Song(76, 8);
        int[][] chords = {{53, 57, 60, 64}, {52, 55, 59, 62}, {50, 53, 57, 60}, {48, 52, 55, 59}};
        int[] order = {0, 1, 2, 3, 2, 3, 1, 2};
        int[] top = {81, 79, 77, 76, 84, 83, 81, 79};
        for (int bar = 0; bar < 8; bar++) {
            int[] chord = chords[bar % 4];
            for (int pitch : chord) {
                song.pad(bar, pitch, 0.09);
            }
            song.note(bar, 0, chord[0] - 12, Wave.SINE, 0.28, 1.6);
            for (int step = 0; step < STEPS; step++) {
                song.note(bar, step, chord[order[step]] + 12, Wave.SINE, 0.15, 0.55);
            }
            song.note(bar, 4, top[bar], Wave.SINE, 0.14, 0.9);
        }
        return song.wave;
    }

    /** 8비트 오락실풍. 네모파 멜로디와 빠른 박자. (가단조, 140 BPM) */
    private static double[] arcade() {
        Song song = new Song(140, 8);
        int[] roots = {45, 41, 48, 43};
        int[][] melody = {
                {69, 72, 76, 72, 81, 0, 76, 72}, {65, 69, 72, 69, 77, 0, 72, 69},
                {72, 76, 79, 76, 84, 0, 79, 76}, {67, 71, 74, 71, 79, 77, 74, 71},
                {81, 0, 81, 79, 76, 0, 72, 76}, {77, 0, 77, 76, 72, 0, 69, 72},
                {79, 0, 79, 81, 84, 0, 79, 0}, {74, 76, 77, 79, 80, 0, 80, 0}};
        for (int bar = 0; bar < 8; bar++) {
            song.melody(bar, melody[bar], Wave.SQUARE, 0.13, 0.16);
            for (int step = 0; step < STEPS; step++) {
                song.note(bar, step, roots[bar % 4] + (step % 2) * 12, Wave.SQUARE, 0.10, 0.10);
                song.hat(bar, step, step % 2 == 0 ? 0.04 : 0.08);
            }
            song.kick(bar, 0, 0.34);
            song.kick(bar, 4, 0.34);
            song.snare(bar, 2, 0.18);
            song.snare(bar, 6, 0.18);
        }
        return song.wave;
    }

    /** 긴장감 있는 대결풍. 쉬지 않는 낮은 음과 박자마다 치는 북. (라단조, 128 BPM) */
    private static double[] tense() {
        Song song = new Song(128, 8);
        int[][] chords = {{62, 65, 69}, {58, 62, 65}, {55, 58, 62}, {57, 61, 64}};
        int[][] melody = {
                {74, 0, 0, 77, 0, 0, 76, 0}, {74, 0, 0, 70, 0, 0, 0, 0},
                {74, 0, 0, 79, 0, 0, 77, 0}, {76, 0, 0, 73, 0, 69, 73, 76},
                {81, 0, 0, 77, 0, 0, 74, 0}, {82, 0, 81, 0, 77, 0, 0, 0},
                {79, 0, 77, 0, 74, 0, 70, 0}, {73, 0, 76, 0, 79, 0, 81, 0}};
        for (int bar = 0; bar < 8; bar++) {
            int[] chord = chords[bar % 4];
            song.melody(bar, melody[bar], Wave.TRIANGLE, 0.28, 0.40);
            for (int step = 0; step < STEPS; step++) {
                song.note(bar, step, chord[0] - 24, Wave.SQUARE, step % 2 == 0 ? 0.13 : 0.09, 0.12);
                song.note(bar, step, chord[step % 3], Wave.SINE, 0.07, 0.09);
            }
            for (int beat = 0; beat < 4; beat++) {
                song.kick(bar, beat * 2, 0.36);
                song.hat(bar, beat * 2 + 1, 0.07);
            }
            song.snare(bar, 6, 0.16);
        }
        return song.wave;
    }

    /** 오락실풍 곡을 더 빠르고 높게 몰아치는 곡. (가단조, 184 BPM) */
    private static double[] hurryFast() {
        Song song = new Song(184, 8);
        int[] roots = {45, 46, 45, 44};
        int[][] chords = {{69, 72, 76}, {70, 74, 77}, {69, 72, 76}, {68, 71, 76}};
        int[] order = {0, 1, 2, 1, 0, 1, 2, 1};
        for (int bar = 0; bar < 8; bar++) {
            int[] chord = chords[bar % 4];
            int octave = bar < 4 ? 0 : 12;
            for (int step = 0; step < STEPS; step++) {
                song.note(bar, step, chord[order[step]] + octave, Wave.SQUARE, 0.13, 0.08);
                song.note(bar, step, roots[bar % 4] + (step % 2) * 12, Wave.SQUARE, 0.11, 0.07);
                song.hat(bar, step, 0.08);
            }
            for (int beat = 0; beat < 4; beat++) {
                song.kick(bar, beat * 2, 0.36);
            }
            song.snare(bar, 2, 0.18);
            song.snare(bar, 6, 0.18);
        }
        return song.wave;
    }

    /** 째깍째깍 시계 소리와 낮게 반복되는 음. 마디가 갈수록 음이 높아진다. (120 BPM) */
    private static double[] hurryClock() {
        Song song = new Song(120, 8);
        for (int bar = 0; bar < 8; bar++) {
            int root = 45 + bar / 2;
            for (int step = 0; step < STEPS; step++) {
                // 째(높은 음)와 깍(낮은 음)을 번갈아 낸다.
                song.note(bar, step, step % 2 == 0 ? 96 : 91, Wave.SINE, 0.30, 0.018);
                song.hat(bar, step, 0.10);
                song.note(bar, step, root, Wave.TRIANGLE, 0.22, 0.09);
            }
            song.note(bar, 0, root + 24, Wave.SQUARE, 0.08, 0.35);
            song.note(bar, 4, root + 25, Wave.SQUARE, 0.08, 0.35);
            song.kick(bar, 0, 0.30);
        }
        return song.wave;
    }

    /** 두근거리는 심장 박동과 불안한 긴 음. 멜로디가 거의 없다. (100 BPM) */
    private static double[] hurryHeart() {
        Song song = new Song(100, 8);
        for (int bar = 0; bar < 8; bar++) {
            for (int beat = 0; beat < 4; beat += 2) {
                song.kick(bar, beat * 2, 0.60);
                song.kick(bar, beat * 2 + 1, 0.42);
            }
            song.pad(bar, bar % 2 == 0 ? 57 : 58, 0.10);
            song.pad(bar, bar % 2 == 0 ? 63 : 64, 0.08);
            song.note(bar, 6, 81 + bar % 2, Wave.SINE, 0.12, 0.25);
            if (bar >= 4) {
                for (int step = 0; step < STEPS; step++) {
                    song.hat(bar, step, 0.05);
                }
            }
        }
        return song.wave;
    }

    /** 경보음처럼 두 음이 번갈아 울리고 북이 몰아친다. (160 BPM) */
    private static double[] hurrySiren() {
        Song song = new Song(160, 8);
        for (int bar = 0; bar < 8; bar++) {
            int lift = bar < 4 ? 0 : 2;
            for (int beat = 0; beat < 4; beat++) {
                song.note(bar, beat * 2, (beat % 2 == 0 ? 81 : 75) + lift, Wave.SQUARE, 0.12, 0.22);
                song.kick(bar, beat * 2, 0.36);
                song.snare(bar, beat * 2 + 1, 0.12);
            }
            for (int step = 0; step < STEPS; step++) {
                song.note(bar, step, 38 + lift + (step % 4 == 3 ? 1 : 0), Wave.SQUARE, 0.12, 0.08);
                song.hat(bar, step, 0.06);
            }
        }
        return song.wave;
    }

    /** 통통 튀는 장난감풍. 짧게 끊어 치는 실로폰 같은 음과 손뼉 박자. (사장조, 120 BPM) */
    private static double[] bounce() {
        Song song = new Song(120, 8);
        int[][] chords = {{55, 59, 62}, {60, 64, 67}, {57, 60, 64}, {62, 66, 69}};
        int[][] melody = {
                {79, 0, 83, 0, 86, 83, 0, 79}, {84, 0, 79, 0, 76, 79, 0, 0},
                {81, 0, 84, 0, 88, 84, 0, 81}, {86, 0, 81, 0, 78, 0, 81, 0},
                {83, 83, 0, 86, 0, 83, 79, 0}, {84, 84, 0, 88, 0, 84, 79, 0},
                {81, 0, 83, 84, 0, 81, 76, 0}, {78, 0, 81, 0, 86, 0, 0, 0}};
        for (int bar = 0; bar < 8; bar++) {
            int[] chord = chords[bar % 4];
            song.melody(bar, melody[bar], Wave.SINE, 0.30, 0.09);
            for (int beat = 0; beat < 4; beat++) {
                song.note(bar, beat * 2, chord[beat % 2 == 0 ? 0 : 2] - 12, Wave.TRIANGLE, 0.32, 0.09);
                for (int pitch : chord) {
                    song.note(bar, beat * 2 + 1, pitch, Wave.TRIANGLE, 0.07, 0.05);
                }
            }
            song.kick(bar, 0, 0.30);
            song.kick(bar, 4, 0.30);
            song.snare(bar, 2, 0.08);
            song.snare(bar, 6, 0.08);
        }
        return song.wave;
    }

    /** 오르골풍. 높고 맑은 음이 길게 울리며 북이 없다. (다장조, 92 BPM) */
    private static double[] musicBox() {
        Song song = new Song(92, 8);
        int[][] chords = {{60, 64, 67}, {57, 60, 64}, {53, 57, 60}, {55, 59, 62}};
        int[][] melody = {
                {88, 0, 84, 0, 91, 0, 88, 0}, {84, 0, 81, 0, 88, 0, 0, 0},
                {81, 0, 84, 0, 89, 0, 88, 86}, {83, 0, 86, 0, 91, 0, 0, 0},
                {88, 0, 91, 0, 96, 0, 91, 88}, {93, 0, 88, 0, 84, 0, 0, 0},
                {89, 0, 88, 0, 84, 0, 81, 0}, {86, 0, 83, 0, 79, 0, 83, 86}};
        for (int bar = 0; bar < 8; bar++) {
            int[] chord = chords[bar % 4];
            song.melody(bar, melody[bar], Wave.SINE, 0.24, 0.50);
            for (int step = 0; step < STEPS; step++) {
                song.note(bar, step, chord[step % 3] + 12, Wave.SINE, 0.09, 0.30);
            }
            song.note(bar, 0, chord[0] - 12, Wave.SINE, 0.20, 1.2);
        }
        return song.wave;
    }

    /** 느긋한 로파이풍. 부드러운 7화음과 느린 북, 드문 멜로디. (84 BPM) */
    private static double[] lofi() {
        Song song = new Song(84, 8);
        int[][] chords = {{62, 65, 69, 72}, {55, 59, 62, 65}, {60, 64, 67, 71}, {57, 60, 64, 67}};
        int[][] melody = {
                {0, 0, 77, 0, 76, 0, 72, 0}, {74, 0, 0, 0, 0, 0, 71, 72},
                {76, 0, 0, 0, 79, 0, 76, 0}, {72, 0, 0, 0, 0, 0, 0, 0},
                {0, 0, 81, 0, 77, 0, 76, 74}, {77, 0, 74, 0, 0, 0, 0, 0},
                {0, 0, 83, 0, 79, 0, 76, 0}, {76, 0, 72, 0, 69, 0, 0, 0}};
        for (int bar = 0; bar < 8; bar++) {
            int[] chord = chords[bar % 4];
            for (int pitch : chord) {
                song.note(bar, 0, pitch, Wave.TRIANGLE, 0.09, 0.80);
                song.note(bar, 3, pitch, Wave.TRIANGLE, 0.06, 0.50);
            }
            song.melody(bar, melody[bar], Wave.SINE, 0.22, 0.45);
            song.note(bar, 0, chord[0] - 24, Wave.SINE, 0.40, 0.50);
            song.note(bar, 5, chord[0] - 24, Wave.SINE, 0.28, 0.25);
            song.kick(bar, 0, 0.36);
            song.kick(bar, 5, 0.24);
            song.snare(bar, 2, 0.09);
            song.snare(bar, 6, 0.09);
            for (int step = 0; step < STEPS; step++) {
                song.hat(bar, step, step % 2 == 0 ? 0.03 : 0.05);
            }
        }
        return song.wave;
    }

    /** 모험을 떠나는 행진풍. 힘찬 멜로디와 작은북. (라장조, 108 BPM) */
    private static double[] adventure() {
        Song song = new Song(108, 8);
        int[][] chords = {{62, 66, 69}, {57, 61, 64}, {59, 62, 66}, {55, 59, 62}};
        int[][] melody = {
                {74, 0, 0, 74, 78, 0, 81, 0}, {76, 0, 0, 73, 76, 0, 81, 0},
                {78, 0, 0, 78, 83, 0, 81, 78}, {79, 0, 78, 0, 74, 0, 0, 0},
                {86, 0, 0, 81, 78, 0, 81, 0}, {85, 0, 0, 81, 76, 0, 81, 0},
                {83, 0, 81, 0, 78, 0, 83, 0}, {79, 0, 81, 0, 85, 0, 0, 0}};
        for (int bar = 0; bar < 8; bar++) {
            int[] chord = chords[bar % 4];
            song.melody(bar, melody[bar], Wave.SQUARE, 0.11, 0.28);
            song.melody(bar, melody[bar], Wave.TRIANGLE, 0.18, 0.28);
            for (int pitch : chord) {
                song.pad(bar, pitch, 0.05);
            }
            for (int beat = 0; beat < 4; beat++) {
                song.note(bar, beat * 2, chord[0] - 24 + (beat % 2) * 7, Wave.TRIANGLE, 0.34, 0.18);
                song.snare(bar, beat * 2, 0.07);
            }
            song.snare(bar, 7, 0.10);
            song.kick(bar, 0, 0.34);
            song.kick(bar, 4, 0.34);
        }
        return song.wave;
    }

    /** 햇살처럼 시원하게 올라가는 BRIGHT풍 곡. (사장조, 116 BPM) */
    private static double[] sunny() {
        Song song = new Song(116, 8);
        int[][] chords = {{55, 59, 62}, {52, 55, 59}, {60, 64, 67}, {62, 66, 69}};
        int[][] melody = {
                {71, 0, 74, 79, 0, 74, 71, 74}, {76, 0, 71, 0, 67, 71, 76, 0},
                {72, 0, 76, 79, 0, 84, 79, 76}, {78, 0, 74, 0, 81, 79, 78, 0},
                {79, 0, 83, 79, 74, 0, 79, 83}, {83, 0, 79, 76, 71, 0, 76, 79},
                {84, 0, 83, 79, 76, 0, 79, 0}, {81, 79, 78, 74, 78, 0, 81, 0}};
        playBright(song, chords, melody);
        return song.wave;
    }

    /** 소풍 가듯 여유롭게 흔들리는 BRIGHT풍 곡. (바장조, 104 BPM) */
    private static double[] picnic() {
        Song song = new Song(104, 8);
        int[][] chords = {{53, 57, 60}, {58, 62, 65}, {55, 58, 62}, {60, 64, 67}};
        int[][] melody = {
                {72, 0, 0, 69, 72, 0, 77, 0}, {74, 0, 0, 70, 74, 0, 77, 0},
                {74, 0, 70, 0, 67, 70, 74, 0}, {76, 0, 72, 0, 79, 0, 76, 0},
                {77, 0, 81, 77, 72, 0, 69, 72}, {74, 0, 77, 82, 0, 77, 74, 0},
                {79, 0, 77, 74, 70, 0, 74, 0}, {72, 74, 76, 0, 79, 0, 72, 0}};
        playBright(song, chords, melody);
        return song.wave;
    }

    /** 빠르고 촘촘하게 통통 튀는 BRIGHT풍 곡. (다장조, 126 BPM) */
    private static double[] candy() {
        Song song = new Song(126, 8);
        int[][] chords = {{60, 64, 67}, {53, 57, 60}, {55, 59, 62}, {60, 64, 67}};
        int[][] melody = {
                {72, 76, 79, 76, 84, 0, 79, 0}, {77, 81, 84, 81, 77, 0, 72, 0},
                {74, 79, 83, 79, 74, 0, 71, 74}, {76, 0, 72, 76, 79, 0, 0, 0},
                {84, 83, 84, 0, 79, 0, 76, 79}, {81, 79, 81, 0, 77, 0, 72, 77},
                {79, 77, 79, 0, 74, 0, 71, 74}, {72, 0, 76, 0, 84, 0, 0, 0}};
        playBright(song, chords, melody);
        return song.wave;
    }

    /** 둥실 떠오르듯 긴 음이 많은 BRIGHT풍 곡. (라장조, 108 BPM) */
    private static double[] balloon() {
        Song song = new Song(108, 8);
        int[][] chords = {{62, 66, 69}, {59, 62, 66}, {55, 59, 62}, {57, 61, 64}};
        int[][] melody = {
                {78, 0, 0, 0, 81, 0, 78, 0}, {74, 0, 0, 0, 78, 0, 83, 0},
                {79, 0, 0, 0, 83, 0, 86, 0}, {85, 0, 81, 0, 76, 0, 0, 0},
                {86, 0, 0, 81, 78, 0, 81, 0}, {83, 0, 0, 78, 74, 0, 78, 0},
                {79, 0, 83, 0, 86, 0, 83, 79}, {81, 0, 0, 0, 85, 0, 0, 0}};
        playBright(song, chords, melody);
        return song.wave;
    }

    /** 깡충깡충 뛰어가는 BRIGHT풍 곡. (내림마장조, 120 BPM) */
    private static double[] skip() {
        Song song = new Song(120, 8);
        int[][] chords = {{51, 55, 58}, {56, 60, 63}, {58, 62, 65}, {51, 55, 58}};
        int[][] melody = {
                {75, 0, 79, 0, 82, 79, 75, 0}, {80, 0, 84, 0, 87, 84, 80, 0},
                {82, 0, 77, 0, 74, 77, 82, 0}, {79, 75, 0, 79, 82, 0, 0, 0},
                {87, 0, 82, 79, 0, 82, 87, 0}, {84, 0, 80, 75, 0, 80, 84, 0},
                {86, 0, 82, 77, 0, 82, 86, 0}, {87, 0, 82, 0, 75, 0, 0, 0}};
        playBright(song, chords, melody);
        return song.wave;
    }

    /** 곡 하나를 만드는 동안의 파형. 끝을 넘는 소리는 앞에 이어 붙여 반복할 때 끊기지 않게 한다. */
    private static final class Song {
        private final double[] wave;
        private final int step;
        private final Random random = new Random(11);

        Song(int bpm, int bars) {
            step = (int) (SAMPLE_RATE * 60 / bpm / 2);
            wave = new double[step * STEPS * bars];
        }

        void melody(int bar, int[] pitches, Wave shape, double volume, double decay) {
            for (int i = 0; i < pitches.length; i++) {
                if (pitches[i] > 0) {
                    note(bar, i, pitches[i], shape, volume, decay);
                }
            }
        }

        /** decay초 단위로 작아지는 음 하나. */
        void note(int bar, int at, int pitch, Wave shape, double volume, double decay) {
            double frequency = frequency(pitch);
            int length = (int) (decay * 4 * SAMPLE_RATE);
            for (int i = 0; i < length; i++) {
                double t = i / (double) SAMPLE_RATE;
                double envelope = Math.min(1, t / 0.006) * Math.exp(-t / decay) * Math.min(1, (length - i) / 400.0);
                add(bar, at, i, oscillate(shape, t * frequency) * volume * envelope);
            }
        }

        /** 한 마디 동안 천천히 커졌다가 작아지는 화음 재료. */
        void pad(int bar, int pitch, double volume) {
            double frequency = frequency(pitch);
            int length = step * STEPS + step;
            for (int i = 0; i < length; i++) {
                double t = i / (double) SAMPLE_RATE;
                double envelope = Math.min(1, t / 0.5) * Math.min(1, (length - i) / (double) (step * 2));
                add(bar, 0, i, Math.sin(2 * Math.PI * frequency * t) * volume * envelope);
            }
        }

        void kick(int bar, int at, double volume) {
            double phase = 0;
            for (int i = 0; i < SAMPLE_RATE * 0.18; i++) {
                double t = i / (double) SAMPLE_RATE;
                phase += 2 * Math.PI * (50 + 90 * Math.exp(-t / 0.03)) / SAMPLE_RATE;
                add(bar, at, i, Math.sin(phase) * volume * Math.min(1, t / 0.002) * Math.exp(-t / 0.05));
            }
        }

        void snare(int bar, int at, double volume) {
            noise(bar, at, volume, 0.045, false);
        }

        void hat(int bar, int at, double volume) {
            noise(bar, at, volume, 0.014, true);
        }

        private void noise(int bar, int at, double volume, double decay, boolean bright) {
            double previous = 0;
            for (int i = 0; i < SAMPLE_RATE * decay * 5; i++) {
                double t = i / (double) SAMPLE_RATE;
                double value = random.nextDouble() * 2 - 1;
                // 밝은 소리는 앞 값과의 차이만 남겨 낮은 음을 뺀다.
                double out = bright ? (value - previous) / 2 : value;
                previous = value;
                add(bar, at, i, out * volume * Math.min(1, t / 0.001) * Math.exp(-t / decay));
            }
        }

        private void add(int bar, int at, int offset, double value) {
            wave[((bar * STEPS + at) * step + offset) % wave.length] += value;
        }

        private static double frequency(int pitch) {
            return 440 * Math.pow(2, (pitch - 69) / 12.0);
        }

        private static double oscillate(Wave shape, double cycles) {
            double phase = cycles - Math.floor(cycles);
            return switch (shape) {
                case SINE -> Math.sin(2 * Math.PI * phase);
                case TRIANGLE -> 1 - 4 * Math.abs(phase - 0.5);
                case SQUARE -> phase < 0.5 ? 0.7 : -0.7;
            };
        }
    }
}
