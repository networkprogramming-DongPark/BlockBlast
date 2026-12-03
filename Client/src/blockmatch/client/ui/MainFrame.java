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

    public MainFrame(String initialNickname, StartListener listener, RecordBook records) {
        super("BlockBlast Duo");
        this.listener = listener;
        this.records = records;
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        GameTitleLogo logo = new GameTitleLogo();
        JLabel nicknameLabel = new JLabel("닉네임");
        nicknameLabel.setFont(Theme.font(Font.BOLD, 14f));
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

        Backdrop content = new Backdrop(logo, card);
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
        setVisible(true);
        toFront();
        getContentPane().requestFocusInWindow();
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
     * 남색 보드 카드. 부드러운 그림자 위에 둥근 남색 판을 그리고, 맨 윗줄에 로고 블록 색의 블록을 흐리게 깐다.
     * 위쪽 여백은 로고가 걸쳐 내려오는 만큼 비워 둔다(LOGO_OVERLAP).
     */
    private static final class BoardCard extends JPanel {
        private static final int ARC = 34;
        private static final int SIDE = 28;
        private static final int CELL = 22;
        private static final int PITCH = 26;
        /** 로고가 카드 위쪽에 걸쳐 내려오는 높이. */
        static final int LOGO_OVERLAP = 52;
        /** 윗줄 블록 색: 로고의 블록 색(파랑, 노랑, 보라, 분홍, 초록, 주황)을 판 색과 섞어 흐리게 한다. */
        private static final Color[] TOP_ROW = {new Color(0x86A6F7), new Color(0xF8CF4A), new Color(0xC08FF2),
                new Color(0xF48A9B), new Color(0x7ED39C), new Color(0xFFB45C)};
        private static final Color TOP = new Color(0x2C3166);
        private static final Color BOTTOM = new Color(0x22264F);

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
            // 부드러운 그림자: 조금씩 커지는 반투명 판을 여러 번 겹친다.
            for (int i = 6; i >= 1; i--) {
                g.setColor(new Color(0x24, 0x28, 0x5A, 10));
                g.fill(new RoundRectangle2D.Double(-i + 2, -i + 8, w + i * 2 - 4, h + i * 2 - 4, ARC + i * 2, ARC + i * 2));
            }
            RoundRectangle2D body = new RoundRectangle2D.Double(0, 0, w, h, ARC, ARC);
            g.setPaint(new GradientPaint(0, 0, TOP, 0, h, BOTTOM));
            g.fill(body);

            // 맨 윗줄 블록. 가운데는 로고에 가려 보이지 않는다.
            g.clip(body);
            int cols = (w - 24 + PITCH - CELL) / PITCH;
            int x0 = (w - (cols * PITCH - (PITCH - CELL))) / 2;
            for (int col = 0; col < cols; col++) {
                Color color = Theme.mix(TOP_ROW[col % TOP_ROW.length], TOP, 0.55);
                Theme.paintCandyCell(g, x0 + col * PITCH, 14, CELL, color);
            }
            g.setClip(null);
            g.setStroke(new java.awt.BasicStroke(1.5f));
            g.setColor(new Color(255, 255, 255, 30));
            g.draw(new RoundRectangle2D.Double(0.75, 0.75, w - 1.5, h - 1.5, ARC, ARC));
            g.dispose();
        }
    }

    /**
     * 연보라색 바탕. 가장자리에 흐린 블록을 흩어 놓고, 로고와 보드 카드를 가운데에 겹쳐 놓는다.
     * 로고를 먼저 추가해 카드보다 위에 그려지게 한다(Swing은 먼저 추가한 컴포넌트를 위에 그린다).
     */
    private static final class Backdrop extends JPanel {
        private static final int CELL = 36;
        private static final int MARGIN = 36;
        private static final Color SKY_TOP = new Color(0xF6F5FD);
        private static final Color SKY_BOTTOM = new Color(0xEAE9F8);

        private final JComponent logo;
        private final JComponent card;

        Backdrop(JComponent logo, JComponent card) {
            super(null);
            this.logo = logo;
            this.card = card;
            add(logo);
            add(card);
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
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = Theme.smooth(graphics);
            g.setPaint(new GradientPaint(0, 0, SKY_TOP, 0, getHeight(), SKY_BOTTOM));
            g.fillRect(0, 0, getWidth(), getHeight());
            int right = getWidth();
            int bottom = getHeight();
            paintShape(g, BlockShape.L, 70, 110);
            paintShape(g, BlockShape.T, 80, bottom - 210);
            paintShape(g, BlockShape.S, right - 70 - CELL * 3, 140);
            paintShape(g, BlockShape.SQUARE2, right - 110 - CELL * 2, bottom - 230);
            g.dispose();
        }

        /** 바탕에 섞여 보이도록 블록 색을 바탕색과 섞어 흐리게 그린다. */
        private static void paintShape(Graphics2D g, BlockShape shape, int x, int y) {
            Color color = Theme.mix(Theme.blockColor(shape.getColorId()), SKY_TOP, 0.5);
            for (int r = 0; r < shape.getHeight(); r++) {
                for (int c = 0; c < shape.getWidth(); c++) {
                    if (shape.isFilled(r, c)) {
                        Theme.paintCandyCell(g, x + c * CELL, y + r * CELL, CELL - 4, color);
                    }
                }
            }
        }
    }
}
