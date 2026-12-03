package blockmatch.client.ui;

import blockmatch.common.BlockShape;
import blockmatch.common.GameConfig;
import blockmatch.common.Protocol;

import javax.swing.BorderFactory;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.geom.RoundRectangle2D;

/**
 * 메인 화면. 게임 이름을 크게 보여 주고, 닉네임을 입력받아 게임을 시작한다.
 * 게임 이름 아래에는 최고 기록 판(TrophyBanner)이 있다. 입력한 닉네임의 최고 기록을, 비어 있으면 이 컴퓨터의 가장 높은 기록을 보여 준다.
 * 입력 판은 게임 보드처럼 남색 바탕에 빈 칸 무늬를 깔고 맨 윗줄을 블록으로 채웠으며, 시작 버튼도 블록 모양이다.
 * 게임이 끝나거나 접속에 실패하면 이 화면으로 돌아오고, 그 이유를 아래쪽 안내 줄에 표시한다.
 */
public final class MainFrame extends JFrame {
    /** 안내 문구가 이 폭(px)을 넘으면 다음 줄로 넘긴다. */
    private static final int STATUS_WIDTH = 270;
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

        JLabel title = label("BlockBlast Duo", Font.BOLD, 50f, Theme.TEXT);
        JLabel subtitle = label("1:1 실시간 대전", Font.PLAIN, 16f, Theme.MUTED);
        JLabel nicknameLabel = label("닉네임", Font.BOLD, 15f, Color.WHITE);

        nickname.setText(initialNickname == null ? "" : initialNickname);
        nickname.setHorizontalAlignment(SwingConstants.CENTER);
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
        c.insets = new Insets(0, 0, 8, 0);
        card.add(nicknameLabel, c);
        card.add(nickname, c);
        c.insets = new Insets(14, 0, 12, 0);
        card.add(startButton, c);
        c.insets = new Insets(0, 0, 0, 0);
        card.add(status, c);

        JPanel content = new Backdrop();
        GridBagConstraints row = new GridBagConstraints();
        row.gridx = 0;
        content.add(title, row);
        row.insets = new Insets(4, 0, 22, 0);
        content.add(subtitle, row);
        row.insets = new Insets(0, 0, 18, 0);
        content.add(trophy, row);
        row.insets = new Insets(0, 0, 0, 0);
        content.add(card, row);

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

    private static JLabel label(String text, int style, float size, Color color) {
        JLabel label = new JLabel(text, SwingConstants.CENTER);
        label.setFont(Theme.font(style, size));
        label.setForeground(color);
        return label;
    }

    /**
     * 게임 보드처럼 생긴 입력 판. 남색 바탕에 보드의 빈 칸 무늬를 옅게 깔고, 맨 윗줄은 여러 색 블록으로 채워
     * 곧 지워질 한 줄처럼 보이게 한다. 칸 수는 판 크기에 맞춰 정하고, 남는 폭은 양쪽에 똑같이 나눈다.
     */
    private static final class BoardCard extends JPanel {
        private static final int PITCH = 26;
        private static final int CELL = 22;
        private static final int PAD = 14;
        private static final int ARC = 30;
        private static final int SHADOW = 6;
        /** 윗줄 블록의 색 순서(BlockShape 색상 번호). */
        private static final int[] TOP_ROW = {1, 2, 3, 4, 5, 6};

        BoardCard() {
            super(new GridBagLayout());
            setOpaque(false);
            // 위쪽은 블록 한 줄과 그 아래 여백만큼 비운다.
            setBorder(BorderFactory.createEmptyBorder(PAD + PITCH + 20, 46, 26 + SHADOW, 46));
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = Theme.smooth(graphics);
            int w = getWidth();
            int h = getHeight() - SHADOW;
            g.setColor(new Color(0x1B, 0x21, 0x4A, 70));
            g.fill(new RoundRectangle2D.Double(0, SHADOW, w, h, ARC, ARC));
            RoundRectangle2D body = new RoundRectangle2D.Double(0, 0, w, h, ARC, ARC);
            g.setColor(Theme.BOARD);
            g.fill(body);

            g.clip(body);
            int cols = (w - PAD * 2 + PITCH - CELL) / PITCH;
            int rows = (h - PAD * 2 + PITCH - CELL) / PITCH;
            int x0 = (w - (cols * PITCH - (PITCH - CELL))) / 2;
            int y0 = (h - (rows * PITCH - (PITCH - CELL))) / 2;
            Color empty = Theme.mix(Theme.BOARD, Theme.EMPTY_CELL, 0.45);
            for (int r = 0; r < rows; r++) {
                for (int c = 0; c < cols; c++) {
                    int x = x0 + c * PITCH;
                    int y = y0 + r * PITCH;
                    if (r == 0) {
                        Theme.paintBlockCell(g, x, y, CELL, Theme.blockColor(TOP_ROW[c % TOP_ROW.length]));
                    } else {
                        g.setColor(empty);
                        g.fill(new RoundRectangle2D.Double(x, y, CELL, CELL, 5, 5));
                    }
                }
            }
            g.setClip(null);
            g.setColor(Theme.mix(Theme.BOARD, Color.WHITE, 0.12));
            g.draw(new RoundRectangle2D.Double(0.5, 0.5, w - 1, h - 1, ARC, ARC));
            g.dispose();
        }
    }

    /** 가장자리에 블록을 흩어 놓은 바탕. */
    private static final class Backdrop extends JPanel {
        private static final int CELL = 38;

        Backdrop() {
            super(new GridBagLayout());
            setBackground(Theme.BACKGROUND);
            setPreferredSize(new Dimension(920, 700));
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = Theme.smooth(graphics);
            int right = getWidth();
            int bottom = getHeight();
            paintShape(g, BlockShape.L, 48, 56);
            paintShape(g, BlockShape.SQUARE2, 64, bottom / 2 - 10);
            paintShape(g, BlockShape.T, 40, bottom - 132);
            paintShape(g, BlockShape.S, right - 40 - CELL * 3, 60);
            paintShape(g, BlockShape.LINE3_V, right - 72 - CELL, bottom / 2 - 50);
            paintShape(g, BlockShape.LINE4_H, right - 40 - CELL * 4, bottom - 92);
            g.dispose();
        }

        private static void paintShape(Graphics2D g, BlockShape shape, int x, int y) {
            for (int r = 0; r < shape.getHeight(); r++) {
                for (int c = 0; c < shape.getWidth(); c++) {
                    if (shape.isFilled(r, c)) {
                        Theme.paintBlockCell(g, x + c * CELL, y + r * CELL, CELL - 3, Theme.blockColor(shape.getColorId()));
                    }
                }
            }
        }
    }
}
