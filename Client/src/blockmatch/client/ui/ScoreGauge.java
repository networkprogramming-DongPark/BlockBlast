package blockmatch.client.ui;

import javax.swing.JComponent;
import javax.swing.Timer;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.util.Random;

/**
 * 두 점수가 밀고 당기는 대결 막대. 남은 시간 아래에 점수 차를 쓰고(각자의 점수는 보드 위에 있으므로 쓰지 않는다),
 * 아래 막대는 왼쪽을 나(파랑), 오른쪽을 상대(빨강)로 두 점수의 비율만큼 채운다. 두 색이 만나는 곳에는 불꽃 모양 표시를 둔다.
 *
 * 점수가 오르면 경계가 튕기듯 밀려 가고, 막대가 흔들리며, 오른 쪽 색의 테두리가 번쩍이고, 경계에서 블록 파편이 상대 쪽으로 튄다.
 * 누군가 500점을 넘은 뒤로는, 앞선 사람이 바뀌면 "역전!", 점수 차가 작으면 "접전!"을 두근거리듯 보여 준다. 점수를 받기 전에는 아무것도 그리지 않는다.
 * 움직임은 점수가 오른 뒤 지난 시간으로만 계산하고, 움직일 것이 없으면 타이머를 멈춘다.
 */
final class ScoreGauge extends JComponent {
    /** 보드의 파랑, 빨강 블록과 같은 색. */
    private static final Color MINE = Theme.blockColor(1);
    private static final Color THEIRS = Theme.blockColor(6);
    private static final Color SPARK = Theme.blockColor(5);
    /** 남색 점수판 위에 놓이므로 막대 홈은 더 어둡게, 동점 글자는 밝게 쓴다. */
    private static final Color TRACK = Theme.mix(Theme.BOARD, Color.BLACK, 0.35);
    private static final Color EVEN = new Color(0xAEB6DE);
    /** 흔들림과 파편이 잘리지 않도록 막대 둘레에 비워 두는 폭(px). */
    private static final int PAD = 7;
    private static final int WIDTH = 200;
    private static final int HEIGHT = 54;
    private static final int BAR_X = 10;
    private static final int BAR_Y = 36;
    /** 막대 위 문구의 기준선. */
    private static final int LABEL_Y = 23;
    private static final int BAR_WIDTH = WIDTH - BAR_X * 2;
    private static final int BAR_HEIGHT = 18;
    private static final int TILE = 14;

    private static final double SLIDE_SECONDS = 0.5;
    private static final double HIT_SECONDS = 0.6;
    private static final double TURN_SECONDS = 1.6;
    private static final int SPARKS = 12;
    /** 점수 차가 이 값과 높은 점수의 10% 중 큰 값 이하면 접전이다. */
    private static final int CLOSE_GAP = 100;
    /** 초반에는 점수 차가 늘 작고 순서도 자주 바뀌므로, 한쪽이 이 점수를 넘은 뒤부터 접전과 역전을 알린다. */
    private static final int HEATED_SCORE = 500;

    private final Timer animation = new Timer(16, event -> animate());
    private int mine = -1;
    private int theirs = -1;
    private double startShare = 0.5;
    private double targetShare = 0.5;
    private long slideStart;
    /** 마지막으로 점수가 오른 시각과 그 쪽(+1 나, -1 상대), 세기(0~1). */
    private long hitStart;
    private int hitSide;
    private double hitPower;
    /** 마지막으로 앞섰던 쪽. 아직 아무도 앞서지 않았으면 0. */
    private int leader;
    private long turnStart;
    /** 게임이 끝나면 true. 두근거림을 멈춘다. */
    private boolean finished;

    ScoreGauge() {
        Dimension size = new Dimension(WIDTH + PAD * 2, HEIGHT + PAD * 2);
        setPreferredSize(size);
        setMaximumSize(size);
        setAlignmentX(CENTER_ALIGNMENT);
    }

