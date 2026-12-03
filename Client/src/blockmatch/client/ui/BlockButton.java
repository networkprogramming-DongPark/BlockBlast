package blockmatch.client.ui;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.Shape;
import java.awt.geom.Area;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;

/**
 * 게임 블록처럼 생긴 큰 버튼. 블록 칸(Theme.paintBlockCell)과 같이 위·왼쪽 면은 밝게, 오른쪽·아래 면은 어둡게 칠하고,
 * 아래에 두께를 그려 한 덩어리로 튀어나온 블록처럼 보인다. 누르면 두께만큼 내려가 블록을 눌러 넣는 느낌을 준다.
 */
final class BlockButton extends JButton {
    /** 버튼 아래로 보이는 블록의 두께(px). */
    private static final int DEPTH = 6;
    private static final int ARC = 26;
    /** 재생 표시와 글자 사이 간격. */
    private static final int ICON_GAP = 10;

    private final Color color;

    BlockButton(String text, Color color, int width, int height) {
        super(text);
        this.color = color;
        setFont(Theme.chunkyFont(22f));
        setForeground(Theme.CREAM);
        setContentAreaFilled(false);
        setFocusPainted(false);
        setBorderPainted(false);
        setOpaque(false);
        setRolloverEnabled(true);
        setBorder(BorderFactory.createEmptyBorder());
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setPreferredSize(new Dimension(width, height + DEPTH));
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = Theme.smooth(graphics);
        int w = getWidth();
        int h = getHeight() - DEPTH;
        boolean pressed = getModel().isArmed() && getModel().isPressed();
        // 누르면 윗면이 두께만큼(조금 남기고) 내려간다.
        int top = pressed ? DEPTH - 2 : 0;

        Color base = !isEnabled() ? new Color(0x8A90AA)
                : pressed ? Theme.mix(color, Color.BLACK, 0.06)
                : getModel().isRollover() ? Theme.mix(color, Color.WHITE, 0.12) : color;

        // 아래쪽 두께: 로고처럼 진한 남보라색
        g.setColor(Theme.LOGO_OUTLINE);
        g.fill(new RoundRectangle2D.Double(0, DEPTH, w, h, ARC, ARC));

        // 윗면과 네 면의 명암
        Shape face = new RoundRectangle2D.Double(0, top, w, h, ARC, ARC);
        g.setColor(base);
        g.fill(face);
        int edge = Math.max(4, h / 9);
        Color[] shades = {Theme.mix(base, Color.WHITE, 0.42), Theme.mix(base, Color.WHITE, 0.22),
                Theme.mix(base, Color.BLACK, 0.16), Theme.mix(base, Color.BLACK, 0.28)};
        Polygon[] sides = {
                polygon(0, top, w, top, w - edge, top + edge, edge, top + edge),
                polygon(0, top, edge, top + edge, edge, top + h - edge, 0, top + h),
                polygon(w, top, w, top + h, w - edge, top + h - edge, w - edge, top + edge),
                polygon(0, top + h, edge, top + h - edge, w - edge, top + h - edge, w, top + h),
        };
        Area outline = new Area(face);
        for (int i = 0; i < sides.length; i++) {
            Area side = new Area(sides[i]);
            side.intersect(outline);
            g.setColor(shades[i]);
            g.fill(side);
        }

        // 로고의 블록처럼 위쪽에 넓은 빛 반사와 왼쪽 위의 하얀 점
        g.setPaint(new GradientPaint(0, top + edge, new Color(255, 255, 255, 110), 0, top + h / 2f, new Color(255, 255, 255, 10)));
        g.fill(new RoundRectangle2D.Double(edge + 6, top + edge, w - edge * 2 - 12, h / 2.0 - edge, ARC * 0.6, ARC * 0.6));
        g.setColor(new Color(255, 255, 255, 220));
        g.fill(new java.awt.geom.Ellipse2D.Double(edge + 10, top + edge + 3, 14, 8));

        // 테두리
        g.setStroke(new BasicStroke(3f));
        g.setColor(Theme.LOGO_OUTLINE);
        g.draw(new RoundRectangle2D.Double(1.5, top + 1.5, w - 3, h - 3, ARC, ARC));
        if (isFocusOwner()) {
            g.setColor(new Color(255, 255, 255, 200));
            g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[] {4f, 4f}, 0f));
            g.draw(new RoundRectangle2D.Double(edge + 2, top + edge + 2, w - edge * 2 - 4, h - edge * 2 - 4, ARC / 2.0, ARC / 2.0));
        }

        paintLabel(g, w, top, h);
        g.dispose();
    }

    /** 왼쪽에 재생 표시를 두고 글자를 가운데에 그린다. 글자 아래에 진한 그림자를 둬 밝은 바탕에서도 읽히게 한다. */
    private void paintLabel(Graphics2D g, int w, int top, int h) {
        g.setFont(getFont());
        FontMetrics metrics = g.getFontMetrics();
        String text = getText();
        int icon = iconSize();
        int gap = ICON_GAP;
        int x = (w - labelWidth(g)) / 2;
        int baseline = top + (h - metrics.getHeight()) / 2 + metrics.getAscent();
        int iconY = top + (h - icon) / 2;
        Path2D play = new Path2D.Double();
        play.moveTo(x, iconY);
        play.lineTo(x + icon * 0.9, iconY + icon / 2.0);
        play.lineTo(x, iconY + icon);
        play.closePath();
        // 로고 글자처럼 크림색 글자에 진한 남보라 테두리를 두르고, 아래에 같은 색 그림자를 둔다.
        Area label = new Area(g.getFont().createGlyphVector(g.getFontRenderContext(), text)
                .getOutline(x + icon + gap, baseline));
        label.add(new Area(play));
        g.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(Theme.LOGO_OUTLINE);
        g.translate(0, 2);
        g.draw(label);
        g.fill(label);
        g.translate(0, -2);
        g.draw(label);
        g.setColor(getForeground());
        g.fill(label);
    }

    /** 재생 표시와 글자를 합친 폭. */
    private int labelWidth(Graphics2D g) {
        return iconSize() + ICON_GAP + g.getFontMetrics(getFont()).stringWidth(getText());
    }

    private int iconSize() {
        return Math.round(getFont().getSize2D() * 0.72f);
    }

    private static Polygon polygon(int... xy) {
        Polygon polygon = new Polygon();
        for (int i = 0; i < xy.length; i += 2) {
            polygon.addPoint(xy[i], xy[i + 1]);
        }
        return polygon;
    }
}
