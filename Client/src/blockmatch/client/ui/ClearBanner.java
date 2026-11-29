package blockmatch.client.ui;

import javax.swing.JComponent;
import javax.swing.Timer;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.LinearGradientPaint;
import java.awt.MultipleGradientPaint.CycleMethod;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * 가운데 영역에서 터지는 점수와 줄 삭제 연출. 내가 블록을 놓았을 때만 보여 준다.
 * 줄을 지우지 못하면 점수만 가볍게 띄우고, 지우면 지운 줄 수에 따라 큰 글자, 빛줄기, 블록 조각의 세기를 키운다.
 * 한 번에 여러 줄을 지운 것(큰 글자)과 연속 삭제(COMBO 배지)는 따로 표시한다.
 *
 * 가운데 영역 위에 겹쳐 그리는 투명한 층이라 마우스를 받지 않는다. 움직임은 지난 시간만으로 계산하고,
 * 글자와 빛줄기는 한 번 그려 둔 그림을 늘리고 옮겨 쓴다. EDT에서만 쓴다.
 */
final class ClearBanner extends JComponent {
    /** 크게 나타남 → 최대 확대와 충격파 → 제 크기 → 유지 → 위로 사라짐의 경계 시각(ms). */
    private static final int APPEAR = 100;
    private static final int PEAK = 200;
    private static final int SETTLE = 350;
    private static final int LEAVE = 1200;
    private static final int END = 1800;
    /** 줄을 지우지 않은 점수는 짧게 보여 준다. */
    private static final int SMALL_END = 900;
    /** 새 연출이 시작되면 이전 것은 이 시간 안에 사라진다. */
    private static final int REPLACE_MILLIS = 120;
    /** 조각이 움직이는 거리의 단위(px). Particle은 칸 단위로 계산한다. */
    private static final int UNIT = 22;
    /** 연출 전체가 잘리지 않고 들어가는 높이(px). */
    private static final double FULL_HEIGHT = 340;

    private static final String[] WORDS = {"NICE!", "DOUBLE!", "TRIPLE!", "AMAZING!", "INCREDIBLE!"};
    /** 아래 배열은 지운 줄이 1, 2, 3, 4, 5개 이상일 때의 값이다. */
    private static final int[] WORD_WIDTH = {160, 188, 204, 216, 232};
    private static final int[] RAYS = {10, 12, 14, 18, 22};
    private static final int[] RAY_RADIUS = {105, 125, 145, 165, 185};
    private static final int[] CUBES = {5, 8, 12, 16, 22};
    private static final int[] STARS = {5, 7, 9, 12, 15};
    private static final Color[] WORD_BOTTOM = {
            new Color(0xE9A84E), new Color(0xE8994A), new Color(0xE58648), new Color(0xDF7350), new Color(0xD1606A)};
    private static final Color[] RAY_COLOR = {
            new Color(0xF2DC93), new Color(0xF0D07E), new Color(0xEEC074), new Color(0xE9AC78), new Color(0xDF969A)};

    // 외곽선과 점수 알약은 보드와 시계의 남색을, 나머지는 블록과 버튼의 색을 써서 화면과 이어지게 한다.
    private static final Color EDGE = Theme.BOARD;
    private static final Color EXTRUDE = new Color(0x8C5A45);
    private static final Font DISPLAY_FONT = displayFont();

    /** 글자, 왕관, 빛줄기, 블록 조각처럼 내용이 늘 같은 그림. 처음 한 번만 만든다. EDT에서만 쓴다. */
    private static final Map<String, Object> CACHE = new HashMap<>();

    private final Timer timer = new Timer(EffectConfig.FRAME_MILLIS, event -> tick());
    private final Random random = new Random();
    /** 시스템 시각이 바뀌어도 영향이 없는 경과 시간(ms). 시험에서는 고정한 시각으로 바꿔 그린다. */
    LongSupplier clock = () -> System.nanoTime() / 1_000_000;
    private Effect current;
    /** 새 연출에 밀려 빠르게 사라지는 이전 연출. */
    private Effect outgoing;

    ClearBanner() {
        setOpaque(false);
    }

    /** 가운데 영역의 버튼과 보드의 마우스 입력을 가로채지 않는다. */
    @Override
    public boolean contains(int x, int y) {
        return false;
    }

