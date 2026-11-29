package blockmatch.client.ui;

import java.util.Random;

/**
 * 블록을 놓을 때와 줄이 지워질 때의 효과음 후보. PLACE_STYLE과 CLEAR_STYLE에서 따로 고를 수 있다.
 * CLASSIC은 SoundManager에 있는 처음 효과음이다. CHIP부터 CRYSTAL까지는 배경음악과 부딪치지 않도록
 * 가단조 5음계(라, 도, 레, 미, 솔)의 음만 쓴다. BREAK_로 시작하는 것은 블록이 부서지는 소리로,
 * 음 높이가 거의 느껴지지 않는 잡음 조각을 여러 개 겹쳐 만든다. CHIP_으로 시작하는 것은 CHIP의 변형으로,
 * 지운 줄이 1줄, 2줄, 3줄 이상일 때 점점 화려해진다.
 */
final class EffectSounds {
    enum Style { CLASSIC, CHIP, MARIMBA, BUBBLE, CRYSTAL, BREAK_STONE, BREAK_WOOD, BREAK_GLASS, BREAK_CHIP,
            CHIP_COIN, CHIP_JUMP, CHIP_BLAST, CHIP_POWER }

    /** 블록을 놓을 때 쓸 효과음. */
    static final Style PLACE_STYLE = Style.CHIP_BLAST;
    /** 줄이 지워질 때(한 줄, 여러 줄) 쓸 효과음. */
    static final Style CLEAR_STYLE = Style.CHIP_BLAST;

    private static final double RATE = 44_100;
    /** 놓기와 줄 삭제 효과음의 크기. 1이면 만든 그대로, 작을수록 작게 들린다. */
    static final double VOLUME = 0.6;
    private static final double A4 = 440, C5 = 523.25, D5 = 587.33, E5 = 659.25, G5 = 783.99;
    private static final double A5 = 880, C6 = 1046.5, D6 = 1174.66, E6 = 1318.51, G6 = 1567.98, A6 = 1760;

    private enum Wave { SINE, SQUARE }

    private EffectSounds() {
    }

    /** 블록을 놓는 소리. CLASSIC은 여기서 만들지 않는다. */
    static double[] place(Style style) {
        if (isChipVariant(style)) {
            return chipPlace(style);
        }
        double[] wave = new double[(int) (RATE * 0.25)];
        switch (style) {
            // 8비트 "삑": 짧게 한 옥타브 뛰어오른다.
            case CHIP -> {
                tone(wave, 0, A4, A4, 0.22, 0.020, Wave.SQUARE);
                tone(wave, 0.030, A5, A5, 0.20, 0.028, Wave.SQUARE);
            }
            // 나무 실로폰 "똑".
            case MARIMBA -> {
                tone(wave, 0, A4, A4, 0.45, 0.060, Wave.SINE);
                tone(wave, 0, A4 * 4, A4 * 4, 0.12, 0.012, Wave.SINE);
            }
            // 물방울 "뽁": 음이 빠르게 올라간다.
            case BUBBLE -> tone(wave, 0, E6, A4, 0.45, 0.030, Wave.SINE);
            // 유리 "팅".
            case CRYSTAL -> {
                tone(wave, 0, E6, E6, 0.22, 0.070, Wave.SINE);
                tone(wave, 0, E6 * 2.76, E6 * 2.76, 0.07, 0.030, Wave.SINE);
            }
            case BREAK_STONE, BREAK_WOOD, BREAK_GLASS, BREAK_CHIP -> {
                tone(wave, 0, 260, 110, 0.45, 0.030, Wave.SINE);
                grain(wave, new Random(3), 0, 900, 1.2, 0.30, 0.008);
            }
            case CLASSIC -> throw new IllegalArgumentException("CLASSIC은 SoundManager가 만든다");
        }
        return wave;
    }

