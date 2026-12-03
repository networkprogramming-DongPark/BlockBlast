package blockmatch.client.ui;

import javax.swing.JComponent;
import javax.swing.Timer;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RadialGradientPaint;
import java.awt.Shape;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.Arrays;
import java.util.Random;

/**
 * 메인 화면의 최고 기록 판. 남색 판에 금색 테두리를 두르고, 왼쪽에 금 트로피, 오른쪽에 금빛 점수를 크게 보여 준다.
 * 점수 글자에는 주기적으로 흰 빛이 훑고 지나가고, 트로피 둘레에서 별이 반짝인다. 방금 기록을 새로 세웠으면 NEW 표시를 단다.
 * 움직임은 보이는 동안만 타이머로 다시 그린다. EDT에서만 쓴다.
 */
final class TrophyBanner extends JComponent {
    private static final int WIDTH = 440;
    private static final int HEIGHT = 104;
    private static final int ARC = 22;

    static final Color GOLD_LIGHT = new Color(0xFFF1B8);
    static final Color GOLD = new Color(0xFFD25E);
    static final Color GOLD_DEEP = new Color(0xE79A2B);
    private static final Color GOLD_DARK = new Color(0x8A5A12);

    /** 점수 숫자에 쓸 굵은 글꼴. 앞에서부터 설치된 첫 글꼴을 쓴다. */
    private static final String[] NUMBER_FONTS = {"Arial Black", "Impact", "Segoe UI Black"};
    private static final String NUMBER_FAMILY = findNumberFont();

    private final Timer timer = new Timer(33, event -> repaint());
    private final long startedAt = System.nanoTime();

    private int score = -1;
    private String owner = "";
    private boolean mine;
    private boolean fresh;

    TrophyBanner() {
        setOpaque(false);
        setPreferredSize(new Dimension(WIDTH, HEIGHT));
    }

    /**
     * 보여 줄 기록을 정한다.
     *
     * @param score 최고 점수. 기록이 없으면 음수
     * @param owner 기록을 세운 닉네임
     * @param mine 입력한 닉네임의 기록이면 true, 이 컴퓨터 전체에서 가장 높은 기록이면 false
     * @param fresh 바로 전 게임에서 새로 세운 기록이면 true
     */
    void show(int score, String owner, boolean mine, boolean fresh) {
        this.score = score;
        this.owner = owner == null ? "" : owner;
        this.mine = mine;
        this.fresh = fresh;
        repaint();
    }

    @Override
    public void addNotify() {
        super.addNotify();
        timer.start();
    }

    @Override
    public void removeNotify() {
        timer.stop();
        super.removeNotify();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        double t = (System.nanoTime() - startedAt) / 1e9;
        Graphics2D g = Theme.smooth(graphics);
        int w = getWidth();
        int h = getHeight() - 4;

        // 판: 남색 바탕, 가운데로 번지는 금빛, 금색 테두리 두 줄
        RoundRectangle2D plate = new RoundRectangle2D.Double(1, 1, w - 2, h - 2, ARC, ARC);
        g.setColor(new Color(0x1B, 0x21, 0x4A, 70));
        g.fill(new RoundRectangle2D.Double(1, 5, w - 2, h - 2, ARC, ARC));
        g.setColor(Theme.BOARD);
        g.fill(plate);
        float pulse = (float) (0.75 + 0.25 * Math.sin(t * 2.0));
        g.setPaint(new RadialGradientPaint(new Point2D.Float(h * 0.75f, h / 2f), w * 0.55f, new float[] {0f, 1f},
                new Color[] {alpha(GOLD, (int) (45 * pulse)), alpha(GOLD, 0)}));
        g.fill(plate);
        g.setStroke(new BasicStroke(2.5f));
        g.setPaint(new GradientPaint(0, 0, GOLD_LIGHT, 0, h, GOLD_DEEP));
        g.draw(plate);
        g.setStroke(new BasicStroke(1f));
        g.setColor(alpha(GOLD, 90));
        g.draw(new RoundRectangle2D.Double(6, 6, w - 12, h - 12, ARC - 6, ARC - 6));

        // 트로피
        double trophySize = h * 0.74;
        double tx = 24;
        double ty = (h - trophySize) / 2;
        paintTrophy(g, tx, ty, trophySize, t);

        double textX = tx + trophySize + 20;
        if (score < 0) {
            paintEmpty(g, textX, h);
        } else {
            paintScore(g, textX, h, t);
        }
        if (fresh && score >= 0) {
            paintNewBadge(g, w, t);
        }
        g.dispose();
    }

