package blockmatch.client;

import blockmatch.client.ui.MainFrame;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * 닉네임별 최고 점수. 이 컴퓨터의 사용자 폴더에 파일로 저장해 프로그램을 다시 켜도 남는다.
 * 서버는 게임이 끝나면 기록을 버리므로, 기록은 각자의 클라이언트가 자기 점수만 저장한다.
 * EDT에서만 쓴다.
 *
 * 한 컴퓨터에서 클라이언트를 두 개 띄우면 두 프로그램이 같은 파일을 쓴다. 그래서 기록을 읽거나 저장하기 전에
 * 매번 파일을 다시 읽는다. 처음에 읽어 둔 값만 쓰면 나중에 저장한 쪽이 다른 쪽의 기록을 지워 버리기 때문이다.
 *
 * 저장 위치는 사용자 폴더의 .blockblast-duo/best-scores.properties이고, 시험할 때는
 * 시스템 속성 blockblast.records로 다른 파일을 쓸 수 있다.
 */
public final class BestRecords implements MainFrame.RecordBook {
    /** 기록이 없을 때 돌려주는 값. */
    public static final int NONE = -1;

    private final Path file;
    private final Properties scores = new Properties();
    /** 바로 전 게임에서 최고 기록을 새로 세운 닉네임. 메인 화면에 NEW 표시를 하는 데 쓴다. */
    private String freshName;

    public BestRecords() {
        this(defaultFile());
    }

    BestRecords(Path file) {
        this.file = file;
    }

    /** 이 닉네임의 최고 점수. 없으면 NONE. */
    @Override
    public int best(String nickname) {
        reload();
        return stored(nickname);
    }

    /** 이미 읽어 둔 값에서 찾는다. */
    private int stored(String nickname) {
        if (nickname == null) {
            return NONE;
        }
        String value = scores.getProperty(nickname);
        if (value == null) {
            return NONE;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return NONE;
        }
    }

    /** 모든 닉네임 중 가장 높은 기록의 닉네임. 기록이 하나도 없으면 null. */
    @Override
    public String topName() {
        reload();
        String top = null;
        for (String name : scores.stringPropertyNames()) {
            if (top == null || stored(name) > stored(top)) {
                top = name;
            }
        }
        return top;
    }

    /**
     * 끝난 게임의 점수를 기록한다. 지금까지의 최고 점수보다 높을 때만 바꾸고 파일에 저장한다.
     *
     * @return 최고 기록을 새로 세웠으면 true
     */
    public boolean record(String nickname, int score) {
        // 다른 클라이언트가 그사이 저장한 기록을 지우지 않도록 파일을 다시 읽은 뒤 바꾼다.
        if (score <= 0 || score <= best(nickname)) {
            return false;
        }
        scores.setProperty(nickname, Integer.toString(score));
        freshName = nickname;
        save();
        return true;
    }

    /** 바로 전 게임에서 이 닉네임이 최고 기록을 새로 세웠으면 true. */
    @Override
    public boolean isFresh(String nickname) {
        return nickname != null && nickname.equals(freshName);
    }

    /** 새 게임을 시작하면 NEW 표시를 지운다. */
    public void clearFresh() {
        freshName = null;
    }

    /** 파일에 저장된 기록을 다시 읽는다. 파일이 없으면 기록이 없는 것이다. */
    private void reload() {
        scores.clear();
        if (!Files.exists(file)) {
            return;
        }
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            scores.load(reader);
        } catch (IOException | IllegalArgumentException e) {
            System.out.println("최고 기록을 읽지 못했습니다: " + e.getMessage());
        }
    }

    private void save() {
        try {
            Files.createDirectories(file.getParent());
            try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                scores.store(writer, "BlockBlast Duo best scores");
            }
        } catch (IOException e) {
            System.out.println("최고 기록을 저장하지 못했습니다: " + e.getMessage());
        }
    }

    private static Path defaultFile() {
        String custom = System.getProperty("blockblast.records");
        if (custom != null && !custom.isBlank()) {
            return Path.of(custom);
        }
        return Path.of(System.getProperty("user.home"), ".blockblast-duo", "best-scores.properties");
    }
}