    /** 한 줄 이상 지워지는 소리. */
    static double[] burst(Style style) {
        if (isChipVariant(style)) {
            return chipClear(style);
        }
        double[] wave = new double[(int) (RATE * 0.55)];
        switch (style) {
            case BREAK_STONE, BREAK_WOOD, BREAK_GLASS, BREAK_CHIP -> shatter(wave, style, false);
            case CHIP -> {
                run(wave, 0, 0.045, 0.19, 0.050, Wave.SQUARE, A4, C5, E5, A5, C6, E6);
                noise(wave, 0.20, 0.030);
            }
            case MARIMBA -> {
                double[] notes = {A4, C5, E5, A5};
                for (int i = 0; i < notes.length; i++) {
                    tone(wave, i * 0.055, notes[i], notes[i], 0.34, 0.100, Wave.SINE);
                    tone(wave, i * 0.055, notes[i] * 4, notes[i] * 4, 0.08, 0.015, Wave.SINE);
                }
            }
            case BUBBLE -> {
                double[] notes = {A4, D5, E5, G5, A5, D6};
                for (int i = 0; i < notes.length; i++) {
                    tone(wave, i * 0.048, notes[i] * 2, notes[i], 0.30, 0.028, Wave.SINE);
                }
            }
            case CRYSTAL -> {
                noise(wave, 0.18, 0.040);
                double[] notes = {A5, E6, A6, C6, G6};
                for (int i = 0; i < notes.length; i++) {
                    tone(wave, i * 0.035, notes[i], notes[i], 0.17, 0.130, Wave.SINE);
                }
            }
            case CLASSIC -> throw new IllegalArgumentException("CLASSIC은 SoundManager가 만든다");
            default -> throw new IllegalStateException("CHIP 변형은 위에서 처리한다: " + style);
        }
        return style.name().startsWith("BREAK_") ? level(wave, 0.70) : wave;
    }

    /** 여러 줄을 한 번에 지웠을 때 위에 더하는 소리. */
    static double[] multi(Style style, int lines) {
        if (isChipVariant(style)) {
            return chipMore(style, lines);
        }
        double[] wave = new double[(int) (RATE * 0.75)];
        switch (style) {
            case BREAK_STONE, BREAK_WOOD, BREAK_GLASS, BREAK_CHIP -> shatter(wave, style, true);
            case CHIP -> {
                run(wave, 0, 0.060, 0.17, 0.070, Wave.SQUARE, A5, C6, E6);
                tone(wave, 0.180, A6, A6, 0.17, 0.180, Wave.SQUARE);
            }
            case MARIMBA -> run(wave, 0, 0.080, 0.30, 0.180, Wave.SINE, C5, E5, A5, C6, E6);
            case BUBBLE -> run(wave, 0, 0.065, 0.28, 0.090, Wave.SINE, A5, C6, D6, E6, G6, A6);
            case CRYSTAL -> {
                run(wave, 0, 0.070, 0.16, 0.200, Wave.SINE, A5, C6, E6, A6);
                tone(wave, 0.280, E6 * 2, E6 * 2, 0.07, 0.200, Wave.SINE);
            }
            case CLASSIC -> throw new IllegalArgumentException("CLASSIC은 SoundManager가 만든다");
            default -> throw new IllegalStateException("CHIP 변형은 위에서 처리한다: " + style);
        }
        return style.name().startsWith("BREAK_") ? level(wave, 0.50) : wave;
    }

    private static boolean isChipVariant(Style style) {
        return style.name().startsWith("CHIP_");
    }

