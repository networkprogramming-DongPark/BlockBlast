package blockmatch.client.ui;

import blockmatch.common.BlockShape;
import blockmatch.common.Board;
import blockmatch.common.GameConfig;
import blockmatch.common.PlaceResult;

import javax.swing.JComponent;
import javax.swing.Timer;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.geom.RoundRectangle2D;

/**
 * 플레이어 한 명의 보드. 둥근 남색 판 위에 채워진 칸과, 블록을 놓을 자리의 미리보기를 그린다.
 * 줄을 지우면 BoardEffects의 효과를 위에 덧그린다.
 *
 * 놓을 수 있는 자리를 미리 보여 줄 때, 그 자리에 놓으면 가득 차서 지워질 가로줄·세로줄이 있으면 그 줄을 미리 빛나게 한다.
 * 지워질 줄의 칸은 끄는 블록의 색으로 바꿔 칠하고, 블록 모양도 테두리 대신 채운 블록으로 보여 주며,
 * 줄 위에 흰 빛이 맥박처럼 밝아졌다 어두워지고 줄 둘레가 빛난다. 빛나는 동안만 타이머로 다시 그린다.
 */
final class BoardPanel extends JComponent {
    private static final int COUNT = GameConfig.BOARD_SIZE;

    private final Board board;
    private final BoardEffects effects = new BoardEffects(this::repaint);
    private BlockShape previewShape;
    private int previewRow;
    private int previewCol;
    private boolean previewValid;
    /** 미리보기 자리에 놓으면 지워질 가로줄과 세로줄. */
    private final boolean[] clearRows = new boolean[COUNT];
    private final boolean[] clearCols = new boolean[COUNT];
    /** 지워질 줄이 하나라도 있으면 true. 이때만 빛나는 미리보기를 그린다. */
    private boolean clearing;
    private final Timer glowTimer = new Timer(33, event -> repaint());
    private long glowStart;

    BoardPanel(Board board) {
        this.board = board;
        setPreferredSize(new Dimension(420, 420));
    }

    /** 칸 사이 간격을 포함한 한 칸의 크기(px). */
    int cellSize() {
        int side = Math.min(getWidth(), getHeight());
        return Math.max(0, side - padding(side) * 2) / COUNT;
    }

    /** 격자 왼쪽 위 모서리의 위치. 격자는 패널 가운데에 놓인다. */
    Point gridOrigin() {
        int grid = cellSize() * COUNT;
        return new Point((getWidth() - grid) / 2, (getHeight() - grid) / 2);
    }

    /** 칸 크기가 pitch일 때 칸 사이의 간격(px). */
    static int gap(int pitch) {
        return Math.max(2, pitch / 14);
    }

    void showPreview(BlockShape shape, int row, int col, boolean valid) {
        boolean moved = shape != previewShape || row != previewRow || col != previewCol || valid != previewValid;
        previewShape = shape;
        previewRow = row;
        previewCol = col;
        previewValid = valid;
        if (moved) {
            findClearingLines();
        }
        repaint();
    }

    void clearPreview() {
        previewShape = null;
        setClearing(false);
        repaint();
    }

    /**
     * 미리보기 블록을 놓았다고 치고, 보드의 칸과 블록 칸을 합쳐 가득 차는 가로줄과 세로줄을 찾는다.
     * 놓을 수 없는 자리면 지워질 줄도 없다.
     */
    private void findClearingLines() {
        java.util.Arrays.fill(clearRows, false);
        java.util.Arrays.fill(clearCols, false);
        boolean any = false;
        if (previewShape != null && previewValid) {
            for (int i = 0; i < COUNT; i++) {
                boolean row = true;
                boolean col = true;
                for (int j = 0; j < COUNT; j++) {
                    row &= filledAfterPlace(i, j);
                    col &= filledAfterPlace(j, i);
                }
                clearRows[i] = row;
                clearCols[i] = col;
                any |= row || col;
            }
        }
        setClearing(any);
    }

    /** 미리보기 블록을 놓은 뒤 그 칸이 차 있으면 true. */
    private boolean filledAfterPlace(int row, int col) {
        return board.get(row, col) != Board.EMPTY || coveredByPreview(row, col);
    }

    private boolean coveredByPreview(int row, int col) {
        int r = row - previewRow;
        int c = col - previewCol;
        return previewShape != null && r >= 0 && c >= 0 && r < previewShape.getHeight() && c < previewShape.getWidth()
                && previewShape.isFilled(r, c);
    }

    private void setClearing(boolean value) {
        if (value && !clearing) {
            glowStart = System.nanoTime();
            glowTimer.start();
        } else if (!value) {
            glowTimer.stop();
        }
        clearing = value;
    }

    /** 줄 삭제 효과를 시작한다. 지운 줄이 없으면 아무것도 하지 않는다. */
    void playClear(PlaceResult result, int combo, boolean showText) {
        effects.play(result, combo, showText);
    }

