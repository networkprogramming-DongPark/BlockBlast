package blockmatch.client.ui;

import blockmatch.common.BlockShape;
import blockmatch.common.GameConfig;
import blockmatch.common.Protocol;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;

/**
 * 메인 화면. 게임 로고 아래쪽이 남색 보드 카드의 윗부분에 걸치도록 겹쳐 놓아, 로고와 카드를 한 덩어리로 보이게 한다.
 * 카드 안에는 위에서부터 닉네임 입력 칸, 게임 시작 버튼, 작은 트로피가 붙은 최고 기록 한 줄(TrophyBanner), 안내 줄이 있다.
 * 최고 기록 줄은 입력한 닉네임의 최고 기록을, 비어 있으면 이 컴퓨터의 가장 높은 기록을 보여 준다.
 * 게임이 끝나거나 접속에 실패하면 이 화면으로 돌아오고, 그 이유를 안내 줄에 표시한다.
 */
public final class MainFrame extends JFrame {
    /** 안내 문구가 이 폭(px)을 넘으면 다음 줄로 넘긴다. */
    private static final int STATUS_WIDTH = 300;
    /** 판 위에서 읽기 좋은 밝은 글자색. */
    private static final Color LIGHT_TEXT = new Color(0xB3B9D1);
    private static final Color ERROR_TEXT = new Color(0xFF8E9C);
    /** 시작 버튼 색: 블록의 주황색을 진하게 한 색. */
    private static final Color START_COLOR = new Color(0xF0A23E);

    /** "게임 시작"을 눌렀을 때 쓸 수 있는 닉네임을 받아 게임을 시작한다. */
    public interface StartListener {
        void start(String nickname);
    }

    /** 닉네임별 최고 기록을 알려 준다. 저장은 ClientApp이 만든 BestRecords가 맡는다. */
    public interface RecordBook {
        /** 이 닉네임의 최고 점수. 없으면 음수. */
        int best(String nickname);

        /** 가장 높은 기록의 닉네임. 기록이 없으면 null. */
        String topName();

        /** 바로 전 게임에서 이 닉네임이 기록을 새로 세웠으면 true. */
        boolean isFresh(String nickname);
    }

    private final BlockTextField nickname = new BlockTextField(16);
    private final JLabel status = new JLabel(" ", SwingConstants.CENTER);
    private final StartListener listener;
    private final RecordBook records;
    private final TrophyBanner trophy = new TrophyBanner();
    private final IconButton soundButton = new IconButton(IconButton.Kind.SOUND, "소리 끄기");

    public MainFrame(String initialNickname, StartListener listener, RecordBook records) {
        super("BlockBlast Duo");
        this.listener = listener;
        this.records = records;
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        GameTitleLogo logo = new GameTitleLogo();
        JLabel nicknameLabel = new JLabel("닉네임");
        nicknameLabel.setFont(Theme.roundFont(16f));
        nicknameLabel.setForeground(Theme.CREAM);

        nickname.setText(initialNickname == null ? "" : initialNickname);
        // 입력 칸이 비어 있고 아직 누르지 않았을 때만 칸 안에 흐리게 보인다.
        nickname.setPlaceholder("1~" + GameConfig.NICKNAME_MAX_LENGTH + "자, '|'는 쓸 수 없습니다");
        nickname.addActionListener(event -> tryStart()); // Enter로도 시작한다.
        // 닉네임을 바꾸는 대로 그 닉네임의 최고 기록을 보여 준다.
        nickname.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent event) {
                refreshRecord();
            }

            @Override
            public void removeUpdate(DocumentEvent event) {
                refreshRecord();
            }