    /** @return 이번 점수로 역전했으면 +1(내가 앞섬) 또는 -1(상대가 앞섬), 아니면 0 */
    int show(int mine, int theirs) {
        if (mine == this.mine && theirs == this.theirs) {
            return 0;
        }
        int turned = 0;
        // 처음이거나 점수가 줄었으면(새 게임) 움직임 없이 바로 맞춘다.
        boolean reset = this.mine < 0 || mine < this.mine || theirs < this.theirs;
        int mineGain = reset ? 0 : mine - this.mine;
        int theirGain = reset ? 0 : theirs - this.theirs;
        double from = shownShare();
        this.mine = mine;
        this.theirs = theirs;
        long total = (long) mine + theirs;
        // 한쪽이 0점일 때도 어느 쪽이 상대인지 알아볼 수 있게 색을 조금 남긴다.
        targetShare = total == 0 ? 0.5 : Math.max(0.08, Math.min(0.92, mine / (double) total));
        finished = false;
        int ahead = Integer.signum(mine - theirs);
        long now = System.nanoTime();
        if (reset) {
            startShare = targetShare;
            slideStart = 0;
            hitStart = 0;
            turnStart = 0;
            leader = ahead;
        } else {
            startShare = from;
            slideStart = now;
            hitStart = now;
            hitSide = mineGain >= theirGain ? 1 : -1;
            // 블록만 놓은 작은 점수도 보이게 하고, 여러 줄을 지우면 더 크게 흔든다.
            hitPower = Math.min(1, 0.3 + Math.max(mineGain, theirGain) / 500.0);
            if (ahead != 0) {
                if (leader != 0 && ahead != leader && Math.max(mine, theirs) >= HEATED_SCORE) {
                    turnStart = now;
                    turned = ahead;
                }
                leader = ahead;
            }
        }
        if (isShowing()) {
            animation.start();
        }
        repaint();
        return turned;
    }

    /** 게임이 끝났다. 접전 두근거림을 멈춘다. */
    void finish() {
        finished = true;
        repaint();
    }

    @Override
    public void removeNotify() {
        animation.stop();
        super.removeNotify();
    }

    private void animate() {
        boolean moving = since(slideStart) < SLIDE_SECONDS || since(hitStart) < HIT_SECONDS
                || since(turnStart) < TURN_SECONDS;
        if (!moving && !(close() && !finished)) {
            animation.stop();
        }
        repaint();
    }

    /** start 뒤로 지난 시간(초). start가 0이면 아주 오래전으로 본다. */
    private static double since(long start) {
        return start == 0 ? Double.MAX_VALUE : (System.nanoTime() - start) / 1e9;
    }

    private boolean close() {
        int high = Math.max(mine, theirs);
        return high >= HEATED_SCORE && Math.abs(mine - theirs) <= Math.max(CLOSE_GAP, high / 10);
    }

