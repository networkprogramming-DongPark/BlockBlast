package blockmatch.client.ui;

import javax.swing.JComponent;
import javax.swing.Timer;
import java.awt.AlphaComposite;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.HierarchyEvent;
import java.awt.geom.AffineTransform;

/**
 * 게임 제목 로고. 메인 화면에서는 움직이고, 게임 화면에서는 플레이에 방해되지 않도록 멈춘 모습으로 그린다.
 * A안 시안 이미지를 조각(블록 더미, 제목, DUO 블록 3개, 작은 블록 2개, 강조선)으로 나눠 두고
 * 겹쳐 그리면서 움직인다. 조각은 {@link LogoSprites}에 코드로 담겨 있어 별도 이미지 파일이 필요 없다.
 *
 * <ul>
 *   <li>등장: 로고 전체가 부드럽게 커지며 나타나고, DUO 블록이 하나씩 위에서 떨어져 튀어 오른다.</li>
 *   <li>그 뒤: 뒤쪽 블록 더미와 작은 블록이 천천히 위아래로 움직이고, 강조선이 살짝 맥동한다.</li>
 * </ul>
 *
 * 화면에 보이는 동안에만 Swing Timer가 돌고, 창이 닫히거나 가려지면 멈춘다.
 * 로고는 컴포넌트 크기에 맞춰 비율을 유지한 채 확대·축소된다.
 */
final class GameTitleLogo extends JComponent {
    private static final double SCALE_AT_PREFERRED = 0.9;
    private static final int FRAME_MILLIS = 33;
    private static final double INTRO_MILLIS = 650;
    private static final double DUO_START_MILLIS = 150;
    private static final double DUO_STEP_MILLIS = 130;
    private static final double DUO_DROP_MILLIS = 750;
    private static final double DUO_DROP_HEIGHT = 80;
    /** 멈춘 로고를 그릴 때의 시각(ms). 등장 효과가 모두 끝난 뒤다. */
    private static final double STILL_MILLIS = 3400;

    private final LogoSprites.Sprite stack = LogoSprites.stack();
    private final LogoSprites.Sprite title = LogoSprites.title();
    private final LogoSprites.Sprite[] duo = {LogoSprites.tile_d(), LogoSprites.tile_u(), LogoSprites.tile_o()};
    private final LogoSprites.Sprite green = LogoSprites.green();
    private final LogoSprites.Sprite purple = LogoSprites.purple();
    private final LogoSprites.Sprite spark = LogoSprites.spark();

    /**
     * 메인 화면이 떠 있는 동안 등장 효과를 다시 보여 주는 간격(초). 자주 반복되면 눈이 피로하므로 길게 잡았다.
     * 실행 옵션 -Dblockblast.logoLoop=초 로 바꿀 수 있고, 0을 주면 반복하지 않는다.
     * 옵션과 상관없이 로고를 클릭하면 등장 효과가 바로 다시 나온다.
     */
    private static final int REPLAY_SECONDS = Integer.getInteger("blockblast.logoLoop", 45);

    private final Timer timer = new Timer(FRAME_MILLIS, event -> tick());
    private long startNanos = System.nanoTime();

    /** false면 타이머와 클릭 효과 없이 완성된 모습 그대로 있는다. */
    private final boolean animated;

    /** 움직이는 로고. */
    GameTitleLogo() {
        this(true);
    }