    private static double[] chipPlace(Style style) {
        double[] wave = new double[(int) (RATE * 0.25)];
        switch (style) {
            // 동전 "띠링".
            case CHIP_COIN -> {
                tone(wave, 0, E6, E6, 0.16, 0.014, Wave.SQUARE);
                tone(wave, 0.028, A6, A6, 0.16, 0.050, Wave.SQUARE);
            }
            // 점프 "뾱": 아래에서 위로 미끄러진다.
            case CHIP_JUMP -> tone(wave, 0, A4 / 2, A5, 0.22, 0.045, Wave.SQUARE);
            // 묵직한 "툭": 낮은 네모파와 아주 짧은 잡음.
            case CHIP_BLAST -> {
                tone(wave, 0, A4, A4 / 4, 0.26, 0.032, Wave.SQUARE);
                noise(wave, 0.18, 0.008);
            }
            // 세 음이 빠르게 "또로롱".
            case CHIP_POWER -> run(wave, 0, 0.022, 0.16, 0.022, Wave.SQUARE, A4, E5, A5);
            default -> throw new IllegalArgumentException("CHIP 변형이 아님: " + style);
        }
        return wave;
    }

    /** 한 줄이 지워지는 기본 소리. 두 줄 이상이면 chipMore가 위에 더해진다. */
    private static double[] chipClear(Style style) {
        double[] wave = new double[(int) (RATE * 0.55)];
        switch (style) {
            case CHIP_COIN -> {
                run(wave, 0, 0.060, 0.17, 0.050, Wave.SQUARE, A5, E6);
                tone(wave, 0.120, A6, A6, 0.17, 0.130, Wave.SQUARE);
            }
            case CHIP_JUMP -> {
                tone(wave, 0, A4 / 2, A5, 0.20, 0.060, Wave.SQUARE);
                tone(wave, 0.090, A4, E6, 0.20, 0.080, Wave.SQUARE);
            }
            // 퍼석 터진 뒤 음이 올라간다.
            case CHIP_BLAST -> {
                noise(wave, 0.45, 0.055);
                tone(wave, 0, A4, A4 / 4, 0.26, 0.070, Wave.SQUARE);
                run(wave, 0.070, 0.040, 0.14, 0.045, Wave.SQUARE, A4, C5, E5, A5);
            }
            case CHIP_POWER -> run(wave, 0, 0.030, 0.17, 0.032, Wave.SQUARE, A4, C5, E5, C5, E5, A5, E5, A5, C6);
            default -> throw new IllegalArgumentException("CHIP 변형이 아님: " + style);
        }
        return wave;
    }

    /** 2줄, 3줄 이상일 때 한 줄 소리에 이어 붙는 소리. */
    private static double[] chipMore(Style style, int lines) {
        double[] wave = new double[(int) (RATE * 0.95)];
        boolean triple = lines >= 3;
        switch (style) {
            case CHIP_COIN -> {
                run(wave, 0.130, 0.065, 0.14, 0.060, Wave.SQUARE, C6, E6);
                tone(wave, 0.260, A6, A6, 0.15, 0.120, Wave.SQUARE);
                if (triple) {
                    run(wave, 0.340, 0.055, 0.13, 0.060, Wave.SQUARE, C6, E6, A6, C6 * 2);
                    tone(wave, 0.560, E6 * 2, E6 * 2, 0.12, 0.180, Wave.SQUARE);
                }
            }
            case CHIP_JUMP -> {
                tone(wave, 0.200, A5, A6, 0.18, 0.100, Wave.SQUARE);
                if (triple) {
                    tone(wave, 0.320, E5, E6 * 2, 0.17, 0.120, Wave.SQUARE);
                    tone(wave, 0.460, A5, A6 * 2, 0.14, 0.180, Wave.SQUARE);
                }
            }
            case CHIP_BLAST -> {
                // 한 번 더 터진다.
                double[] boom = new double[wave.length - (int) (RATE * 0.17)];
                noise(boom, 0.40, 0.070);
                tone(boom, 0, E5 / 2, E5 / 8, 0.24, 0.090, Wave.SQUARE);
                mix(wave, boom, 0.17);
                run(wave, 0.260, 0.050, 0.13, 0.060, Wave.SQUARE, C6, E6, A6);
                if (triple) {
                    double[] last = new double[wave.length - (int) (RATE * 0.44)];
                    noise(last, 0.35, 0.100);
                    mix(wave, last, 0.44);
                    run(wave, 0.460, 0.055, 0.13, 0.090, Wave.SQUARE, E6, A6, C6 * 2, E6 * 2);
                }
            }
            case CHIP_POWER -> {
                run(wave, 0.270, 0.030, 0.14, 0.032, Wave.SQUARE, C5, E5, A5, E5, A5, C6, A5, C6, E6);
                if (triple) {
                    run(wave, 0.540, 0.028, 0.13, 0.032, Wave.SQUARE, A5, C6, E6, A6, E6, A6);
                    tone(wave, 0.710, A6, A6, 0.15, 0.150, Wave.SQUARE);
                }
            }
            default -> throw new IllegalArgumentException("CHIP 변형이 아님: " + style);
        }
        return wave;
    }

