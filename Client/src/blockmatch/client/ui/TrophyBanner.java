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
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;

/**
 * 메인 화면의 최고 기록 한 줄. 작은 금 트로피 오른쪽에 "최고 기록 1,250점"을 금색으로 가운데 정렬해 보여 준다.
 * 트로피 옆의 작은 별이 반짝이고, 방금 기록을 새로 세웠으면 끝에 NEW 표시를 단다.
 * 반짝임은 보이는 동안만 타이머로 다시 그린다. EDT에서만 쓴다.
 */
final class TrophyBanner extends JComponent {
    private static final int HEIGHT = 30;
    private static final int TROPHY = 20;
    private static final int GAP = 8;

    private static final Color GOLD_LIGHT = new Color(0xFFF1B8);
    private static final Color GOLD = new Color(0xF3C86A);
    private static final Color GOLD_DEEP = new Color(0xE79A2B);
    private static final Color GOLD_DARK = new Color(0x8A5A12);
    private static final Color SOFT = new Color(0xB3B9D1);

    private final Timer timer = new Timer(50, event -> repaint());
    private final long startedAt = System.nanoTime();

    private int score = -1;
    private String owner = "";
    private boolean mine;
    private boolean fresh;

    TrophyBanner() {
        setOpaque(false);
        setPreferredSize(new Dimension(300, HEIGHT));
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
        Font label = Theme.font(Font.BOLD, 15f);
        Font number = Theme.font(Font.BOLD, 17f);
        Font small = Theme.font(Font.PLAIN, 13f);
        FontMetrics lm = g.getFontMetrics(label);
        FontMetrics nm = g.getFontMetrics(number);
        FontMetrics sm = g.getFontMetrics(small);

        // 한 줄에 들어갈 조각들의 폭을 먼저 재서 가운데에 놓는다.
        String head = score < 0 ? "아직 최고 기록이 없어요" : "최고 기록";
        String value = score < 0 ? "" : String.format("%,d점", score);
        String tail = score < 0 || mine ? "" : "· " + owner;
        int width = TROPHY + GAP + lm.stringWidth(head);
        if (!value.isEmpty()) {
            width += 8 + nm.stringWidth(value);
        }
        if (!tail.isEmpty()) {
            width += 8 + sm.stringWidth(tail);
        }
        boolean badge = fresh && score >= 0;
        if (badge) {
            width += 8 + 40;
        }
        int x = (getWidth() - width) / 2;
        int baseline = (getHeight() + lm.getAscent() - lm.getDescent()) / 2;

        paintTrophy(g, x, (getHeight() - TROPHY) / 2.0, TROPHY, t);
        x += TROPHY + GAP;
        g.setFont(label);
        g.setColor(score < 0 ? SOFT : GOLD);
        g.drawString(head, x, baseline);
        x += lm.stringWidth(head);
        if (!value.isEmpty()) {
            x += 8;
            g.setFont(number);
            g.setColor(GOLD);
            g.drawString(value, x, baseline);
            x += nm.stringWidth(value);
        }
        if (!tail.isEmpty()) {
            x += 8;
            g.setFont(small);
            g.setColor(SOFT);
            g.drawString(tail, x, baseline);
            x += sm.stringWidth(tail);
        }
        if (badge) {
            paintNewBadge(g, x + 8, getHeight() / 2.0);
        }
        g.dispose();
    }

    /** 작은 금 트로피: 컵, 손잡이, 기둥, 받침. 오른쪽 위에서 작은 별이 반짝인다. */
    private static void paintTrophy(Graphics2D graphics, double x, double y, double s, double t) {
        Graphics2D g = (Graphics2D) graphics.create();
        g.translate(x, y);
        g.setStroke(new BasicStroke((float) (s * 0.09), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(GOLD_DEEP);
        g.draw(new Ellipse2D.Double(s * 0.04, s * 0.12, s * 0.30, s * 0.30));
        g.draw(new Ellipse2D.Double(s * 0.66, s * 0.12, s * 0.30, s * 0.30));
        Path2D cup = new Path2D.Double();
        cup.moveTo(s * 0.18, s * 0.06);
        cup.lineTo(s * 0.82, s * 0.06);
        cup.curveTo(s * 0.82, s * 0.44, s * 0.66, s * 0.60, s * 0.50, s * 0.62);
        cup.curveTo(s * 0.34, s * 0.60, s * 0.18, s * 0.44, s * 0.18, s * 0.06);
        cup.closePath();
        g.setPaint(new GradientPaint((float) (s * 0.18), 0, GOLD_LIGHT, (float) (s * 0.82), 0, GOLD_DEEP));
        g.fill(cup);
        g.setPaint(new GradientPaint(0, (float) (s * 0.6), GOLD, 0, (float) s, GOLD_DEEP));
        g.fill(new Rectangle2D.Double(s * 0.44, s * 0.60, s * 0.12, s * 0.16));
        g.fill(new RoundRectangle2D.Double(s * 0.26, s * 0.76, s * 0.48, s * 0.18, s * 0.08, s * 0.08));
        g.setStroke(new BasicStroke(1f));
        g.setColor(GOLD_DARK);
        g.draw(cup);

        double wave = Math.sin(t * 2.6);
        if (wave > 0) {
            double r = s * 0.2 * wave;
            g.setColor(new Color(255, 250, 225, 230));
            g.fill(star(s * 0.98, s * 0.02, r, r * 0.22));
        }
        g.dispose();
    }

    /** 끝에 붙는 작은 빨간 NEW 표시. */
    private static void paintNewBadge(Graphics2D graphics, double x, double centerY) {
        Graphics2D g = (Graphics2D) graphics.create();
        RoundRectangle2D badge = new RoundRectangle2D.Double(x, centerY - 9, 40, 18, 18, 18);
        g.setColor(new Color(0xE0566A));
        g.fill(badge);
        g.setFont(Theme.font(Font.BOLD, 11f));
        FontMetrics m = g.getFontMetrics();
        g.setColor(Color.WHITE);
        g.drawString("NEW", (float) (x + (40 - m.stringWidth("NEW")) / 2.0), (float) (centerY + m.getAscent() / 2.0 - 2));
        g.dispose();
    }

    private static Shape star(double cx, double cy, double outer, double inner) {
        Path2D star = new Path2D.Double();
        for (int i = 0; i < 8; i++) {
            double angle = Math.PI / 4 * i - Math.PI / 2;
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
}