    GameTitleLogo(boolean animated) {
        this.animated = animated;
        setOpaque(false);
        setPreferredSize(new Dimension((int) Math.round(LogoSprites.WIDTH * SCALE_AT_PREFERRED),
                (int) Math.round(LogoSprites.HEIGHT * SCALE_AT_PREFERRED)));
        setMinimumSize(new Dimension(LogoSprites.WIDTH / 2, LogoSprites.HEIGHT / 2));
        if (!animated) {
            return;
        }
        setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mousePressed(java.awt.event.MouseEvent event) {
                startNanos = System.nanoTime();
                repaint();
            }
        });
        // 창이 실제로 보일 때만 애니메이션을 돌린다. 게임이 끝나 메인 화면으로 돌아오면 등장 효과가 다시 나온다.
        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & (HierarchyEvent.SHOWING_CHANGED | HierarchyEvent.DISPLAYABILITY_CHANGED)) != 0) {
                updateTimer();
            }
        });
    }

    @Override
    public void removeNotify() {
        timer.stop();
        super.removeNotify();
    }

    private void tick() {
        if (REPLAY_SECONDS > 0 && System.nanoTime() - startNanos > REPLAY_SECONDS * 1_000_000_000L) {
            startNanos = System.nanoTime();
        }
        repaint();
    }

    private void updateTimer() {
        if (isShowing()) {
            if (!timer.isRunning()) {
                startNanos = System.nanoTime();
                timer.start();
            }
        } else {
            timer.stop();
        }
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        double t = animated ? (System.nanoTime() - startNanos) / 1_000_000.0 : STILL_MILLIS;
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);

        double scale = Math.min(getWidth() / (double) LogoSprites.WIDTH, getHeight() / (double) LogoSprites.HEIGHT);
        g.translate((getWidth() - LogoSprites.WIDTH * scale) / 2, (getHeight() - LogoSprites.HEIGHT * scale) / 2);
        g.scale(scale, scale);

        // 등장: 가운데 아래를 기준으로 조금 작은 크기에서 살짝 넘치게 커졌다가 제자리로 돌아온다.
        double grow = 0.75 + 0.25 * easeOutBack(clamp(t / INTRO_MILLIS));
        g.translate(LogoSprites.WIDTH / 2.0, LogoSprites.HEIGHT * 0.6);
        g.scale(grow, grow);
        g.translate(-LogoSprites.WIDTH / 2.0, -LogoSprites.HEIGHT * 0.6);
        float fade = (float) clamp(t / 350);

        draw(g, stack, 0, bob(t, 0.0, 2.5), 1, fade);
        draw(g, title, 0, 0, 1, fade);
        drawDuo(g, t, fade);
        drawTilted(g, green, bob(t, 2.0, 2.0), Math.sin(t / 1900.0) * 3, fade);
        drawTilted(g, purple, bob(t, 4.0, 2.0), Math.sin(t / 1700.0 + 1.5) * 3, fade);
        double pulse = 1 + 0.07 * Math.sin(t / 380.0);
        draw(g, spark, 0, 0, pulse, fade * (float) (0.85 + 0.15 * Math.sin(t / 380.0)));
        g.dispose();
    }

    /** DUO 블록: 차례로 위에서 떨어져 튀어 오르며 자리를 잡고, 이후에는 가만히 있다. */
    private void drawDuo(Graphics2D g, double t, float fade) {
        for (int i = 0; i < duo.length; i++) {
            double u = (t - DUO_START_MILLIS - i * DUO_STEP_MILLIS) / DUO_DROP_MILLIS;
            if (u <= 0) {
                continue;
            }
            double drop = -DUO_DROP_HEIGHT * (1 - easeOutBounce(clamp(u)));
            draw(g, duo[i], 0, drop, 1, fade * (float) clamp(u * 5));
        }
    }

    private static void draw(Graphics2D g, LogoSprites.Sprite sprite, double dx, double dy, double scale, float alpha) {
        if (alpha <= 0) {
            return;
        }
        Graphics2D c = (Graphics2D) g.create();
        c.setComposite(AlphaComposite.SrcOver.derive(Math.min(1f, alpha)));
        double w = sprite.width();
        double h = sprite.height();
        AffineTransform at = new AffineTransform();
        at.translate(sprite.x + dx + w / 2, sprite.y + dy + h / 2);
        at.scale(scale, scale);
        at.translate(-w / 2, -h / 2);
        at.scale(sprite.scale(), sprite.scale());
        c.drawImage(sprite.image, at, null);
        c.dispose();
    }

    private static void drawTilted(Graphics2D g, LogoSprites.Sprite sprite, double dy, double degrees, float alpha) {
        Graphics2D c = (Graphics2D) g.create();
        c.rotate(Math.toRadians(degrees), sprite.x + sprite.width() / 2, sprite.y + dy + sprite.height() / 2);
        draw(c, sprite, 0, dy, 1, alpha);
        c.dispose();
    }

    private static double bob(double t, double phase, double amplitude) {
        return Math.sin(t / 1000.0 * (Math.PI * 2 / 3.4) + phase) * amplitude;
    }

    private static double clamp(double v) {
        return Math.max(0, Math.min(1, v));
    }

    private static double easeOutBack(double x) {
        double c1 = 1.70158;
        double c3 = c1 + 1;
        return 1 + c3 * Math.pow(x - 1, 3) + c1 * Math.pow(x - 1, 2);
    }

    private static double easeOutBounce(double x) {
        double n1 = 7.5625;
        double d1 = 2.75;
        if (x < 1 / d1) {
            return n1 * x * x;
        } else if (x < 2 / d1) {
            x -= 1.5 / d1;
            return n1 * x * x + 0.75;
        } else if (x < 2.5 / d1) {
            x -= 2.25 / d1;
            return n1 * x * x + 0.9375;
        }
        x -= 2.625 / d1;
        return n1 * x * x + 0.984375;
    }
}