    /** 위쪽에 작은 제목, 아래에 금빛 점수. */
    private void paintScore(Graphics2D g, double x, int h, double t) {
        String caption = mine ? "나의 최고 기록" : "이 컴퓨터 최고 기록 · " + owner;
        g.setFont(Theme.font(Font.BOLD, 13f));
        g.setColor(GOLD_LIGHT);
        g.drawString("BEST RECORD", (float) x, h * 0.31f);
        FontMetrics small = g.getFontMetrics();
        g.setFont(Theme.font(Font.PLAIN, 12.5f));
        g.setColor(new Color(0xC9CEE6));
        g.drawString(caption, (float) x + small.stringWidth("BEST RECORD") + 10, h * 0.31f);

        String number = String.format("%,d", score);
        Font font = new Font(NUMBER_FAMILY, Font.BOLD, 1).deriveFont(42f);
        FontRenderContext frc = g.getFontRenderContext();
        GlyphVector glyphs = font.createGlyphVector(frc, number);
        Shape text = AffineTransform.getTranslateInstance(x, h * 0.83).createTransformedShape(glyphs.getOutline());
        Rectangle2D box = text.getBounds2D();

        // 빛 번짐, 금빛 채우기, 어두운 테두리
        for (int i = 4; i >= 1; i--) {
            g.setStroke(new BasicStroke(2.2f * i, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(alpha(GOLD, 22));
            g.draw(text);
        }
        g.setPaint(new GradientPaint(0, (float) box.getMinY(), GOLD_LIGHT, 0, (float) box.getMaxY(), GOLD_DEEP));
        g.fill(text);
        g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(GOLD_DARK);
        g.draw(text);
        paintShine(g, text, t);

        g.setFont(Theme.font(Font.BOLD, 18f));
        g.setColor(GOLD_LIGHT);
        g.drawString("점", (float) (box.getMaxX() + 6), (float) (h * 0.83));
    }

    private void paintEmpty(Graphics2D g, double x, int h) {
        g.setFont(Theme.font(Font.BOLD, 13f));
        g.setColor(GOLD_LIGHT);
        g.drawString("BEST RECORD", (float) x, h * 0.31f);
        g.setFont(Theme.font(Font.BOLD, 19f));
        g.setColor(Color.WHITE);
        g.drawString("아직 기록이 없어요", (float) x, h * 0.62f);
        g.setFont(Theme.font(Font.PLAIN, 13f));
        g.setColor(new Color(0xC9CEE6));
        g.drawString("게임을 끝내면 점수가 여기에 남아요", (float) x, h * 0.84f);
    }

    /** 점수 글자 위를 비스듬히 훑고 지나가는 흰 빛. 3초마다 한 번. */
    private static void paintShine(Graphics2D g, Shape text, double t) {
        double cycle = t % 3.0;
        if (cycle > 0.9) {
            return;
        }
        Rectangle2D box = text.getBounds2D();
        double band = box.getHeight() * 0.7;
        double x = box.getMinX() - band * 2 + (box.getWidth() + band * 4) * (cycle / 0.9);
        Graphics2D shine = (Graphics2D) g.create();
        shine.clip(text);
        shine.rotate(-0.35, box.getCenterX(), box.getCenterY());
        shine.setPaint(new GradientPaint((float) (x - band / 2), 0, new Color(255, 255, 255, 0),
                (float) x, 0, new Color(255, 255, 255, 220), true));
        shine.fill(new Rectangle2D.Double(x - band / 2, box.getMinY() - box.getHeight(), band, box.getHeight() * 3));
        shine.dispose();
    }

    /** 금 트로피: 컵, 양쪽 손잡이, 기둥, 받침과 컵 가운데의 별. 둘레에서 작은 별이 반짝인다. */
    private static void paintTrophy(Graphics2D graphics, double x, double y, double s, double t) {
        Graphics2D g = (Graphics2D) graphics.create();
        g.translate(x, y);

        // 손잡이
        g.setStroke(new BasicStroke((float) (s * 0.07), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(GOLD_DEEP);
        g.draw(new Ellipse2D.Double(s * 0.06, s * 0.12, s * 0.30, s * 0.30));
        g.draw(new Ellipse2D.Double(s * 0.64, s * 0.12, s * 0.30, s * 0.30));

        // 컵
        Path2D cup = new Path2D.Double();
        cup.moveTo(s * 0.20, s * 0.06);
        cup.lineTo(s * 0.80, s * 0.06);
        cup.curveTo(s * 0.80, s * 0.42, s * 0.66, s * 0.58, s * 0.50, s * 0.60);
        cup.curveTo(s * 0.34, s * 0.58, s * 0.20, s * 0.42, s * 0.20, s * 0.06);
        cup.closePath();
        g.setPaint(new GradientPaint((float) (s * 0.2), 0, GOLD_LIGHT, (float) (s * 0.8), 0, GOLD_DEEP));
        g.fill(cup);
        g.setStroke(new BasicStroke((float) Math.max(1.2, s * 0.025)));
        g.setColor(GOLD_DARK);
        g.draw(cup);
        // 컵 윗면
        g.setColor(GOLD_LIGHT);
        g.fill(new Ellipse2D.Double(s * 0.20, s * 0.02, s * 0.60, s * 0.09));
        g.setColor(GOLD_DARK);
        g.draw(new Ellipse2D.Double(s * 0.20, s * 0.02, s * 0.60, s * 0.09));

        // 기둥과 받침
        g.setPaint(new GradientPaint((float) (s * 0.4), 0, GOLD, (float) (s * 0.6), 0, GOLD_DEEP));
        g.fill(new Rectangle2D.Double(s * 0.45, s * 0.58, s * 0.10, s * 0.14));
        g.fill(new RoundRectangle2D.Double(s * 0.32, s * 0.70, s * 0.36, s * 0.09, s * 0.04, s * 0.04));
        g.setPaint(new GradientPaint(0, (float) (s * 0.79), new Color(0x6B4A2E), 0, (float) s, new Color(0x3E2A1A)));
        g.fill(new RoundRectangle2D.Double(s * 0.24, s * 0.79, s * 0.52, s * 0.17, s * 0.05, s * 0.05));
        g.setColor(GOLD);
        g.fill(new RoundRectangle2D.Double(s * 0.36, s * 0.84, s * 0.28, s * 0.06, s * 0.03, s * 0.03));

        // 컵 가운데 별
        g.setColor(new Color(255, 250, 225));
        g.fill(star(s * 0.50, s * 0.30, s * 0.11, s * 0.045, 5));

        // 반짝이는 별
        Random random = new Random(3);
        for (int i = 0; i < 4; i++) {
            double px = -s * 0.05 + random.nextDouble() * s * 1.1;
            double py = -s * 0.02 + random.nextDouble() * s * 0.6;
            double period = 1.2 + random.nextDouble();
            double wave = Math.sin((t / period + random.nextDouble()) * Math.PI * 2);
            if (wave > 0) {
                double r = s * 0.09 * wave * wave;
                g.setColor(new Color(255, 252, 230, 230));
                g.fill(star(px, py, r, r * 0.2, 4));
            }
        }
        g.dispose();
    }

    /** 오른쪽 위에 기울어진 빨간 NEW 표시. 살짝 커졌다 작아진다. */
    private static void paintNewBadge(Graphics2D graphics, int w, double t) {
        Graphics2D g = (Graphics2D) graphics.create();
        double scale = 1 + 0.06 * Math.sin(t * 5);
        g.translate(w - 44, 20);
        g.rotate(0.22);
        g.scale(scale, scale);
        RoundRectangle2D badge = new RoundRectangle2D.Double(-30, -12, 60, 24, 12, 12);
        g.setColor(new Color(0xD1495B));
        g.fill(badge);
        g.setStroke(new BasicStroke(2f));
        g.setColor(GOLD_LIGHT);
        g.draw(badge);
        g.setFont(Theme.font(Font.BOLD, 13f));
        FontMetrics m = g.getFontMetrics();
        g.setColor(Color.WHITE);
        g.drawString("NEW!", -m.stringWidth("NEW!") / 2f, m.getAscent() / 2f - 2);
        g.dispose();
    }

    private static Shape star(double cx, double cy, double outer, double inner, int points) {
        Path2D star = new Path2D.Double();
        for (int i = 0; i < points * 2; i++) {
            double angle = Math.PI / points * i - Math.PI / 2;
            double r = i % 2 == 0 ? outer : inner;
            double px = cx + Math.cos(angle) * r;
            double py = cy + Math.sin(angle) * r;
            if (i == 0) {
                star.moveTo(px, py);
            } else {
                star.lineTo(px, py);
            }
        }
        star.closePath();
        return star;
    }

    private static Color alpha(Color color, int alpha) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), Math.max(0, Math.min(255, alpha)));
    }

    private static String findNumberFont() {
        java.util.Set<String> installed = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        installed.addAll(Arrays.asList(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
        for (String family : NUMBER_FONTS) {
            if (installed.contains(family)) {
                return family;
            }
        }
        return Theme.font(Font.BOLD, 1f).getFamily();
    }
}
