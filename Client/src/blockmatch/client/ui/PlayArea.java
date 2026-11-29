package blockmatch.client.ui;

import javax.swing.JComponent;
import java.awt.Dimension;
import java.awt.Rectangle;

/**
 * 내 화면, 가운데 영역, 상대 화면을 나란히 놓는다.
 * 두 보드는 남는 공간에 맞춰 같은 크기의 정사각형으로 커지고 줄어들며, 세 영역의 위아래 끝이 항상 맞는다.
 */
final class PlayArea extends JComponent {
    private static final int GAP = 16;
    /** 점수 연출이 가운데 영역 양옆의 빈틈을 쓰는 폭. 보드는 가리지 않는다. */
    private static final int OVERHANG = GAP - 2;

    private final PlayerColumn left;
    private final MatchStatusPanel center;
    private final PlayerColumn right;

    PlayArea(PlayerColumn left, MatchStatusPanel center, PlayerColumn right) {
        this.left = left;
        this.center = center;
        this.right = right;
        add(center.banner()); // 먼저 추가한 것이 위에 그려진다.
        add(left);
        add(center);
        add(right);
        Dimension column = left.getPreferredSize();
        setPreferredSize(new Dimension(
                column.width * 2 + center.getPreferredSize().width + GAP * 2, column.height));
    }

    /** 연출 층이 가운데 영역과 겹치므로, 아래가 다시 그려질 때 위의 층도 함께 그리게 한다. */
    @Override
    public boolean isOptimizedDrawingEnabled() {
        return false;
    }

    @Override
    public void doLayout() {
        int centerWidth = center.getPreferredSize().width;
        int board = Math.max(0, Math.min((getWidth() - centerWidth - GAP * 2) / 2,
                getHeight() - PlayerColumn.FIXED_HEIGHT));
        int height = board + PlayerColumn.FIXED_HEIGHT;
        int x = Math.max(0, (getWidth() - board * 2 - centerWidth - GAP * 2) / 2);
        int y = Math.max(0, (getHeight() - height) / 2);
        left.setBounds(x, y, board, height);
        center.setBounds(x + board + GAP, y, centerWidth, height);
        right.setBounds(x + board + GAP * 2 + centerWidth, y, board, height);
        center.doLayout();
        Rectangle area = center.effectArea();
        center.banner().setBounds(center.getX() - OVERHANG, center.getY() + area.y,
                centerWidth + OVERHANG * 2, area.height);
    }
}