    /** source를 at초부터 겹쳐 더한다. */
    private static void mix(double[] wave, double[] source, double at) {
        int first = (int) (at * RATE);
        for (int i = 0; i < source.length && first + i < wave.length; i++) {
            wave[first + i] += source[i];
        }
    }

    /**
     * 부서지는 소리: 처음에 "쩍" 갈라지고, 이어서 조각들이 흩어져 떨어진다.
     *
     * @param big 여러 줄을 지웠을 때 위에 더하는 소리면 true. 조금 늦게 두 번째로 크게 무너진다.
     */
    private static void shatter(double[] wave, Style style, boolean big) {
        Random random = new Random(big ? 23 : 5);
        double start = big ? 0.07 : 0;
        switch (style) {
            // 돌·벽돌 "콰직": 낮고 묵직한 울림과 거친 부스러기.
            case BREAK_STONE -> {
                tone(wave, start, 150, 45, 0.55, 0.080, Wave.SINE);
                grain(wave, random, start, 1400, 0.7, 0.90, 0.030);
                debris(wave, random, start + 0.015, 0.28, big ? 55 : 40, 300, 2200, 1.5, 0.45, 0.012);
            }
            // 나무 블록 "와지끈": 딱딱 끊어지는 소리가 잇따른다.
            case BREAK_WOOD -> {
                for (int i = 0; i < 4; i++) {
                    grain(wave, random, start + i * 0.022, 700 + random.nextDouble() * 900, 5, 0.90, 0.016);
                }
                tone(wave, start, 210, 90, 0.35, 0.045, Wave.SINE);
                debris(wave, random, start + 0.08, 0.22, big ? 24 : 16, 500, 2500, 7, 0.40, 0.014);
            }
            // 유리 "와장창": 날카로운 파편이 길게 쏟아진다.
            case BREAK_GLASS -> {
                grain(wave, random, start, 5000, 0.8, 0.80, 0.025);
                debris(wave, random, start + 0.01, 0.34, big ? 60 : 42, 2500, 8000, 14, 0.30, 0.018);
                tone(wave, start, 180, 80, 0.20, 0.040, Wave.SINE);
            }
            // 8비트 게임기 "퍼석": 거칠게 계단진 잡음이 낮아지며 부서진다.
            case BREAK_CHIP -> {
                int first = (int) (start * RATE);
                double held = 0;
                int left = 0;
                for (int i = first; i < wave.length; i++) {
                    double t = (i - first) / RATE;
                    if (left-- <= 0) {
                        held = random.nextBoolean() ? 0.6 : -0.6;
                        left = 4 + (int) (t * 150);
                    }
                    // 앞부분은 잘게 끊어 여러 조각으로 부서지는 느낌을 준다.
                    double gate = t < 0.16 && (int) (t / 0.022) % 2 == 1 ? 0.25 : 1;
                    wave[i] += held * gate * Math.exp(-t / 0.095);
                }
                tone(wave, start, 220, 55, 0.35, 0.070, Wave.SQUARE);
            }
            default -> throw new IllegalArgumentException("부서지는 소리가 아님: " + style);
        }
    }

