package blockmatch.client.ui;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.RoundRectangle2D;

/**
 * 두 보드 사이의 가운데 영역. 위에서부터 움직이는 게임 로고(GameTitleLogo, 메인 화면보다 작게), "VS"와 남은 시간, 안내 문구나 점수 연출(ClearBanner), 버튼을 놓는다.
 * 남은 시간은 START를 받은 시점부터 이 창에서 센다. 실제 종료는 서버의 GAMEOVER로 판단한다.
 */
final class MatchStatusPanel extends JPanel {
    private static final int WIDTH = 220;
    /** 위쪽 게임 로고의 폭. 로고는 가로:세로가 2:1이다. 메인 화면보다 작게 넣는다. */
    private static final int LOGO_WIDTH = 210;
    private static final int NOTICE_MILLIS = 4000;
    /** 남은 시간이 이 이하면(초) 시계를 번쩍인다. 빨간색은 배경음악이 바뀌는 HURRY_SECONDS부터다. */
    private static final int FLASH_SECONDS = 10;
    /** 번쩍일 때 한 색을 유지하는 시간(ms). */
    private static final int FLASH_MILLIS = 250;
    private static final Color FLASH_COLOR = new Color(0xFFD3D9);

    private final TimePill time = new TimePill();
    private final JLabel headline = label(Font.BOLD, 26f, Theme.ACCENT);
    /** 점수와 줄 삭제 연출. PlayArea가 이 패널의 가운데 위에 겹쳐 놓는다. */
    private final ClearBanner banner = new ClearBanner();
    private final JPanel middle;
    private final JLabel hint = label(Font.PLAIN, 13f, Theme.MUTED);
    /** 화면의 남은 시간을 고친다. 정확히 1초마다 불린다는 보장이 없으므로 끝나는 시각과 비교해 계산한다. */
    private final Timer ticker = new Timer(50, event -> updateTime());
    private final Timer clearEvent = new Timer(NOTICE_MILLIS, event -> showEvent(" ", " "));
    private long endMillis;
    private boolean finished;