            @Override
            public void changedUpdate(DocumentEvent event) {
                refreshRecord();
            }
        });

        BlockButton startButton = new BlockButton("게임 시작", START_COLOR, 280, 54);
        startButton.addActionListener(event -> tryStart());

        status.setFont(Theme.font(Font.PLAIN, 13f));

        JPanel card = new BoardCard();
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(0, 2, 8, 0);
        card.add(nicknameLabel, c);
        c.insets = new Insets(0, 0, 0, 0);
        card.add(nickname, c);
        c.insets = new Insets(16, 0, 12, 0);
        card.add(startButton, c);
        c.insets = new Insets(0, 0, 4, 0);
        card.add(trophy, c);
        c.insets = new Insets(0, 0, 0, 0);
        card.add(status, c);

        soundButton.addActionListener(event -> {
            SoundManager.setMuted(!SoundManager.isMuted());
            showSoundState();
        });

        Backdrop content = new Backdrop(logo, card, soundButton);
        // 바탕을 누르면 입력 칸에서 초점이 빠져, 비어 있으면 안내 글자가 다시 보인다.
        content.setFocusable(true);
        content.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent event) {
                content.requestFocusInWindow();
            }
        });
        setContentPane(content);
        showStatus(" ", false);
        refreshRecord();
        pack();
        setMinimumSize(getSize());
        setLocationRelativeTo(null);
    }

    /**
     * 메인 화면을 보여 준다. message가 있으면 안내 줄에 표시한다(지난 게임 결과나 접속 실패 이유).
     * 입력 칸 안의 안내 글자가 보이도록 처음에는 바탕에 초점을 둔다. 입력 칸을 누르거나 Tab으로 옮기면 입력할 수 있다.
     * EDT에서 호출해야 한다.
     */
    public void open(String message) {
        showStatus(message == null ? " " : message, false);
        refreshRecord();
        showSoundState();
        setVisible(true);
        toFront();
        getContentPane().requestFocusInWindow();
        SoundManager.startMenuMusic();
    }

    /** 게임 창에서 소리를 끄거나 켰을 수 있으므로, 버튼 모양을 지금 상태에 맞춘다. */
    private void showSoundState() {
        boolean muted = SoundManager.isMuted();
        soundButton.setKind(muted ? IconButton.Kind.MUTED : IconButton.Kind.SOUND, muted ? "소리 켜기" : "소리 끄기");
    }

    private void tryStart() {
        String name = nickname.getText().trim();
        if (name.isEmpty()) {
            showStatus("닉네임을 입력하세요.", true);
        } else if (name.length() > GameConfig.NICKNAME_MAX_LENGTH) {
            showStatus("닉네임은 " + GameConfig.NICKNAME_MAX_LENGTH + "자 이하로 입력하세요.", true);
        } else if (!Protocol.isValidNickname(name)) {
            showStatus("닉네임에 '|'는 쓸 수 없습니다.", true);
        } else {
            nickname.setText(name);
            showStatus(" ", false);
            listener.start(name);
        }
    }

    /** 입력한 닉네임의 최고 기록을, 비어 있으면 가장 높은 기록을 최고 기록 판에 보여 준다. */
    private void refreshRecord() {
        String name = nickname.getText().trim();
        if (name.isEmpty()) {
            String top = records.topName();
            trophy.show(top == null ? -1 : records.best(top), top, false, records.isFresh(top));
        } else {
            trophy.show(records.best(name), name, true, records.isFresh(name));
        }
    }

    /** 안내 문구를 표시한다. 접속 실패 이유처럼 긴 문구는 여러 줄로 나뉜다. */
    private void showStatus(String text, boolean error) {
        String escaped = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        status.setText("<html><div style='text-align:center; width:" + STATUS_WIDTH + "px'>" + escaped + "</div></html>");
        status.setForeground(error ? ERROR_TEXT : LIGHT_TEXT);
        revalidate();
    }

    /**
     * 남색 보드 카드. 단색 남색 판 아래에 같은 모양의 그림자를 조금 내려 깔아 또렷하게 뜬 느낌만 주고,
     * 맨 윗줄에는 로고 블록 색의 납작한 블록을 한 줄 깐다. 광택, 그라데이션, 번지는 그림자는 쓰지 않는다.
     * 위쪽 여백은 로고가 걸쳐 내려오는 만큼 비워 둔다(LOGO_OVERLAP).
     */
    private static final class BoardCard extends JPanel {
        private static final int ARC = 22;
        private static final int SIDE = 28;
        private static final int CELL = 22;
        private static final int PITCH = 26;
        /** 로고가 카드 위쪽에 걸쳐 내려오는 높이. */
        static final int LOGO_OVERLAP = 52;
        /** 윗줄 블록 색: 로고의 블록 색(파랑, 노랑, 보라, 분홍, 초록, 주황)을 판 색과 섞어 차분하게 한다. */
        private static final Color[] TOP_ROW = {new Color(0x86A6F7), new Color(0xF8CF4A), new Color(0xC08FF2),
                new Color(0xF48A9B), new Color(0x7ED39C), new Color(0xFFB45C)};
        private static final Color FILL = new Color(0x262A55);
        private static final Color SHADOW = new Color(0x1E2148, true);

        BoardCard() {
            super(new GridBagLayout());
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(LOGO_OVERLAP + 14, SIDE, SIDE + 6, SIDE));
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = Theme.smooth(graphics);
            int w = getWidth();
            int h = getHeight() - 6;
            // 같은 모양을 6px 아래에 깐 또렷한 그림자
            g.setColor(new Color(SHADOW.getRed(), SHADOW.getGreen(), SHADOW.getBlue(), 40));
            g.fill(new RoundRectangle2D.Double(0, 6, w, h, ARC, ARC));
            RoundRectangle2D body = new RoundRectangle2D.Double(0, 0, w, h, ARC, ARC);
            g.setColor(FILL);
            g.fill(body);

            // 맨 윗줄 블록. 가운데는 로고에 가려 보이지 않는다.
            int cols = (w - 24 + PITCH - CELL) / PITCH;
            int x0 = (w - (cols * PITCH - (PITCH - CELL))) / 2;
            for (int col = 0; col < cols; col++) {
                g.setColor(Theme.mix(TOP_ROW[col % TOP_ROW.length], FILL, 0.35));
                g.fill(new RoundRectangle2D.Double(x0 + col * PITCH, 14, CELL, CELL, 6, 6));
            }
            g.dispose();
        }
    }

    /**
     * 연보라색 바탕. 양쪽 가장자리에 흐린 블록이 천천히 흐르고(왼쪽은 위로, 오른쪽은 아래로), 로고와 보드 카드를 가운데에 겹쳐 놓는다.
     * 블록 위치는 화면이 보이기 시작한 뒤 지난 시간으로 계산하고, 화면 위아래 끝에서는 흐려지며 반대쪽 끝에서 다시 나타난다.
     * 화면이 보이는 동안만 타이머가 돌고, 다시 그릴 때는 블록이 있는 양쪽 띠만 다시 그린다.
     * 로고를 먼저 추가해 카드보다 위에 그려지게 한다(Swing은 먼저 추가한 컴포넌트를 위에 그린다).
     */
    private static final class Backdrop extends JPanel {
        private static final int CELL = 36;
        private static final int MARGIN = 36;
        private static final Color SKY_TOP = new Color(0xF6F5FD);
        private static final Color SKY_BOTTOM = new Color(0xEAE9F8);
        /** 블록이 흐르는 속도(px/초). 눈이 피로하지 않도록 느리게 한다. */
        private static final double SPEED = 16;
        /** 화면 위아래 끝에서 블록이 흐려지는 거리(px). */
        private static final int FADE = 90;
        /** 블록이 그려지는 양쪽 띠의 폭(px). 이 띠만 다시 그린다. */
        private static final int LANE = 220;
        /** 한쪽에 흐르는 블록들과 각 블록의 왼쪽 여백(가장자리에서의 거리). */
        private static final BlockShape[] LEFT = {BlockShape.L, BlockShape.T, BlockShape.SQUARE2, BlockShape.LINE3_V};
        private static final int[] LEFT_X = {70, 60, 96, 118};
        private static final BlockShape[] RIGHT = {BlockShape.S, BlockShape.SQUARE2, BlockShape.J, BlockShape.LINE3_H};
        private static final int[] RIGHT_X = {70, 110, 92, 62};

        private final JComponent logo;
        private final JComponent card;
        /** 오른쪽 아래 구석의 소리 켜기·끄기 버튼. */
        private final JComponent corner;
        private final javax.swing.Timer timer = new javax.swing.Timer(33, event -> repaintLanes());
        private final long startNanos = System.nanoTime();

        Backdrop(JComponent logo, JComponent card, JComponent corner) {
            super(null);
            this.logo = logo;
            this.card = card;
            this.corner = corner;
            add(corner);
            add(logo);
            add(card);
            // 화면이 실제로 보일 때만 블록을 움직인다.
            addHierarchyListener(event -> {
                if (isShowing()) {
                    timer.start();
                } else {
                    timer.stop();
                }
            });
        }

        @Override
        public void removeNotify() {
            timer.stop();
            super.removeNotify();
        }

        /** 블록이 있는 왼쪽과 오른쪽 띠만 다시 그린다. 가운데의 로고와 카드는 다시 그리지 않는다. */
        private void repaintLanes() {
            repaint(0, 0, LANE, getHeight());
            repaint(getWidth() - LANE, 0, LANE, getHeight());
        }

        @Override
        public Dimension getPreferredSize() {
            Dimension l = logo.getPreferredSize();
            Dimension c = card.getPreferredSize();
            int height = l.height - BoardCard.LOGO_OVERLAP + c.height + MARGIN * 2;
            return new Dimension(Math.max(920, c.width + 360), Math.max(700, height));
        }

        @Override
        public void doLayout() {
            Dimension l = logo.getPreferredSize();
            Dimension c = card.getPreferredSize();
            int total = l.height - BoardCard.LOGO_OVERLAP + c.height;
            int top = Math.max(MARGIN / 2, (getHeight() - total) / 2);
            logo.setBounds((getWidth() - l.width) / 2, top, l.width, l.height);
            card.setBounds((getWidth() - c.width) / 2, top + l.height - BoardCard.LOGO_OVERLAP, c.width, c.height);
            Dimension s = corner.getPreferredSize();
            corner.setBounds(getWidth() - s.width - MARGIN / 2, getHeight() - s.height - MARGIN / 2, s.width, s.height);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = Theme.smooth(graphics);
            g.setPaint(new GradientPaint(0, 0, SKY_TOP, 0, getHeight(), SKY_BOTTOM));
            g.fillRect(0, 0, getWidth(), getHeight());
            double seconds = (System.nanoTime() - startNanos) / 1e9;
            paintLane(g, LEFT, LEFT_X, false, -SPEED * seconds);
            paintLane(g, RIGHT, RIGHT_X, true, SPEED * seconds);
            g.dispose();
        }

        /**
         * 한쪽 띠의 블록들을 그린다. 블록들은 화면 높이보다 조금 긴 고리 위에 같은 간격으로 놓여 있고,
         * shift만큼 함께 움직인다. 고리 끝을 넘으면 반대쪽 끝에서 다시 나온다.
         *
         * @param fromRight true면 x를 오른쪽 가장자리에서 잰다.
         * @param shift 움직인 거리. 음수면 위로, 양수면 아래로 움직인다.
         */
        private void paintLane(Graphics2D g, BlockShape[] shapes, int[] xs, boolean fromRight, double shift) {
            double loop = getHeight() + CELL * 4.0;
            double step = loop / shapes.length;
            for (int i = 0; i < shapes.length; i++) {
                BlockShape shape = shapes[i];
                double y = floorMod(step * i + shift, loop) - CELL * 3.0;
                int width = shape.getWidth() * CELL;
                int x = fromRight ? getWidth() - xs[i] - width : xs[i];
                // 옆으로 살짝 흔들려 떠다니는 느낌을 준다.
                x += (int) Math.round(Math.sin(y / 70.0 + i) * 6);
                paintShape(g, shape, x, y, edgeAlpha(y, shape.getHeight() * CELL));
            }
        }

        /** 블록이 화면 위아래 끝에 가까울수록 흐리게 한다. */
        private float edgeAlpha(double y, int height) {
            double top = (y + height) / FADE;
            double bottom = (getHeight() - y) / FADE;
            return (float) Math.max(0, Math.min(1, Math.min(top, bottom)));
        }

        private static double floorMod(double value, double modulus) {
            double r = value % modulus;
            return r < 0 ? r + modulus : r;
        }

        /** 바탕에 섞여 보이도록 블록 색을 바탕색과 섞어 흐리게 그린다. */
        private static void paintShape(Graphics2D g, BlockShape shape, double x, double y, float alpha) {
            if (alpha <= 0) {
                return;
            }
            Color color = Theme.mix(Theme.blockColor(shape.getColorId()), SKY_TOP, 0.5);
            java.awt.Composite before = g.getComposite();
            g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, alpha));
            for (int r = 0; r < shape.getHeight(); r++) {
                for (int c = 0; c < shape.getWidth(); c++) {
                    if (shape.isFilled(r, c)) {
                        Theme.paintCandyCell(g, x + c * CELL, y + r * CELL, CELL - 4, color);
                    }
                }
            }
            g.setComposite(before);
        }
    }
}
