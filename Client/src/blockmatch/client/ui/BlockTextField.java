package blockmatch.client.ui;

import javax.swing.BorderFactory;
import javax.swing.JTextField;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.FocusEvent;
import java.awt.event.FocusListener;
import java.awt.geom.RoundRectangle2D;

/**
 * 보드의 빈 칸처럼 생긴 입력 칸. 남색 보드 위에 움푹 파인 칸으로 보이도록 위쪽에 그림자를 넣고,
 * 입력 중이면 파란 블록 색 테두리를 두른다. 비어 있고 입력 중이 아닐 때는 칸 안에 안내 글자(placeholder)를 흐리게 보여 준다.
 */
final class BlockTextField extends JTextField {
    private static final int ARC = 18;
    private static final Color FOCUS = new Color(0x8399EF);
    private static final Color PLACEHOLDER = new Color(0x8A92B6);

    private String placeholder = "";

    BlockTextField(int columns) {
        super(columns);
        setOpaque(false);
        setFont(Theme.font(Font.BOLD, 16f));
        setForeground(Theme.CREAM);
        setCaretColor(Color.WHITE);
        setSelectionColor(new Color(0x5B6CC2));
        setSelectedTextColor(Color.WHITE);
        setBorder(BorderFactory.createEmptyBorder(11, 14, 11, 14));
        addFocusListener(new FocusListener() {
            @Override
            public void focusGained(FocusEvent event) {
                repaint();
            }

            @Override
            public void focusLost(FocusEvent event) {
                repaint();
            }
        });
    }

    /** 칸이 비어 있고 입력 중이 아닐 때 칸 안에 보여 줄 안내 글자. */
    void setPlaceholder(String text) {
        placeholder = text;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = Theme.smooth(graphics);
        int w = getWidth();
        int h = getHeight();
        RoundRectangle2D cell = new RoundRectangle2D.Double(1, 1, w - 2, h - 2, ARC, ARC);
        g.setColor(new Color(0x1E2248));
        g.fill(cell);
        // 위쪽 안쪽 그림자: 칸이 보드 안으로 들어가 보이게 한다.
        g.clip(cell);
        g.setPaint(new GradientPaint(0, 1, new Color(0, 0, 0, 90), 0, 9, new Color(0, 0, 0, 0)));
        g.fillRect(0, 0, w, 10);
        g.setClip(null);
        boolean focused = isFocusOwner();
        g.setStroke(new BasicStroke(focused ? 3f : 2f));
        g.setColor(focused ? FOCUS : new Color(0x535A8E));
        g.draw(cell);
        g.dispose();
        super.paintComponent(graphics);
        if (getText().isEmpty() && !isFocusOwner() && !placeholder.isEmpty()) {
            Graphics2D p = Theme.smooth(graphics);
            p.setFont(Theme.font(Font.PLAIN, 14f));
            FontMetrics metrics = p.getFontMetrics();
            p.setColor(PLACEHOLDER);
            // 글자 정렬을 따른다: 가운데 정렬이면 가운데, 아니면 왼쪽 여백에서 시작한다.
            int px = getHorizontalAlignment() == CENTER ? (w - metrics.stringWidth(placeholder)) / 2 : getInsets().left;
            p.drawString(placeholder, px,
                    (h - metrics.getHeight()) / 2 + metrics.getAscent());
            p.dispose();
        }
    }
}