    /** from초부터 span초 사이에 높이와 크기가 제각각인 조각 소리를 count개 흩뿌린다. 뒤로 갈수록 작아진다. */
    private static void debris(double[] wave, Random random, double from, double span, int count,
            double low, double high, double sharpness, double volume, double decay) {
        for (int i = 0; i < count; i++) {
            double late = random.nextDouble() * random.nextDouble();
            double pitch = low + random.nextDouble() * (high - low);
            grain(wave, random, from + late * span, pitch, sharpness,
                    volume * (1 - late * 0.7) * (0.4 + 0.6 * random.nextDouble()), decay);
        }
    }

    /** center Hz 근처만 남긴 짧은 잡음 하나. sharpness가 클수록 음 높이가 또렷하다. */
    private static void grain(double[] wave, Random random, double at, double center, double sharpness,
            double volume, double decay) {
        int first = (int) (at * RATE);
        int length = (int) (decay * 6 * RATE);
        // 2차 대역 통과 필터.
        double omega = 2 * Math.PI * center / RATE;
        double alpha = Math.sin(omega) / (2 * sharpness);
        double b0 = alpha / (1 + alpha);
        double a1 = -2 * Math.cos(omega) / (1 + alpha);
        double a2 = (1 - alpha) / (1 + alpha);
        double gain = Math.sqrt(sharpness);
        double x1 = 0, x2 = 0, y1 = 0, y2 = 0;
        for (int i = 0; i < length && first + i < wave.length; i++) {
            double t = i / RATE;
            double x = random.nextDouble() * 2 - 1;
            double y = b0 * (x - x2) - a1 * y1 - a2 * y2;
            x2 = x1;
            x1 = x;
            y2 = y1;
            y1 = y;
            wave[first + i] += y * gain * volume * Math.min(1, t / 0.0007) * Math.exp(-t / decay);
        }
    }

    /** 가장 큰 진폭이 peak가 되도록 맞춘다. */
    private static double[] level(double[] wave, double peak) {
        double max = 0;
        for (double value : wave) {
            max = Math.max(max, Math.abs(value));
        }
        for (int i = 0; i < wave.length; i++) {
            wave[i] *= peak / max;
        }
        return wave;
    }

    /** notes를 gap초 간격으로 차례로 울린다. */
    private static void run(double[] wave, double at, double gap, double volume, double decay, Wave shape,
            double... notes) {
        for (int i = 0; i < notes.length; i++) {
            tone(wave, at + i * gap, notes[i], notes[i], volume, decay, shape);
        }
    }

    /** at초부터 높이가 from에서 to로 바뀌며 decay초 단위로 작아지는 음을 더한다. */
    private static void tone(double[] wave, double at, double from, double to, double volume, double decay,
            Wave shape) {
        int first = (int) (at * RATE);
        double phase = 0;
        for (int i = first; i < wave.length; i++) {
            double t = (i - first) / RATE;
            double frequency = to + (from - to) * Math.exp(-t / decay);
            phase += 2 * Math.PI * frequency / RATE;
            double value = Math.sin(phase);
            if (shape == Wave.SQUARE) {
                value = value >= 0 ? 0.7 : -0.7;
            }
            wave[i] += value * volume * Math.min(1, t / 0.002) * Math.exp(-t / decay);
        }
    }

    /** 부서지는 느낌의 짧은 잡음. */
    private static void noise(double[] wave, double volume, double decay) {
        Random random = new Random(7);
        double previous = 0;
        for (int i = 0; i < wave.length; i++) {
            double t = i / RATE;
            double value = random.nextDouble() * 2 - 1;
            wave[i] += (value - previous) / 2 * volume * Math.min(1, t / 0.001) * Math.exp(-t / decay);
            previous = value;
        }
    }
}