    /**
     * 연출을 시작한다.
     *
     * @param gained 이번 배치로 얻은 점수 (서버가 계산한 값)
     * @param lines  이번에 지운 줄 수
     * @param combo  연속으로 줄을 지운 배치 횟수
     */
    void play(int gained, int lines, int combo) {
        long now = clock.getAsLong();
        // 줄 삭제 연출을 보여 주는 중에 줄 없는 배치를 하면, 큰 연출을 끊지 않는다.
        if (lines == 0 && current != null && current.lines > 0 && now - current.start < LEAVE) {
            return;
        }
        if (current != null) {
            outgoing = current;
            outgoing.replacedAt = now;
        }
        current = new Effect(now, gained, lines, combo);
        timer.start();
        repaint();
    }

    void clear() {
        timer.stop();
        current = null;
        outgoing = null;
        repaint();
    }

    /** 첫 연출이 끊겨 보이지 않도록 글꼴과 그리기 코드를 미리 한 번 실행한다. */
    static void warmUp() {
        ClearBanner banner = new ClearBanner();
        banner.setSize(248, 380);
        BufferedImage image = new BufferedImage(248, 380, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        for (int lines = 1; lines <= WORDS.length; lines++) {
            banner.clear();
            banner.clock = () -> 0;
            banner.play(940, lines, 2);
            banner.clock = () -> SETTLE;
            banner.paintComponent(g);
        }
        g.dispose();
        banner.clear();
    }

    @Override
    public void removeNotify() {
        timer.stop();
        super.removeNotify();
    }

    private void tick() {
        long now = clock.getAsLong();
        if (outgoing != null && now - outgoing.replacedAt >= REPLACE_MILLIS) {
            outgoing = null;
        }
        if (current != null && now - current.start >= current.duration()) {
            current = null;
        }
        if (current == null && outgoing == null) {
            timer.stop();
        }
        repaint();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        long now = clock.getAsLong();
        if (outgoing != null) {
            double left = 1 - (now - outgoing.replacedAt) / (double) REPLACE_MILLIS;
            // 글자끼리 겹쳐 읽기 어려워지지 않도록 흐리게 시작해 사라진다.
            paintEffect(graphics, outgoing, outgoing.replacedAt - outgoing.start, left * 0.5);
        }
        if (current != null) {
            paintEffect(graphics, current, now - current.start, 1);
        }
    }

    private void paintEffect(Graphics graphics, Effect effect, long age, double fade) {
        if (age < 0 || age >= effect.duration() || fade <= 0) {
            return;
        }
        Graphics2D g = Theme.smooth(graphics);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        // 화면 배율(125% 등)만큼 크게 그려 두어야 흐려지지 않는다.
        double density = Math.max(1, Math.abs(g.getTransform().getScaleX()));
        effect.prepare(density);
        // 영역이 낮으면(채팅을 연 작은 창) 왕관이나 콤보가 잘리지 않도록 통째로 줄인다.
        double fit = Math.min(1, getHeight() / FULL_HEIGHT);
        g.translate(getWidth() / 2.0, getHeight() / 2.0);
        g.scale(fit, fit);
        g.translate(-getWidth() / 2.0, -getHeight() / 2.0);
        if (effect.lines == 0) {
            paintSmall(g, effect, age, fade);
        } else {
            paintClear(g, effect, age, fade);
        }
        g.dispose();
    }

    private void paintSmall(Graphics2D g, Effect effect, long age, double fade) {
        // 큰 연출과 달리 살짝만 커졌다가 자리 잡는다.
        double scale = age < 120 ? 0.8 + 0.28 * age / 120 : age < 220 ? 1.08 - 0.08 * (age - 120) / 100 : 1;
        double out = clamp((age - 550) / (double) (SMALL_END - 550));
        double alpha = Math.min(1, age / 60.0) * (1 - out) * fade;
        draw(g, effect.score, getWidth() / 2.0, getHeight() / 2.0 - 26 * out, scale, alpha);
    }

    private void paintClear(Graphics2D g, Effect effect, long age, double fade) {
        double leaving = clamp((age - LEAVE) / (double) (END - LEAVE));
        double alpha = Math.min(1, age / 60.0) * (1 - leaving * leaving) * fade;
        double rise = -46 * leaving * leaving;
        double centerX = getWidth() / 2.0;
        // 왕관부터 콤보 배지까지의 묶음을 영역의 가운데에 둔다.
        double wordY = getHeight() / 2.0 - 30 + rise;

        paintRays(g, effect, age, centerX, wordY + 22, alpha);
        paintShockwave(g, effect, age, centerX, wordY + 22, fade);
        paintCubes(g, effect, age, centerX, wordY + 22, fade);

        double scale = popScale(age);
        if (effect.crown != null) {
            double drop = age < PEAK ? -22 * (1 - age / (double) PEAK) : 0;
            draw(g, effect.crown, centerX, wordY - 62 + drop, Math.min(1.1, scale), alpha);
        }
        // 긴 단어는 최대로 커져도 영역을 넘지 않게 확대를 제한한다.
        double wordScale = Math.min(scale, (getWidth() - 2.0) / effect.word.width);
        draw(g, effect.word, centerX, wordY, wordScale, alpha);

        double scoreAge = age - 60;
        if (scoreAge > 0) {
            double scoreScale = Math.min(popScale((long) scoreAge), (getWidth() - 4.0) / effect.score.width);
            draw(g, effect.score, centerX, wordY + 66, scoreScale, alpha * Math.min(1, scoreAge / 60));
        }
        double comboAge = age - PEAK;
        if (effect.comboImage != null && comboAge > 0) {
            double comboScale = comboAge < 120 ? 1.7 - 0.7 * easeOut(comboAge / 120) : 1;
            draw(g, effect.comboImage, centerX, wordY + 118, comboScale, alpha * Math.min(1, comboAge / 80));
        }
        paintStars(g, effect, age, centerX, wordY + 22, alpha);
    }

    /** 0~100ms 빠르게 커지고, 200ms에 130%까지 간 뒤, 살짝 작아졌다가 350ms에 제 크기가 된다. */
    private static double popScale(long age) {
        if (age < APPEAR) {
            return 0.3 + 0.8 * easeOut(age / (double) APPEAR);
        }
        if (age < PEAK) {
            return 1.1 + 0.2 * easeOut((age - APPEAR) / (double) (PEAK - APPEAR));
        }
        if (age < SETTLE) {
            double p = (age - PEAK) / (double) (SETTLE - PEAK);
            return 1 + 0.3 * Math.cos(p * Math.PI * 1.5) * (1 - p);
        }
        return 1;
    }

    private void paintRays(Graphics2D g, Effect effect, long age, double x, double y, double alpha) {
        double grow = easeOut(age / (double) PEAK);
        double radius = RAY_RADIUS[effect.tier] * (0.35 + 0.65 * grow);
        // 옆 보드를 침범해 잘리지 않도록 가로는 영역 폭에 맞춰 좁힌다.
        double halfWidth = Math.min(radius, getWidth() / 2.0);
        double halfHeight = Math.min(radius, Math.max(getHeight(), FULL_HEIGHT) / 2.0 - 24);
        double settle = age < SETTLE ? 1 : Math.max(0.55, 1 - (age - SETTLE) / 900.0);
        Graphics2D part = (Graphics2D) g.create();
        part.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) clamp(alpha * settle)));
        part.translate(x, y);
        part.scale(halfWidth / radius, halfHeight / radius);
        part.rotate(age / 2600.0);
        double size = radius * 2 / effect.rays.getWidth();
        part.scale(size, size);
        part.drawImage(effect.rays, -effect.rays.getWidth() / 2, -effect.rays.getHeight() / 2, null);
        part.dispose();
    }

    private void paintShockwave(Graphics2D g, Effect effect, long age, double x, double y, double fade) {
        if (age < APPEAR || age > APPEAR + 320) {
            return;
        }
        double p = (age - APPEAR) / 320.0;
        double radius = 30 + (getWidth() / 2.0 - 34) * easeOut(p) + effect.tier * 4;
        radius = Math.min(radius, getWidth() / 2.0 - 4);
        Graphics2D part = (Graphics2D) g.create();
        part.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) clamp((1 - p) * fade)));
        part.setStroke(new BasicStroke((float) (2 + (9 + effect.tier) * (1 - p))));
        part.setColor(RAY_COLOR[effect.tier]);
        part.draw(new Ellipse2D.Double(x - radius, y - radius, radius * 2, radius * 2));
        part.setStroke(new BasicStroke((float) (1 + 3 * (1 - p))));
        part.setColor(Color.WHITE);
        part.draw(new Ellipse2D.Double(x - radius, y - radius, radius * 2, radius * 2));
        part.dispose();
    }

    private void paintCubes(Graphics2D g, Effect effect, long age, double x, double y, double fade) {
        for (Particle cube : effect.cubes) {
            long alive = age - (cube.birth() - effect.start);
            if (alive < 0 || alive >= cube.life()) {
                continue;
            }
            double progress = alive / (double) cube.life();
            double seconds = alive / 1000.0;
            double px = cube.xAt(seconds) * UNIT;
            double py = cube.yAt(seconds) * UNIT;
            // 영역의 옆 끝에 닿기 전에 흐려진다.
            double edge = clamp((getWidth() / 2.0 - Math.abs(px) - 4) / 16);
            double alpha = clamp((1 - progress * progress * progress) * edge * fade);
            BufferedImage image = effect.cubeImages.get((int) Math.abs(cube.size() * 997) % effect.cubeImages.size());
            Graphics2D part = (Graphics2D) g.create();
            part.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) alpha));
            part.translate(x + px, y + py);
            part.rotate(cube.angle() + cube.spin() * seconds);
            double scale = cube.size() / image.getWidth() * (1 - 0.35 * progress);
            part.scale(scale, scale);
            part.drawImage(image, -image.getWidth() / 2, -image.getHeight() / 2, null);
            part.dispose();
        }
    }

    private void paintStars(Graphics2D g, Effect effect, long age, double x, double y, double alpha) {
        for (Star star : effect.stars) {
            double life = (age - star.delay) / 620.0;
            if (life <= 0 || life >= 1) {
                continue;
            }
            double distance = star.distance * (0.45 + 0.55 * easeOut(life));
            double px = Math.cos(star.angle) * distance * Math.min(1, (getWidth() / 2.0 - 10) / star.distance);
            double py = Math.sin(star.angle) * distance;
            double size = star.size * Math.sin(life * Math.PI);
            Graphics2D part = (Graphics2D) g.create();
            part.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) clamp(alpha)));
            part.translate(x + px, y + py);
            part.rotate(life * 1.6);
            Shape shape = sparkle(size);
            part.setColor(new Color(0xD9A653));
            part.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            part.draw(shape);
            part.setColor(star.white ? Color.WHITE : new Color(0xF6DC7C));
            part.fill(shape);
            part.dispose();
        }
    }

    /** 배율을 곱해 그려 둔 그림을 (x, y)가 가운데가 되도록 그린다. */
    private static void draw(Graphics2D g, Sprite sprite, double x, double y, double scale, double alpha) {
        Graphics2D part = (Graphics2D) g.create();
        part.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) clamp(alpha)));
        AffineTransform place = AffineTransform.getTranslateInstance(x, y);
        place.scale(scale / sprite.density, scale / sprite.density);
        place.translate(-sprite.image.getWidth() / 2.0, -sprite.image.getHeight() / 2.0);
        part.drawImage(sprite.image, place, null);
        part.dispose();
    }

    /** 미리 그려 둔 그림. width는 배율을 곱하기 전의 폭(px). */
    private record Sprite(BufferedImage image, double density, double width) {
    }

    private record Star(double angle, double distance, double size, int delay, boolean white) {
    }

    private final class Effect {
        final long start;
        final int gained;
        final int lines;
        final int combo;
        final int tier;
        long replacedAt;
        double density;
        Sprite word;
        Sprite score;
        Sprite comboImage;
        Sprite crown;
        BufferedImage rays;
        final List<Particle> cubes = new ArrayList<>();
        final List<BufferedImage> cubeImages = new ArrayList<>();
        final List<Star> stars = new ArrayList<>();

        Effect(long start, int gained, int lines, int combo) {
            this.start = start;
            this.gained = gained;
            this.lines = lines;
            this.combo = combo;
            tier = Math.max(0, Math.min(WORDS.length - 1, lines - 1));
            if (lines > 0) {
                scatter();
            }
        }

        int duration() {
            return lines == 0 ? SMALL_END : END;
        }

        private void scatter() {
            for (int i = 0; i < CUBES[tier]; i++) {
                double direction = Math.PI * 2 * (i + random.nextDouble() * 0.7) / CUBES[tier];
                double speed = 13 + random.nextDouble() * (9 + tier * 3);
                cubes.add(new Particle(start + APPEAR, 800 + random.nextInt(600),
                        Math.cos(direction) * 1.6, Math.sin(direction) * 1.4,
                        Math.cos(direction) * speed, Math.sin(direction) * speed * 1.25 - 5,
                        random.nextDouble() * 6, random.nextDouble() * 8 - 4,
                        9 + random.nextDouble() * (7 + tier * 1.5),
                        Theme.blockColor(1 + random.nextInt(6)), null));
            }
            for (int i = 0; i < STARS[tier]; i++) {
                stars.add(new Star(random.nextDouble() * Math.PI * 2, 70 + random.nextDouble() * (45 + tier * 14),
                        6 + random.nextDouble() * 6, APPEAR + random.nextInt(700), i % 3 == 0));
            }
        }

        void prepare(double newDensity) {
            if (score != null && density == newDensity) {
                return;
            }
            density = newDensity;
            String points = String.format("+%,d", gained);
            if (lines == 0) {
                score = pill(points, 22, Theme.EMPTY_CELL, Theme.BOARD, Color.WHITE, 92, true, density);
                return;
            }
            word = cached("word" + tier + "@" + density, () -> lettering(WORDS[tier], 52, WORD_WIDTH[tier],
                    new Color(0xFFF6C4), WORD_BOTTOM[tier], newDensity, -0.09));
            score = pill(points, 38, Theme.EMPTY_CELL, Theme.BOARD, Color.WHITE, 168, true, density);
            comboImage = combo >= 2
                    ? pill("COMBO ×" + combo, 18, new Color(0x93A6F5), new Color(0x5E75DD), Color.WHITE, 128, true,
                            density)
                    : null;
            crown = tier >= 2 ? cached("crown@" + density, () -> crownSprite(newDensity)) : null;
            rays = cached("rays" + tier, () -> rayImage(RAYS[tier], RAY_COLOR[tier]));
            cubeImages.clear();
            for (int colorId = 1; colorId <= 6; colorId++) {
                int id = colorId;
                cubeImages.add(cached("cube" + id, () -> cubeImage(id)));
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T cached(String key, Supplier<T> maker) {
        return (T) CACHE.computeIfAbsent(key, ignored -> maker.get());
    }

    private static BufferedImage cubeImage(int colorId) {
        BufferedImage image = new BufferedImage(40, 40, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        Theme.paintBlockCell(g, 0, 0, 40, Theme.blockColor(colorId));
        g.dispose();
        return image;
    }

    /**
     * 두꺼운 입체 글자. 아래부터 그림자, 옆면, 진한 외곽선, 흰 테두리, 그라데이션 면, 윗부분의 광택 순으로 겹친다.
     *
     * @param width 0보다 크면 글자의 폭을 이 값에 맞춘다.
     * @param tilt  기울이는 각도(라디안)
     */
    private static Sprite lettering(String text, float size, double width, Color top, Color bottom, double density,
            double tilt) {
        Shape glyphs = outline(text, size);
        Rectangle2D bounds = glyphs.getBounds2D();
        double edge = size * 0.22;
        double fit = width > 0 ? (width - edge - 8) / bounds.getWidth() : 1;
        AffineTransform transform = AffineTransform.getRotateInstance(tilt);
        transform.scale(fit, Math.min(1.15, Math.max(0.8, fit)));
        transform.shear(-0.10, 0);
        transform.translate(-bounds.getCenterX(), -bounds.getCenterY());
        Shape shape = transform.createTransformedShape(glyphs);
        Rectangle2D box = shape.getBounds2D();

        double pad = edge + 6;
        int w = (int) Math.ceil(box.getWidth() + pad * 2);
        int h = (int) Math.ceil(box.getHeight() + pad * 2 + 8);
        BufferedImage image = new BufferedImage((int) Math.ceil(w * density), (int) Math.ceil(h * density),
                BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = Theme.smooth(image.getGraphics());
        g.scale(density, density);
        g.translate(pad - box.getX(), pad - box.getY());

        BasicStroke thick = new BasicStroke((float) edge, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
        Graphics2D shadow = (Graphics2D) g.create();
        shadow.translate(0, size * 0.17);
        shadow.setColor(new Color(0x13, 0x1A, 0x45, 55));
        shadow.setStroke(thick);
        shadow.draw(shape);
        shadow.fill(shape);
        shadow.dispose();

        int depth = Math.max(3, Math.round(size * 0.11f));
        for (int i = depth; i >= 0; i--) {
            Graphics2D layer = (Graphics2D) g.create();
            layer.translate(0, i);
            layer.setColor(EDGE);
            layer.setStroke(thick);
            layer.draw(shape);
            layer.fill(shape);
            layer.dispose();
        }
        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke((float) (edge * 0.42), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(shape);
        for (int i = depth - 1; i > 0; i--) {
            Graphics2D layer = (Graphics2D) g.create();
            layer.translate(0, i);
            layer.setColor(EXTRUDE);
            layer.fill(shape);
            layer.dispose();
        }
        g.setPaint(new LinearGradientPaint(
                new Point2D.Double(0, box.getY()), new Point2D.Double(0, box.getMaxY()),
                new float[] {0f, 0.48f, 0.52f, 1f},
                new Color[] {top, new Color(0xF3D372), new Color(0xEDBF5C), bottom}, CycleMethod.NO_CYCLE));
        g.fill(shape);
        // 윗부분에 비친 흰빛.
        Graphics2D gloss = (Graphics2D) g.create();
        gloss.clip(shape);
        gloss.setColor(new Color(255, 255, 255, 120));
        gloss.fill(new Ellipse2D.Double(box.getX() - box.getWidth() * 0.2, box.getY() - box.getHeight() * 0.55,
                box.getWidth() * 1.4, box.getHeight() * 0.9));
        gloss.dispose();
        g.dispose();
        return new Sprite(image, density, w);
    }

    /**
     * 화면의 카드처럼 아래에 옅은 그림자가 있는 알약.
     *
     * @param outlined 진한 색 알약 위의 흰 글자면 true. 흰 알약이면 false로 해 테두리를 옅게 두른다.
     */
    private static Sprite pill(String text, float size, Color top, Color bottom, Color letters, int minWidth,
            boolean outlined, double density) {
        Shape glyphs = outline(text, size);
        Rectangle2D bounds = glyphs.getBounds2D();
        int w = (int) Math.ceil(Math.max(minWidth, bounds.getWidth() + size) + 10);
        int body = (int) Math.ceil(size * 1.45);
        int h = body + 14;
        BufferedImage image = new BufferedImage((int) Math.ceil(w * density), (int) Math.ceil(h * density),
                BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = Theme.smooth(image.getGraphics());
        g.scale(density, density);
        RoundRectangle2D shape = new RoundRectangle2D.Double(5, 4, w - 10, body, body, body);
        g.setColor(outlined ? new Color(0x13, 0x1A, 0x45, 45) : Theme.CARD_SHADOW);
        g.fill(new RoundRectangle2D.Double(5, 9, w - 10, body, body, body));
        g.setPaint(new LinearGradientPaint(0, 4, 0, 4 + body, new float[] {0f, 1f}, new Color[] {top, bottom}));
        g.fill(shape);
        g.setColor(outlined ? new Color(255, 255, 255, 200) : Theme.CARD_BORDER);
        g.setStroke(new BasicStroke(outlined ? 2f : 1.4f));
        g.draw(shape);

        Shape placed = AffineTransform.getTranslateInstance(w / 2.0 - bounds.getCenterX(),
                4 + body / 2.0 - bounds.getCenterY()).createTransformedShape(glyphs);
        if (outlined) {
            g.setColor(new Color(0x13, 0x1A, 0x45, 110));
            g.fill(AffineTransform.getTranslateInstance(0, size * 0.06).createTransformedShape(placed));
        }
        g.setColor(letters);
        g.fill(placed);
        g.dispose();
        return new Sprite(image, density, w);
    }

    private static Sprite crownSprite(double density) {
        int w = 76;
        int h = 56;
        BufferedImage image = new BufferedImage((int) Math.ceil(w * density), (int) Math.ceil(h * density),
                BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = Theme.smooth(image.getGraphics());
        g.scale(density, density);
        Path2D crown = new Path2D.Double();
        crown.moveTo(12, 46);
        crown.lineTo(7, 16);
        crown.lineTo(26, 28);
        crown.lineTo(38, 7);
        crown.lineTo(50, 28);
        crown.lineTo(69, 16);
        crown.lineTo(64, 46);
        crown.closePath();
        g.setColor(EDGE);
        g.setStroke(new BasicStroke(7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(crown);
        g.setPaint(new LinearGradientPaint(0, 7, 0, 46, new float[] {0f, 1f},
                new Color[] {new Color(0xFFF1B0), new Color(0xE9A84E)}));
        g.fill(crown);
        g.setColor(new Color(0xF3D372));
        for (double[] tip : new double[][] {{7, 15}, {38, 7}, {69, 15}}) {
            g.fill(new Ellipse2D.Double(tip[0] - 5, tip[1] - 5, 10, 10));
        }
        g.setColor(Theme.blockColor(6));
        g.fill(new Ellipse2D.Double(33, 31, 10, 10));
        g.setColor(new Color(255, 255, 255, 170));
        g.fill(new Ellipse2D.Double(35, 32.5, 3.5, 3.5));
        g.dispose();
        return new Sprite(image, density, w);
    }

    /** 가운데가 밝고 바깥으로 흐려지는 방사형 빛줄기. */
    private static BufferedImage rayImage(int count, Color color) {
        int size = 380;
        float half = size / 2f;
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = Theme.smooth(image.getGraphics());
        Color clear = new Color(color.getRed(), color.getGreen(), color.getBlue(), 0);
        g.setPaint(new RadialGradientPaint(half, half, half, new float[] {0f, 0.45f, 1f},
                new Color[] {new Color(color.getRed(), color.getGreen(), color.getBlue(), 170),
                        new Color(color.getRed(), color.getGreen(), color.getBlue(), 100), clear}));
        for (int i = 0; i < count; i++) {
            double angle = Math.PI * 2 * i / count;
            double spread = Math.PI / count * (i % 2 == 0 ? 0.62 : 0.34);
            Path2D ray = new Path2D.Double();
            ray.moveTo(half, half);
            ray.lineTo(half + Math.cos(angle - spread) * half, half + Math.sin(angle - spread) * half);
            ray.lineTo(half + Math.cos(angle + spread) * half, half + Math.sin(angle + spread) * half);
            ray.closePath();
            g.fill(ray);
        }
        g.setPaint(new RadialGradientPaint(half, half, half * 0.6f, new float[] {0f, 0.4f, 1f},
                new Color[] {new Color(255, 255, 255, 240), new Color(255, 240, 196, 150), clear}));
        g.fill(new Ellipse2D.Double(0, 0, size, size));
        g.dispose();
        return image;
    }

    private static Shape sparkle(double size) {
        Path2D path = new Path2D.Double();
        path.moveTo(0, -size);
        path.quadTo(size * 0.16, -size * 0.16, size, 0);
        path.quadTo(size * 0.16, size * 0.16, 0, size);
        path.quadTo(-size * 0.16, size * 0.16, -size, 0);
        path.quadTo(-size * 0.16, -size * 0.16, 0, -size);
        path.closePath();
        return path;
    }

    private static Shape outline(String text, float size) {
        BufferedImage probe = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = Theme.smooth(probe.getGraphics());
        // 굵은 영문 글꼴에 없는 글자(한글)가 있으면 화면 글꼴을 쓴다.
        Font font = DISPLAY_FONT.canDisplayUpTo(text) < 0 ? DISPLAY_FONT.deriveFont(size)
                : Theme.font(Font.BOLD, size);
        Shape shape = font.createGlyphVector(g.getFontRenderContext(), text).getOutline();
        g.dispose();
        return shape;
    }

    private static Font displayFont() {
        List<String> installed = Arrays.asList(
                GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames());
        return installed.contains("Arial Black") ? new Font("Arial Black", Font.PLAIN, 1) : Theme.font(Font.BOLD, 1);
    }

    private static double easeOut(double p) {
        double rest = 1 - clamp(p);
        return 1 - rest * rest * rest;
    }

    private static double clamp(double value) {
        return Math.max(0, Math.min(1, value));
    }
}