    /** 창이 닫히면 효과와 타이머가 남지 않게 정리한다. */
    @Override
    public void removeNotify() {
        effects.clear();
        glowTimer.stop();
        super.removeNotify();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = Theme.smooth(graphics);
        int pitch = cellSize();
        // 흔들림은 그리는 위치만 옮긴다. cellSize()와 gridOrigin()은 그대로라 배치 좌표에는 영향이 없다.
        g.translate(effects.shakeX() * pitch, effects.shakeY() * pitch);
        int side = Math.min(getWidth(), getHeight());
        int arc = Math.max(16, side / 9);
        g.setColor(Theme.BOARD);
        g.fill(new RoundRectangle2D.Double((getWidth() - side) / 2.0, (getHeight() - side) / 2.0, side, side, arc, arc));

        int gap = gap(pitch);
        int size = pitch - gap;
        Point origin = gridOrigin();
        if (size > 0) {
            for (int row = 0; row < COUNT; row++) {
                for (int col = 0; col < COUNT; col++) {
                    int x = origin.x + col * pitch + gap / 2;
                    int y = origin.y + row * pitch + gap / 2;
                    int value = board.get(row, col);
                    if (value == Board.EMPTY) {
                        Theme.paintEmptyCell(g, x, y, size);
                    } else {
                        Theme.paintBlockCell(g, x, y, size, Theme.blockColor(value));
                    }
                }
            }
            effects.paintUnder(g, origin.x, origin.y, pitch, gap);
            if (clearing) {
                paintClearingCells(g, origin, pitch, gap, size);
            }
            if (previewShape != null) {
                paintPreview(g, origin, pitch, gap, size);
            }
            if (clearing) {
                paintClearingGlow(g, origin, pitch, gap, size);
            }
            effects.paintOver(g, origin.x, origin.y, pitch);
        }
        g.dispose();
    }

    private void paintPreview(Graphics2D g, Point origin, int pitch, int gap, int size) {
        for (int r = 0; r < previewShape.getHeight(); r++) {
            for (int c = 0; c < previewShape.getWidth(); c++) {
                int row = previewRow + r;
                int col = previewCol + c;
                if (!previewShape.isFilled(r, c) || row < 0 || row >= COUNT || col < 0 || col >= COUNT) {
                    continue;
                }
                int x = origin.x + col * pitch + gap / 2;
                int y = origin.y + row * pitch + gap / 2;
                if (clearing) {
                    // 줄이 지워질 자리면 테두리 대신 채운 블록으로 보여 준다.
                    Theme.paintBlockCell(g, x, y, size, Theme.blockColor(previewShape.getColorId()));
                } else if (previewValid) {
                    Theme.paintValidPreview(g, x, y, size, Theme.blockColor(previewShape.getColorId()));
                } else {
                    Theme.paintInvalidPreview(g, x, y, size);
                }
            }
        }
    }

    /** 지워질 줄의 칸을 끄는 블록의 색으로 바꿔 칠한다. 원래 칸 색 대신 한 가지 색으로 이어져 한 줄로 보인다. */
    private void paintClearingCells(Graphics2D g, Point origin, int pitch, int gap, int size) {
        Color color = Theme.blockColor(previewShape.getColorId());
        for (int row = 0; row < COUNT; row++) {
            for (int col = 0; col < COUNT; col++) {
                if (clearRows[row] || clearCols[col]) {
                    Theme.paintBlockCell(g, origin.x + col * pitch + gap / 2, origin.y + row * pitch + gap / 2, size, color);
                }
            }
        }
    }

    /** 지워질 줄 위에 맥박처럼 밝아졌다 어두워지는 흰 빛과, 줄 둘레의 빛나는 테두리를 그린다. */
    private void paintClearingGlow(Graphics2D g, Point origin, int pitch, int gap, int size) {
        double seconds = (System.nanoTime() - glowStart) / 1e9;
        float pulse = (float) (0.5 + 0.5 * Math.sin(seconds * Math.PI * 2 * 1.6));
        Color color = Theme.blockColor(previewShape.getColorId());
        Color light = Theme.mix(color, Color.WHITE, 0.55);
        double arc = Math.max(3, size / 5.0);

        // 칸마다 흰 빛
        g.setColor(new Color(255, 255, 255, (int) (15 + 55 * pulse)));
        for (int row = 0; row < COUNT; row++) {
            for (int col = 0; col < COUNT; col++) {
                if (clearRows[row] || clearCols[col]) {
                    g.fill(new RoundRectangle2D.Double(origin.x + col * pitch + gap / 2.0, origin.y + row * pitch + gap / 2.0,
                            size, size, arc, arc));
                }
            }
        }

        // 줄 둘레의 빛: 넓고 옅은 선 위에 좁고 밝은 선을 겹친다.
        int length = pitch * COUNT;
        double pad = gap / 2.0 + 1;
        for (int i = 0; i < COUNT; i++) {
            RoundRectangle2D rowLine = new RoundRectangle2D.Double(origin.x - pad, origin.y + i * pitch - pad + gap / 2.0,
                    length + pad * 2 - gap, pitch + pad * 2 - gap, arc * 2, arc * 2);
            RoundRectangle2D colLine = new RoundRectangle2D.Double(origin.x + i * pitch - pad + gap / 2.0, origin.y - pad,
                    pitch + pad * 2 - gap, length + pad * 2 - gap, arc * 2, arc * 2);
            if (clearRows[i]) {
                drawGlow(g, rowLine, light, pulse);
            }
            if (clearCols[i]) {
                drawGlow(g, colLine, light, pulse);
            }
        }
    }

    private static void drawGlow(Graphics2D g, java.awt.Shape line, Color light, float pulse) {
        g.setStroke(new BasicStroke(7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(light.getRed(), light.getGreen(), light.getBlue(), (int) (40 + 60 * pulse)));
        g.draw(line);
        g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(255, 255, 255, (int) (150 + 100 * pulse)));
        g.draw(line);
    }

    private static int padding(int side) {
        return Math.max(6, side / 32);
    }
}