    MatchStatusPanel(JComponent... buttons) {
        super(new BorderLayout());
        setOpaque(false);
        setPreferredSize(new Dimension(WIDTH, 0));
        setMinimumSize(new Dimension(WIDTH, 0));
        clearEvent.setRepeats(false);

        JPanel top = column();
        // 글자 제목 대신 메인 화면과 같은 움직이는 로고를 작게 넣는다. (보이는 동안만 움직이고, 누르면 등장 효과가 다시 나온다)
        GameTitleLogo logo = new GameTitleLogo();
        Dimension logoSize = new Dimension(LOGO_WIDTH, LOGO_WIDTH / 2);
        logo.setPreferredSize(logoSize);
        logo.setMinimumSize(logoSize);
        logo.setMaximumSize(logoSize);
        logo.setAlignmentX(CENTER_ALIGNMENT);
        JLabel versus = label(Font.BOLD, 17f, Theme.MUTED);
        versus.setText("VS");
        top.add(logo);
        top.add(Box.createVerticalStrut(6));
        top.add(versus);
        top.add(Box.createVerticalStrut(10));
        top.add(time);

        middle = column();
        middle.add(Box.createVerticalGlue());
        middle.add(headline);
        middle.add(Box.createVerticalStrut(6));
        middle.add(hint);
        middle.add(Box.createVerticalGlue());

        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.CENTER, 4, 0));
        bottom.setOpaque(false);
        for (JComponent button : buttons) {
            bottom.add(button);
        }

        add(top, BorderLayout.NORTH);
        add(middle, BorderLayout.CENTER);
        add(bottom, BorderLayout.SOUTH);
        showEvent(" ", "상대를 기다리는 중이에요");
    }

    void startCountdown(int seconds) {
        endMillis = System.currentTimeMillis() + seconds * 1000L;
        finished = false;
        banner.clear();
        showEvent(" ", " ");
        updateTime();
        ticker.start();
    }

    /** 방금 놓은 블록의 점수와 줄 삭제 연출을 보여 준다. */
    void showGain(int gained, int lines, int combo) {
        if (finished) {
            return;
        }
        // 안내 문구가 연출 뒤에 비쳐 보이지 않게 지운다.
        clearEvent.stop();
        showEvent(" ", " ");
        banner.play(gained, lines, combo);
    }

    ClearBanner banner() {
        return banner;
    }

    /** 연출을 그릴 수 있는 영역(시계와 버튼 사이). 이 패널 좌표이며, 부르기 전에 doLayout이 되어 있어야 한다. */
    Rectangle effectArea() {
        return middle.getBounds();
    }

    /** 안내 문구를 잠시 보여 준다. */
    void showNotice(String text) {
        if (finished) {
            return;
        }
        showEvent(" ", text);
        clearEvent.restart();
    }

    /**
     * 결과를 표시하고 시간을 멈춘다. win이 null이면 무승부.
     * 이 창의 시계는 START를 받은 뒤부터 세므로 서버보다 조금 늦다. 시간 종료로 끝났으면 00:00으로 맞춘다.
     */
    void showResult(String text, Boolean win, boolean timeUp) {
        ticker.stop();
        clearEvent.stop();
        finished = true;
        time.setFlash(false);
        banner.clear();
        if (timeUp) {
            time.setText("00:00");
        }
        showEvent(text, " ");
        headline.setForeground(win == null ? Theme.MUTED : win ? Theme.GREEN : Theme.RED);
    }

    /** 창이 닫히면 타이머가 남아 돌지 않게 멈춘다. */
    @Override
    public void removeNotify() {
        ticker.stop();
        clearEvent.stop();
        super.removeNotify();
    }

    private void showEvent(String title, String text) {
        headline.setForeground(Theme.ACCENT);
        headline.setText(title);
        // 긴 안내 문구는 가운데 영역의 폭에 맞춰 여러 줄로 나눈다.
        hint.setText(text.isBlank() ? " "
                : "<html><div style='text-align:center'>" + text.replace("&", "&amp;").replace("<", "&lt;") + "</div></html>");
    }

    private void updateTime() {
        long remaining = Math.max(0, endMillis - System.currentTimeMillis());
        int seconds = (int) ((remaining + 999) / 1000);
        time.setText(String.format("%02d:%02d", seconds / 60, seconds % 60));
        time.setHurry(seconds <= BackgroundMusic.HURRY_SECONDS);
        // 남은 시간에 맞춰 켜고 끄므로 초가 바뀌는 순간에 함께 번쩍인다.
        time.setFlash(remaining > 0 && seconds <= FLASH_SECONDS && (remaining - 1) / FLASH_MILLIS % 2 == 1);
        if (remaining == 0) {
            ticker.stop(); // 서버가 GAMEOVER를 보낼 때까지 00:00으로 둔다.
        }
    }

    private static JPanel column() {
        JPanel panel = new JPanel();
        panel.setOpaque(false);
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        return panel;
    }

    private static JLabel label(int style, float size, Color color) {
        JLabel label = new JLabel(" ", SwingConstants.CENTER);
        label.setFont(Theme.font(style, size));
        label.setForeground(color);
        label.setAlignmentX(CENTER_ALIGNMENT);
        return label;
    }

    /** 남은 시간을 표시하는 알약 모양 배지. */
    private static final class TimePill extends JLabel {
        private boolean hurry;
        /** 번쩍이는 동안 밝은 색을 보여 주는 순간이면 true. */
        private boolean flash;

        TimePill() {
            super("--:--", SwingConstants.CENTER);
            setFont(Theme.font(Font.BOLD, 24f));
            setForeground(Color.WHITE);
            setAlignmentX(CENTER_ALIGNMENT);
            Dimension size = new Dimension(136, 56);
            setPreferredSize(size);
            setMaximumSize(size);
        }

        void setHurry(boolean hurry) {
            this.hurry = hurry;
            repaint();
        }

        void setFlash(boolean flash) {
            if (this.flash == flash) {
                return;
            }
            this.flash = flash;
            setForeground(flash ? Theme.RED : Color.WHITE);
            repaint();
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = Theme.smooth(graphics);
            // 번쩍일 때는 테두리 없이 배지 전체의 색이 바뀐다.
            g.setColor(flash ? FLASH_COLOR : hurry ? Theme.RED : Theme.BOARD);
            // 화면 배율이 125%처럼 소수일 때 끝이 잘리지 않도록 1px 안쪽에 그린다.
            int arc = getHeight() - 2;
            g.fill(new RoundRectangle2D.Double(1, 1, getWidth() - 2, arc, arc, arc));
            g.dispose();
            super.paintComponent(graphics);
        }
    }
}
