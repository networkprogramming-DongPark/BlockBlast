package blockmatch.client.ui;

import blockmatch.common.GameState;
import blockmatch.common.PlaceResult;
import blockmatch.common.PlayerState;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/**
 * 게임 창. 왼쪽에 내 화면, 오른쪽에 상대 화면을 나란히 두고 가운데에 남은 시간과 버튼을 둔다.
 * 두 화면 모두 플레이어 정보, 보드, 블록 트레이를 보여 준다. 채팅은 가운데 아래의 버튼으로 열고 닫는 패널이다.
 * 창 크기는 바뀌지 않고, 채팅을 열면 그 폭만큼 게임 화면이 줄어들어 가려지는 곳 없이 모두 보인다.
 * 내 트레이의 블록을 끌어 내 보드에 놓을 수 있다. 놓는 요청은 서버로 보내고, 서버가 보낸 상태로 두 보드를 다시 그린다.
 */
public final class GameFrame extends JFrame {
    /** 화면용 GameState에서는 0번이 항상 나, 1번이 상대다. 서버 번호와의 변환은 GameSession이 한다. */
    private static final int MY_PLAYER = 0;
    private static final int OPPONENT_PLAYER = 1;

    private static final int MARGIN = 24;
    private static final Color MY_AVATAR = new Color(0x7F9AE8);
    private static final Color OPPONENT_AVATAR = new Color(0xE59AA6);

    /** 자주 쓰는 문구. 누르면 바로 채팅으로 보낸다. */
    private static final String[] QUICK_PHRASES = {"블록을 빨리 놔주세요", "잘하시네요!", "잠깐만 기다려 주세요"};

    /** 블록 배치 요청을 서버로 보낸다. 보냈으면 true. */
    public interface PlaceSender {
        boolean send(int handIndex, int row, int col);
    }

    private final ChatPanel chatPanel = new ChatPanel();
    private final PlayerState me;
    private final PlayerState opponent;
    private final PlayerInfoPanel myInfo;
    private final PlayerInfoPanel opponentInfo;
    private final BoardPanel myBoard;
    private final BoardPanel opponentBoard;
    private final BlockTrayPanel myTray;
    private final BlockTrayPanel opponentTray;
    private final PlayerColumn opponentColumn;
    private final IconButton emoticonButton = new IconButton(IconButton.Kind.EMOTICON, "이모티콘과 빠른 문구");
    private final IconButton chatButton = new IconButton(IconButton.Kind.CHAT, "채팅 열기/닫기");
    private final IconButton soundButton = new IconButton(IconButton.Kind.SOUND, "소리 끄기");
    private final IconButton exitButton = new IconButton(IconButton.Kind.EXIT, "메인 화면으로 나가기");
    private final MatchStatusPanel status = new MatchStatusPanel(emoticonButton, chatButton, soundButton,
            exitButton);
    private PlaceSender placeSender = (handIndex, row, col) -> false;
    /** 다시 하기 요청을 서버로 보낸다. 보냈으면 true. */
    private BooleanSupplier rematchSender = () -> false;
    /** 게임이 끝나면 게임 화면 위에 덮어 그리는 WIN/LOSE 화면. 새 게임이 시작되면 닫는다. */
    private final ResultOverlay resultOverlay = new ResultOverlay();
    /** 게임 시작 전의 3, 2, 1 연출. */
    private final CountdownOverlay countdownOverlay = new CountdownOverlay();
    /** 채팅창과 그 둘레 여백. 채팅창과 함께 보이고 숨는다. */
    private final JPanel chatSlot = new JPanel(new BorderLayout());
    /** 카운트다운 중에는 블록을 놓지 않는다. */
    private boolean countingDown;
    /** START를 받은 뒤부터 GAMEOVER를 받기 전까지 true. */
    private boolean playing;
    /** GAMEOVER를 받은 뒤에는 블록을 놓지 않는다. */
    private boolean gameOver;
    /** 채팅창이 닫힌 동안 도착한 상대 채팅 수. 다시 열면 0으로 돌아간다. */
    private int unreadCount;
    /** 창의 닫기 버튼을 눌렀을 때 할 일. ClientApp이 메인 화면으로 돌아가도록 연결한다. */
    private Runnable onClose = () -> { };

