package blockmatch.client.ui;

import javax.swing.JComponent;
import javax.swing.Timer;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.font.GlyphVector;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Rectangle2D;

/**
 * 게임 시작 전에 게임 화면 위에 3, 2, 1, START!를 크게 보여 준다. 숫자가 바뀔 때마다 소리가 난다.
 * 색은 보드의 블록 색과 판 색을 그대로 쓴다. 글자는 보드 색 외곽선, 위·왼쪽의 밝은 테두리, 아래·오른쪽의 어두운 면으로 보드 블록처럼 얕은 입체감을 낸다.
 * 숫자가 바뀌면 작은 블록 조각이 글자 둘레로 짧게 흩어진다.
 * 마우스는 받지 않으므로 아래의 버튼은 그대로 눌린다. 움직임은 시작한 뒤 지난 시간으로만 계산한다.
 */
final class CountdownOverlay extends JComponent {
    /** START! 글자를 보여 주는 시간(ms). */
    private static final int GO_MILLIS = 700;
    private static final Color DIM = Theme.BOARD;
    /** 3, 2, 1의 글자색. */
    private static final Color[] NUMBER_COLORS = {Theme.blockColor(4), Theme.blockColor(5), Theme.blockColor(6)};
    private static final Color GO_COLOR = Theme.blockColor(1);
    /** 글자 밖으로 보이는 남색 외곽선 두께의 두 배(px). */
    private static final float OUTLINE = 14f;
    /** 위·왼쪽 밝은 테두리와 아래·오른쪽 어두운 면의 두께(px). */
    private static final double LIGHT_EDGE = 4;
    private static final double SHADE_EDGE = 7;
    /** 점수 막대와 겹치지 않도록 화면 가운데보다 이만큼 아래에 그린다. */
    private static final int DROP = 44;
    /** 블록 조각이 흩어졌다가 사라질 때까지의 시간(초). */
    private static final double PIECE_SECONDS = 0.6;
    private static final Color PIECE_PURPLE = Theme.blockColor(3);
    /** 조각마다 글자 가운데에서 본 도착 위치 x, y와 크기(px). 왼쪽 위에 두 개, 오른쪽 아래에 두 개. */
    private static final int[][] PIECES = {{-68, -68, 10}, {-86, -44, 12}, {80, 66, 11}, {66, 90, 9}};

    private final Timer timer = new Timer(16, event -> tick());
    private long startMillis;
    private int seconds;
    /** 마지막으로 소리를 낸 숫자. START!는 0. */
    private int announced;
    private Runnable onGo;

    CountdownOverlay() {
        setOpaque(false);
        setVisible(false);
    }

    /** seconds부터 세고, START!가 나타나는 순간 onGo를 한 번 부른다. */
    void start(int seconds, Runnable onGo) {
        this.seconds = seconds;
        this.onGo = onGo;
        startMillis = System.currentTimeMillis();
        announced = -1;
        setVisible(true);
        timer.start();
        tick();
    }

    /** 세던 것을 멈추고 숨긴다. onGo는 부르지 않는다. */
    void cancel() {
        timer.stop();
        onGo = null;
        setVisible(false);
    }

    @Override
    public boolean contains(int x, int y) {
        return false;
    }

    @Override
    public void removeNotify() {
        timer.stop();
        super.removeNotify();
    }

