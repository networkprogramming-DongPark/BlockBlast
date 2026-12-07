package blockmatch.client.ui;

import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.Timer;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;

/**
 * 보드 위쪽의 플레이어 정보. 왼쪽부터 아바타, 닉네임, 점수를 표시한다.
 * 이모티콘이나 말(showSpeech)은 점수 오른쪽에 말풍선으로 잠시 보여 준다. 말이 길면 줄여서(…) 쓴다. 자리가 좁으면 닉네임을 줄여서(…) 표시한다.
 */
final class PlayerInfoPanel extends JComponent {
    private static final int AVATAR = 42;
    private static final int BUBBLE = 42;
    private static final int GAP = 10;
    private static final int EMOTICON_MILLIS = 6000;

    private final JLabel name = new JLabel();
    /** 점수 글자 아래에 보이는 두께(px). */
    private static final int DEPTH = 2;

    /** 트레이와 버튼처럼 아래에 두께가 있는 점수. 같은 글자를 진한 색으로 조금 아래에 먼저 그린다. */
    private final JLabel score = new JLabel() {
        @Override
        public Dimension getPreferredSize() {
            Dimension size = super.getPreferredSize();
            return new Dimension(size.width, size.height + DEPTH * 2);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = Theme.smooth(graphics);
            g.setFont(getFont());
            FontMetrics metrics = g.getFontMetrics();
            int y = (getHeight() - metrics.getHeight()) / 2 + metrics.getAscent();
            g.setColor(Theme.mix(getForeground(), Theme.BOARD, 0.45));
            for (int depth = DEPTH; depth > 0; depth--) {
                g.drawString(getText(), 0, y + depth);
            }
            g.setColor(getForeground());
            g.drawString(getText(), 0, y);
            g.dispose();
        }
    };
    private final Color avatarColor;
    private final Timer hideEmoticon = new Timer(EMOTICON_MILLIS, event -> setEmoticon(null));
    private String initial = "";
    private Emoticon emoticon;
    private String speech;

    PlayerInfoPanel(String nickname, boolean mine, Color avatarColor) {
        this.avatarColor = avatarColor;
        setPreferredSize(new Dimension(420, 52));
        name.setFont(Theme.font(Font.BOLD, 15f));
        name.setForeground(Theme.TEXT);
        score.setFont(Theme.chunkyFont(27f));
        score.setForeground(avatarColor);
        add(name);
        add(score);
        hideEmoticon.setRepeats(false);
        setNickname(nickname, mine);
        setScore(0);
    }

    void setNickname(String nickname, boolean mine) {
        name.setText(mine ? nickname + " · 나" : nickname);
        name.setToolTipText(nickname);
        initial = nickname.isEmpty() ? "" : nickname.substring(0, nickname.offsetByCodePoints(0, 1));
        revalidate();
        repaint();
    }

    void setScore(int points) {
        score.setText(String.format("%,d점", points));
        revalidate();
        repaint();
    }

    /** 이모티콘을 잠시 보여 준다. */
    void showEmoticon(Emoticon sent) {
        setEmoticon(sent);
        hideEmoticon.restart();
    }

    /** 받은 말을 잠시 보여 준다. */
    void showSpeech(String text) {
        emoticon = null;
        speech = text;
        repaint();
        hideEmoticon.restart();
    }

    /** 말 말풍선을 지운다. 이모티콘은 그대로 둔다. */
    void clearSpeech() {
        speech = null;
        repaint();
    }

    /** 말풍선을 바꾼다. null이면 지운다. */
    private void setEmoticon(Emoticon emoticon) {
        speech = null;
        this.emoticon = emoticon;
        repaint();
    }

    @Override
    public void doLayout() {
        int height = getHeight();
        Dimension scoreSize = score.getPreferredSize();
        int left = AVATAR + GAP;
        int room = getWidth() - left - GAP - scoreSize.width - GAP - BUBBLE;
        int nameWidth = Math.max(0, Math.min(name.getPreferredSize().width, room));
        name.setBounds(left, 0, nameWidth, height);
        score.setBounds(left + nameWidth + GAP, 0, scoreSize.width, height);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = Theme.smooth(graphics);
        int top = (getHeight() - AVATAR) / 2;
        g.setColor(Color.WHITE);
        g.fill(new Ellipse2D.Double(0, top, AVATAR, AVATAR));
        g.setColor(avatarColor);
        g.fill(new Ellipse2D.Double(2, top + 2, AVATAR - 4, AVATAR - 4));
        g.setColor(Color.WHITE);
        g.setFont(Theme.font(Font.BOLD, 18f));
        FontMetrics metrics = g.getFontMetrics();
        g.drawString(initial, (AVATAR - metrics.stringWidth(initial)) / 2f,
                top + (AVATAR - metrics.getHeight()) / 2f + metrics.getAscent());

        if (emoticon != null) {
            g.translate(score.getX() + score.getWidth() + GAP, (getHeight() - BUBBLE) / 2);
            Theme.paintCard(g, BUBBLE, BUBBLE, 18, Theme.CARD, null);
            emoticon.icon(26).paintIcon(this, g, (BUBBLE - 26) / 2, (BUBBLE - 3 - 26) / 2);
        } else if (speech != null) {
            paintSpeech(g);
        }
        g.dispose();
    }

    private void paintSpeech(Graphics2D g) {
        int left = score.getX() + score.getWidth() + GAP + 6;
        int room = getWidth() - left - 16;
        g.setFont(Theme.font(Font.BOLD, 12f));
        FontMetrics metrics = g.getFontMetrics();
        String text = speech;
        if (metrics.stringWidth(text) > room) {
            int end = text.length();
            while (end > 0 && metrics.stringWidth(text.substring(0, end) + "…") > room) {
                end--;
            }
            // 이모지의 반쪽만 남지 않게 한다.
            if (end > 0 && Character.isHighSurrogate(text.charAt(end - 1))) {
                end--;
            }
            text = text.substring(0, end) + "…";
        }
        int width = metrics.stringWidth(text) + 16;
        int height = 36;
        g.translate(left, (getHeight() - height) / 2);
        Theme.paintCard(g, width, height, 18, Theme.CARD, Theme.RAISED_BORDER);
        // 말한 사람 쪽(왼쪽)을 가리키는 꼬리
        g.setColor(Theme.CARD);
        g.fillPolygon(new int[] {2, -6, 2}, new int[] {10, 16, 22}, 3);
        g.setColor(Theme.TEXT);
        g.drawString(text, 8, (height - 3 - metrics.getHeight()) / 2 + metrics.getAscent());
    }
}