    public GameFrame(GameState state) {
        super("BlockBlast Duo");
        // 닫기 버튼을 눌러도 프로그램을 끝내지 않고 onClose로 메인 화면에 돌아간다.
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                onClose.run();
            }
        });

        me = state.getPlayer(MY_PLAYER);
        opponent = state.getPlayer(OPPONENT_PLAYER);
        myInfo = new PlayerInfoPanel(me.getName(), true, MY_AVATAR);
        opponentInfo = new PlayerInfoPanel(opponent.getName(), false, OPPONENT_AVATAR);
        myBoard = new BoardPanel(me.getBoard());
        opponentBoard = new BoardPanel(opponent.getBoard());
        myTray = new BlockTrayPanel(me, true);
        opponentTray = new BlockTrayPanel(opponent, false);

        PlayerColumn myColumn = new PlayerColumn(myInfo, "내 보드", Theme.TEXT, myBoard, myTray);
        myColumn.setStatus("블록을 끌어 놓으세요", Theme.MUTED);
        opponentColumn = new PlayerColumn(opponentInfo, "상대 보드", Theme.MUTED, opponentBoard, opponentTray);
        opponentColumn.setStatus("대기 중", Theme.MUTED);

        chatButton.addActionListener(event -> toggleChat());
        exitButton.addActionListener(event -> confirmExit());
        soundButton.addActionListener(event -> {
            SoundManager.setMuted(!SoundManager.isMuted());
            showSoundState();
        });
        showSoundState();
        JPopupMenu emoticonMenu = createEmoticonMenu();
        emoticonButton.addActionListener(event -> {
            // 채팅 버튼의 가운데에 맞춰 버튼 위쪽에 연다.
            Dimension size = emoticonMenu.getPreferredSize();
            int center = chatButton.getX() - emoticonButton.getX() + chatButton.getWidth() / 2;
            emoticonMenu.show(emoticonButton, center - size.width / 2, -size.height - 8);
        });

        // 결과 화면이 창 가장자리까지 덮도록, 여백은 겹쳐 두는 층의 안쪽(게임 화면)에 둔다.
        JPanel game = new JPanel(new BorderLayout());
        game.setOpaque(false);
        game.setBorder(BorderFactory.createEmptyBorder(MARGIN, MARGIN, MARGIN, MARGIN));
        game.add(new PlayArea(myColumn, status, opponentColumn));
        chatSlot.setOpaque(false);
        chatSlot.setBorder(BorderFactory.createEmptyBorder(MARGIN, 0, MARGIN, MARGIN));
        chatSlot.add(chatPanel);
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(Theme.BACKGROUND);
        root.add(stack(game, countdownOverlay, resultOverlay), BorderLayout.CENTER);
        root.add(chatSlot, BorderLayout.EAST);
        setContentPane(root);
        new BlockDragHandler(this, me, myTray, myBoard, this::requestPlace);

        // 창 크기는 채팅창 없이 게임 화면만으로 정한다. 채팅창은 닫힌 채로 시작한다.
        chatPanel.setVisible(false);
        chatSlot.setVisible(false);
        pack();
        setMinimumSize(getSize());
        SoundManager.preload();
        BoardEffects.warmUp();
        ClearBanner.warmUp();
    }

    /** 음소거는 게임 창을 새로 열어도 유지되므로, 버튼 모양을 지금 상태에 맞춘다. */
    private void showSoundState() {
        boolean muted = SoundManager.isMuted();
        soundButton.setKind(muted ? IconButton.Kind.MUTED : IconButton.Kind.SOUND, muted ? "소리 켜기" : "소리 끄기");
    }

    /** 메인 화면으로 돌아가면 창이 닫히므로 배경음악도 멈춘다. */
    @Override
    public void dispose() {
        SoundManager.stopMusic();
        super.dispose();
    }

    /**
     * 블록이 놓였을 때의 효과와 효과음. 줄을 지웠으면 놓은 플레이어의 보드에서 블록이 부서진다.
     * 게임 상태는 바꾸지 않는다. EDT에서 호출해야 한다.
     *
     * @param player 화면 번호. 0은 나, 1은 상대
     * @param combo  연속으로 줄을 지운 배치 횟수
     */
    public void showPlaced(int player, int combo, PlaceResult result) {
        boolean mine = player == MY_PLAYER;
        float gain = mine ? 0f : EffectConfig.OPPONENT_SOUND_GAIN;
        SoundManager.play(SoundManager.Sound.PLACE, gain, 0);
        if (mine) {
            status.showGain(result.gained(), result.lineCount(), combo);
        }
        if (result.lineCount() == 0) {
            return;
        }
        // 내 점수와 콤보는 가운데 연출이 보여 주고 상대 것은 보여 주지 않으므로, 보드 위에는 글자를 띄우지 않는다.
        (mine ? myBoard : opponentBoard).playClear(result, combo, false);
        SoundManager.play(SoundManager.Sound.BURST, gain, EffectConfig.FLASH_MILLIS);
        if (result.lineCount() >= 2) {
            SoundManager.Sound more = result.lineCount() >= 3 ? SoundManager.Sound.MULTI3 : SoundManager.Sound.MULTI;
            SoundManager.play(more, gain, EffectConfig.FLASH_MILLIS + 60);
        }
    }

    /** 서버 접속 상태 같은 안내 문구를 채팅 영역에 남긴다. EDT에서 호출해야 한다. */
    public void showMessage(String message) {
        chatPanel.appendNotice(message);
    }

    /** 받은 채팅을 표시한다. 이모티콘은 보낸 사람의 점수 옆에도 잠시 보여 주고, 채팅창이 닫혀 있으면 말도 말풍선으로 보여 준다. EDT에서 호출해야 한다. */
    public void showChat(String name, String text) {
        boolean mine = name.equals(me.getName());
        chatPanel.appendChat(name, text, mine);
        Emoticon emoticon = Emoticon.of(text);
        if (emoticon != null) {
            (mine ? myInfo : opponentInfo).showEmoticon(emoticon);
        } else if (!chatPanel.isVisible()) {
            (mine ? myInfo : opponentInfo).showSpeech(text);
        }
        if (!chatPanel.isVisible() && !mine) {
            unreadCount++;
            chatButton.setBadge(unreadCount);
        }
    }

    /** 상대가 나갔거나 다시 들어왔음을 표시한다. EDT에서 호출해야 한다. */
    public void showOpponentPresence(String name, boolean present) {
        opponentInfo.setNickname(name, false);
        if (present) {
            opponentColumn.setStatus("● 플레이 중", Theme.GREEN);
            status.showNotice(name + "님이 들어왔어요");
        } else {
            opponentColumn.setStatus("접속 종료", Theme.RED);
            status.showNotice(name + "님이 나갔어요");
            if (resultOverlay.isVisible()) {
                resultOverlay.showOpponentLeft();
            }
        }
    }

    /** 창의 닫기 버튼을 눌렀을 때 할 일을 연결한다. */
    public void setOnClose(Runnable action) {
        onClose = action;
    }

    /** 결과 화면의 다시 게임하기를 눌렀을 때 서버로 보내는 동작을 연결한다. 보냈으면 true를 돌려줘야 한다. */
    public void setRematchSender(BooleanSupplier sender) {
        rematchSender = sender;
    }

    /** 블록 배치 요청을 서버로 보내는 동작을 연결한다. */
    public void setPlaceSender(PlaceSender sender) {
        placeSender = sender;
    }

    /** 입력한 채팅을 서버로 보내는 동작을 연결한다. 보냈으면 true를 돌려줘야 한다. */
    public void setChatSender(Predicate<String> sender) {
        chatPanel.setSender(sender);
    }

    /** START로 받은 두 플레이어의 닉네임을 표시한다. EDT에서 호출해야 한다. */
    public void setPlayerNames(String myName, String opponentName) {
        myInfo.setNickname(myName, true);
        opponentInfo.setNickname(opponentName, false);
    }

    /**
     * START를 받으면 3, 2, 1을 센 뒤 남은 시간 표시와 게임 곡을 시작한다. 다시 들어온 경우에는 countdown이 0이라
     * 바로 남은 시간부터 센다. 다시 하기로 새 게임이 시작된 경우에는 결과 화면을 닫는다. EDT에서 호출해야 한다.
     */
    public void startGame(int seconds, int countdown) {
        if (resultOverlay.isVisible()) {
            resultOverlay.close();
            showMessage("새 게임을 시작합니다.");
        }
        playing = true;
        gameOver = false;
        opponentColumn.setStatus("● 플레이 중", Theme.GREEN);
        countingDown = countdown > 0;
        if (!countingDown) {
            countdownOverlay.cancel();
            beginMatch(seconds);
            return;
        }
        // 세는 소리가 잘 들리도록 음악을 멈추고, 시계는 제한 시간을 보여 준 채 기다린다.
        SoundManager.stopMusic();
        status.showReady(seconds);
        countdownOverlay.start(countdown, () -> beginMatch(seconds));
    }

    private void beginMatch(int seconds) {
        countingDown = false;
        status.startCountdown(seconds);
        SoundManager.startMusic(seconds);
    }

    /**
     * 게임이 끝났음을 표시한다. 시계를 멈추고 자세한 내용은 채팅 영역에 남기며, 이후에는 블록을 놓을 수 없다.
     * 큰 결과 글자와 버튼은 showResult가 게임 화면 위에 띄운다.
     * EDT에서 호출해야 한다.
     *
     * @param win 이겼으면 true, 졌으면 false, 무승부면 null
     * @param timeUp 제한 시간이 끝나서 끝났으면 true
     */
    public void showGameOver(Boolean win, String detail, boolean timeUp) {
        playing = false;
        gameOver = true;
        countingDown = false;
        countdownOverlay.cancel();
        // 승리·패배 효과음이 잘 들리도록 배경음악을 멈춘다.
        SoundManager.stopMusic();
        opponentColumn.setStatus("게임 종료", Theme.MUTED);
        // 큰 결과 글자는 결과 화면(ResultOverlay)이 보여 주므로, 가운데 영역은 시계만 멈추고 글자는 비워 둔다.
        status.showResult(" ", win, timeUp);
        showMessage(detail);
    }

    /**
     * 새 창을 띄우지 않고 게임 화면 위에 WIN, LOSE, DRAW와 효과를 덮어 그린다. 아래에는 결과 설명과
     * 다시 게임하기, 메인으로 돌아가기 버튼이 있다. 상대가 이미 나가 있으면 처음부터 다시 하기를 누를 수 없다.
     * 채팅창은 가리지 않으므로 결과를 보면서 채팅할 수 있다. EDT에서 호출해야 한다.
     *
     * @param win 이겼으면 true, 졌으면 false, 무승부면 null
     * @param opponentPresent 상대가 지금 접속해 있으면 true
     * @param onMain 메인으로 돌아가기를 누르면 부른다.
     */
    public void showResult(Boolean win, String detail, String scores, boolean opponentPresent, Runnable onMain) {
        ResultOverlay.Mood mood = win == null ? ResultOverlay.Mood.DRAW
                : win ? ResultOverlay.Mood.WIN : ResultOverlay.Mood.LOSE;
        resultOverlay.open(mood, detail, scores, rematchSender, onMain);
        if (!opponentPresent) {
            resultOverlay.showOpponentLeft();
        }
        if (mood == ResultOverlay.Mood.WIN) {
            SoundManager.play(SoundManager.Sound.VICTORY, 0f, 120);
        } else if (mood == ResultOverlay.Mood.LOSE) {
            SoundManager.play(SoundManager.Sound.DEFEAT, 0f, 200);
        }
    }

    /**
     * 서버가 알려 준 다시 하기 요청을 결과 화면에 표시한다. 내가 눌렀으면 상대를 기다린다고, 상대가 눌렀으면
     * 한 판 더 하자는 문구를 보여 준다. EDT에서 호출해야 한다.
     */
    public void showRematchRequest(String name) {
        if (!resultOverlay.isVisible()) {
            return;
        }
        if (name.equals(me.getName())) {
            resultOverlay.showWaiting();
        } else {
            resultOverlay.showInvite(name);
            status.showNotice(name + "님: 한판 더해요!");
        }
    }

    /** GameState가 바뀐 뒤 두 플레이어의 점수, 보드, 트레이를 다시 그린다. EDT에서 호출해야 한다. */
    public void refresh() {
        myInfo.setScore(me.getScore());
        opponentInfo.setScore(opponent.getScore());
        int turn = status.showScores(me.getScore(), opponent.getScore());
        // 역전 글자는 점수 막대가 보여 주고, 여기서는 효과음만 낸다.
        if (turn != 0 && !gameOver) {
            SoundManager.play(turn > 0 ? SoundManager.Sound.TURN_UP : SoundManager.Sound.TURN_DOWN, 0f, 0);
        }
        myBoard.repaint();
        opponentBoard.repaint();
        myTray.repaint();
        opponentTray.repaint();
    }

    /** 게임 화면, 카운트다운, 결과 화면을 같은 자리에 겹쳐 둔다. 뒤에 준 것이 위에 온다. */
    private static JLayeredPane stack(Component game, Component countdown, Component result) {
        JLayeredPane layers = new JLayeredPane() {
            @Override
            public void doLayout() {
                for (Component child : getComponents()) {
                    child.setBounds(0, 0, getWidth(), getHeight());
                }
            }

            @Override
            public Dimension getPreferredSize() {
                return game.getPreferredSize();
            }
        };
        layers.add(game, JLayeredPane.DEFAULT_LAYER);
        layers.add(countdown, JLayeredPane.PALETTE_LAYER);
        layers.add(result, JLayeredPane.MODAL_LAYER);
        return layers;
    }

    private boolean requestPlace(int handIndex, int row, int col) {
        if (countingDown) {
            return true;
        }
        if (gameOver) {
            showMessage("게임이 끝나 더 이상 블록을 놓을 수 없습니다.");
            return true;
        }
        if (placeSender.send(handIndex, row, col)) {
            return true;
        }
        showMessage("서버에 연결되어 있지 않아 블록을 놓을 수 없습니다.");
        status.showNotice("서버에 연결되어 있지 않아요");
        return false;
    }

    /** 게임 중에는 실수로 나가지 않도록 한 번 더 묻는다. */
    private void confirmExit() {
        if (!playing || GameDialog.ask(this, "나가기", "게임에서 나갈까요?",
                "진행 중인 게임을 두고 메인 화면으로 돌아갑니다.", "나가기", "계속하기")) {
            onClose.run();
        }
    }

    /**
     * 채팅창을 열거나 닫는다. 창 크기는 그대로이고, 채팅창이 차지하는 폭만큼 게임 화면이 줄었다 늘어난다.
     */
    private void toggleChat() {
        boolean show = !chatPanel.isVisible();
        chatPanel.setVisible(show);
        chatSlot.setVisible(show);
        chatButton.setActive(show);
        revalidate();
        if (show) {
            // 채팅창에서 전부 읽을 수 있고, 화면이 좁아지면 말풍선은 잘리므로 지운다.
            myInfo.clearSpeech();
            opponentInfo.clearSpeech();
            unreadCount = 0;
            chatButton.setBadge(0);
            chatPanel.focusInput();
        }
    }

    /** 위쪽에 이모티콘 버튼 4개, 아래쪽에 빠른 문구 버튼 3개를 둔 팝업. 누르면 바로 채팅으로 보내고 닫힌다. */
    private JPopupMenu createEmoticonMenu() {
        JPopupMenu menu = new JPopupMenu();
        menu.setBackground(Theme.CARD);
        menu.setBorder(BorderFactory.createLineBorder(Theme.CARD_BORDER));

        JPanel faces = new JPanel(new GridLayout(1, 0, 6, 0));
        faces.setOpaque(false);
        for (Emoticon emoticon : Emoticon.values()) {
            JButton button = quickButton(menu, emoticon.text(), "");
            button.setIcon(emoticon.icon(28));
            button.setToolTipText(emoticon.label());
            button.getAccessibleContext().setAccessibleName(emoticon.label());
            faces.add(button);
        }

        JPanel phrases = new JPanel(new GridLayout(0, 1, 0, 6));
        phrases.setOpaque(false);
        for (String phrase : QUICK_PHRASES) {
            phrases.add(quickButton(menu, phrase, phrase));
        }

        JPanel content = new JPanel(new BorderLayout(0, 8));
        content.setOpaque(false);
        content.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        content.add(faces, BorderLayout.NORTH);
        content.add(phrases, BorderLayout.CENTER);
        menu.add(content);
        return menu;
    }

    private JButton quickButton(JPopupMenu menu, String message, String label) {
        RoundButton button = new RoundButton(label, false);
        button.setFocusable(false);
        button.addActionListener(event -> {
            menu.setVisible(false);
            chatPanel.send(message);
        });
        return button;
    }
}