    private void tick() {
        long elapsed = System.currentTimeMillis() - startMillis;
        int number = (int) Math.max(0, seconds - elapsed / 1000);
        if (number != announced) {
            announced = number;
            SoundManager.play(number > 0 ? SoundManager.Sound.COUNT : SoundManager.Sound.GO, 0f, 0);
            if (number == 0 && onGo != null) {
                Runnable action = onGo;
                onGo = null;
                action.run();
            }
        }
        if (elapsed >= seconds * 1000L + GO_MILLIS) {
            cancel();
            return;
        }
        repaint();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        long elapsed = System.currentTimeMillis() - startMillis;
        boolean go = elapsed >= seconds * 1000L;
        // 지금 글자가 나타난 뒤 지난 시간(초)
        double t = (go ? elapsed - seconds * 1000L : elapsed % 1000) / 1000.0;
        double fade = go ? Math.max(0, 1 - t * 1000 / GO_MILLIS) : 1;

        Graphics2D g = Theme.smooth(graphics);
        g.setColor(new Color(DIM.getRed(), DIM.getGreen(), DIM.getBlue(), (int) (70 * fade)));
        g.fillRect(0, 0, getWidth(), getHeight());

        int number = (int) Math.max(1, seconds - elapsed / 1000);
        String text = go ? "START!" : String.valueOf(number);
        Color color = go ? GO_COLOR : NUMBER_COLORS[Math.floorMod(number - 1, NUMBER_COLORS.length)];
        if (!go) {
            paintPieces(g, color, t);
        }
        // 크게 나타나 0.2초 동안 제 크기로 줄어든다.
        double scale = 1 + 0.6 * Math.pow(Math.max(0, 1 - t / 0.2), 2);
        GlyphVector glyphs = Theme.chunkyFont(go ? 96f : 160f).createGlyphVector(g.getFontRenderContext(), text);
        Shape shape = glyphs.getOutline();
        Rectangle2D bounds = shape.getBounds2D();
        AffineTransform place = AffineTransform.getTranslateInstance(getWidth() / 2.0, getHeight() / 2.0 + DROP);
        place.scale(scale, scale);
        place.translate(-bounds.getCenterX(), -bounds.getCenterY());

        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) (go ? Math.min(1, fade * 2) : 1)));
        paintLetters(g, place.createTransformedShape(shape), color);
        g.dispose();
    }

    /** 남색 외곽선 위에 글자를 채우고, 가장자리에 밝은 면과 어두운 면을 덧칠한다. */
    private static void paintLetters(Graphics2D g, Shape letters, Color color) {
        g.setStroke(new BasicStroke(OUTLINE, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(Theme.BOARD);
        g.draw(letters);
        g.setColor(color);
        g.fill(letters);
        g.setColor(Theme.mix(color, Color.BLACK, 0.20));
        g.fill(edge(letters, -SHADE_EDGE));
        g.setColor(Theme.mix(color, Color.WHITE, 0.40));
        g.fill(edge(letters, LIGHT_EDGE));
    }

    /**
     * 글자에서, 글자를 offset만큼 대각선으로 민 모양을 뺀 띠. 양수면 위·왼쪽, 음수면 아래·오른쪽 가장자리가 남는다.
     */
    private static Area edge(Shape letters, double offset) {
        Area edge = new Area(letters);
        edge.subtract(new Area(AffineTransform.getTranslateInstance(offset, offset).createTransformedShape(letters)));
        return edge;
    }

    /**
     * 숫자가 나타나는 순간 글자 둘레로 튀어 나갔다가 사라지는 작은 블록 조각. 위치와 투명도는 t로만 정한다.
     *
     * @param t 지금 숫자가 나타난 뒤 지난 시간(초)
     */
    private void paintPieces(Graphics2D graphics, Color color, double t) {
        if (t >= PIECE_SECONDS) {
            return;
        }
        double progress = t / PIECE_SECONDS;
        // 처음에는 빠르게 나가다가 느려진다. 절반이 지난 뒤부터 흐려진다.
        double spread = 0.55 + 0.45 * (1 - Math.pow(1 - progress, 3));
        float alpha = (float) (0.85 * Math.min(1, (1 - progress) * 2));
        Graphics2D g = (Graphics2D) graphics.create();
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
        for (int i = 0; i < PIECES.length; i++) {
            int size = PIECES[i][2];
            int x = (int) Math.round(getWidth() / 2.0 + PIECES[i][0] * spread - size / 2.0);
            int y = (int) Math.round(getHeight() / 2.0 + DROP + PIECES[i][1] * spread - size / 2.0);
            g.setColor(i % 2 == 0 ? color : PIECE_PURPLE);
            g.fillRect(x, y, size, size);
        }
        g.dispose();
    }
}