    /** 지금 보여 줄 내 비율. 목표를 살짝 지나쳤다가 돌아온다. */
    private double shownShare() {
        double p = Math.min(1, since(slideStart) / SLIDE_SECONDS);
        double q = p - 1;
        double eased = 1 + 3.2 * q * q * q + 2.2 * q * q;
        return Math.max(0.05, Math.min(0.95, startShare + (targetShare - startShare) * eased));
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        if (mine < 0) {
            return;
        }
        double hit = since(hitStart) / HIT_SECONDS;
        double impact = hit < 1 ? (1 - hit) * (1 - hit) : 0;
        Graphics2D g = Theme.smooth(graphics);
        // 아직 점수가 오른 적이 없으면 hit이 무한대라 sin이 NaN이 되므로, 흔들 때만 계산한다.
        double shake = impact > 0 ? Math.sin(hit * 40) * 5 * hitPower * impact : 0;
        g.translate(PAD + shake, PAD);

        if (impact > 0) {
            Color color = hitSide > 0 ? MINE : THEIRS;
            g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), (int) (255 * impact)));
            g.setStroke(new BasicStroke(3f));
            g.draw(new RoundRectangle2D.Double(BAR_X - 5, BAR_Y - 5, BAR_WIDTH + 10, BAR_HEIGHT + 6, 14, 14));
        }
        paintLead(g);
        int split = BAR_X + (int) Math.round(shownShare() * BAR_WIDTH);
        paintBar(g, split);
        paintClash(g, split, impact);
        if (hit < 1) {
            paintSparks(g, split, hit);
        }
        g.dispose();
    }

    /** 막대 위 가운데의 문구: 점수 차, 접전, 역전. */
    private void paintLead(Graphics2D g) {
        String text;
        Color color;
        double beat = 0;
        int gap = mine - theirs;
        if (since(turnStart) < TURN_SECONDS) {
            text = "역전!";
            color = leader > 0 ? MINE : THEIRS;
            beat = Math.abs(Math.sin(since(turnStart) * 9));
        } else if (close() && !finished) {
            text = "접전!";
            color = SPARK;
            beat = Math.pow(Math.abs(Math.sin(System.nanoTime() / 1e9 * 4)), 3);
        } else if (gap == 0) {
            text = "동점";
            color = EVEN;
        } else {
            text = String.format("%s %,d", gap > 0 ? "▲" : "▼", Math.abs(gap));
            color = gap > 0 ? MINE : THEIRS;
        }
        boolean turned = since(turnStart) < TURN_SECONDS;
        g.setFont(Theme.chunkyFont((float) (turned ? 23 + 6 * beat : 15 + 3 * beat)));
        FontMetrics metrics = g.getFontMetrics();
        float x = (WIDTH - metrics.stringWidth(text)) / 2f;
        if (turned) {
            // 역전은 크게, 흰 외곽선을 두르고 앞선 쪽의 블록 색으로 쓴다.
            Shape letters = g.getFont().createGlyphVector(g.getFontRenderContext(), text).getOutline(x, LABEL_Y);
            g.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(Color.WHITE);
            g.draw(letters);
            g.setColor(leader > 0 ? MINE : THEIRS);
            g.fill(letters);
            return;
        }
        g.setColor(color);
        g.drawString(text, x, LABEL_Y);
    }

    private static void paintBar(Graphics2D g, int split) {
        g.setColor(TRACK);
        g.fill(new RoundRectangle2D.Double(BAR_X - 3, BAR_Y - 3, BAR_WIDTH + 6, BAR_HEIGHT + 2, 10, 10));
        paintTiles(g, BAR_X, split, MINE);
        paintTiles(g, split, BAR_X + BAR_WIDTH, THEIRS);
    }

    /** from부터 to까지를 블록 칸으로 채운다. 칸 위치는 막대 왼쪽 끝에 고정되어 경계만 움직인다. */
    private static void paintTiles(Graphics2D g, int from, int to, Color color) {
        Graphics2D row = (Graphics2D) g.create();
        row.clipRect(from, BAR_Y - 1, to - from, TILE);
        for (int x = BAR_X; x < BAR_X + BAR_WIDTH; x += TILE + 1) {
            Theme.paintBlockCell(row, x, BAR_Y - 1, TILE, color);
        }
        row.dispose();
    }

    /** 두 색이 부딪치는 곳의 뾰족한 불꽃. 점수가 오르거나 접전이면 커진다. */
    private void paintClash(Graphics2D g, int split, double impact) {
        double pulse = close() && !finished ? 0.25 * Math.abs(Math.sin(System.nanoTime() / 1e9 * 8)) : 0;
        double radius = 8 * (1 + 0.9 * impact * hitPower + pulse);
        double centerY = BAR_Y + TILE / 2.0 - 1;
        Path2D star = new Path2D.Double();
        for (int i = 0; i < 16; i++) {
            double angle = Math.PI * i / 8;
            double r = i % 2 == 0 ? radius : radius * 0.45;
            double x = split + Math.sin(angle) * r;
            double y = centerY - Math.cos(angle) * r;
            if (i == 0) {
                star.moveTo(x, y);
            } else {
                star.lineTo(x, y);
            }
        }
        star.closePath();
        g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(Theme.BOARD);
        g.draw(star);
        g.setColor(Theme.mix(SPARK, Color.WHITE, impact));
        g.fill(star);
    }

    /** 경계에서 밀리는 쪽으로 튀는 블록 파편. 같은 충돌에서는 같은 난수를 써서 다시 그려도 흔들리지 않는다. */
    private void paintSparks(Graphics2D graphics, int split, double hit) {
        Graphics2D g = (Graphics2D) graphics.create();
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.min(1, (1 - hit) * 2)));
        Random random = new Random(hitStart);
        Color color = hitSide > 0 ? MINE : THEIRS;
        int count = (int) Math.round(SPARKS * hitPower);
        double t = hit * HIT_SECONDS;
        for (int i = 0; i < count; i++) {
            double speedX = hitSide * (30 + random.nextDouble() * 110);
            double speedY = -90 + random.nextDouble() * 130;
            int size = 4 + random.nextInt(4);
            double x = split + speedX * t;
            double y = BAR_Y + TILE / 2.0 + speedY * t + 130 * t * t;
            Theme.paintBlockCell(g, (int) x - size / 2, (int) y - size / 2, size, i % 3 == 0 ? SPARK : color);
        }
        g.dispose();
    }
}
