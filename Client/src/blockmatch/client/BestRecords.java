package blockmatch.client;

import blockmatch.client.ui.MainFrame;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Properties;

/**
 * 닉네임별 최고 점수. 이 컴퓨터의 사용자 폴더에 파일로 저장해 프로그램을 다시 켜도 남는다.
 * 서버는 게임이 끝나면 기록을 버리므로, 기록은 각자의 클라이언트가 자기 점수만 저장한다.
 * EDT에서만 쓴다.
 *
 * 한 컴퓨터에서 클라이언트를 두 개 띄우면 두 프로그램이 같은 파일을 쓰고, 게임이 끝나는 순간 두 프로그램이 거의 동시에
 * 기록을 저장한다. 그래서 다음 두 가지를 지킨다.
 * <ul>
 *   <li>파일을 읽고 바꾸고 저장하는 동안 잠금 파일(best-scores.properties.lock)을 잡아, 다른 프로그램은 끝날 때까지 기다리게 한다.
 *       잠그지 않으면 두 프로그램이 같은 내용을 읽은 뒤 각자 자기 기록만 더해 저장해서, 나중에 저장한 쪽이 다른 쪽의 기록을 지운다.</li>
 *   <li>임시 파일에 다 쓴 뒤 한 번에 바꿔 넣어, 읽는 쪽이 쓰다 만 파일을 보지 않게 한다.</li>
 * </ul>
 *
 * 저장 위치는 사용자 폴더의 .blockblast-duo/best-scores.properties이고, 시험할 때는
 * 시스템 속성 blockblast.records로 다른 파일을 쓸 수 있다.
 */
public final class BestRecords implements MainFrame.RecordBook {
    /** 기록이 없을 때 돌려주는 값. */
    public static final int NONE = -1;

    /** 같은 프로그램 안에서 여러 BestRecords가 같은 파일 잠금을 동시에 잡지 않도록 막는다. */
    private static final Object LOCAL_LOCK = new Object();

    private final Path file;
    private final Path lockFile;
    private final Properties scores = new Properties();
    /** 바로 전 게임에서 최고 기록을 새로 세운 닉네임. 메인 화면에 NEW 표시를 하는 데 쓴다. */
    private String freshName;

    public BestRecords() {
        this(defaultFile());
    }

    BestRecords(Path file) {
        this.file = file.toAbsolutePath();
        this.lockFile = this.file.resolveSibling(this.file.getFileName() + ".lock");
    }

    /** 이 닉네임의 최고 점수. 없으면 NONE. */
    @Override
    public int best(String nickname) {
        return locked(() -> {
            reload();
            return stored(nickname);
        }, NONE);
    }

    /** 모든 닉네임 중 가장 높은 기록의 닉네임. 기록이 하나도 없으면 null. */
    @Override
    public String topName() {
        return locked(() -> {
            reload();
            String top = null;
            for (String name : scores.stringPropertyNames()) {
                if (top == null || stored(name) > stored(top)) {
                    top = name;
                }
            }
            return top;
        }, null);
    }

    /**
     * 끝난 게임의 점수를 기록한다. 지금까지의 최고 점수보다 높을 때만 바꾸고 파일에 저장한다.
     * 다른 클라이언트가 같은 순간에 저장해도 서로의 기록을 지우지 않도록, 잠금을 잡은 채 파일을 다시 읽고 바꾸고 저장한다.
     *
     * @return 최고 기록을 새로 세웠으면 true
     */
    public boolean record(String nickname, int score) {
        if (score <= 0) {
            return false;
        }
        boolean changed = locked(() -> {
            reload();
            if (score <= stored(nickname)) {
                return false;
            }
            scores.setProperty(nickname, Integer.toString(score));
            save();
            return true;
        }, false);
        if (changed) {
            freshName = nickname;
        }
        return changed;
    }

    /** 바로 전 게임에서 이 닉네임이 최고 기록을 새로 세웠으면 true. */
    @Override
    public boolean isFresh(String nickname) {
        return nickname != null && nickname.equals(freshName);
    }

    /** 새 판이 시작되면(다시 하기 포함) NEW 표시를 지운다. GameSession이 START를 받을 때 부른다. */
    public void clearFresh() {
        freshName = null;
    }

    /** 잠금 안에서 할 파일 작업. */
    private interface FileTask<T> {
        T run() throws IOException;
    }

    /**
     * 잠금 파일을 잡은 채 task를 실행한다. 다른 프로그램이 잡고 있으면 놓을 때까지 기다린다(작업이 짧아 잠깐이다).
     * 파일을 다루지 못하면 안내를 남기고 fallback을 돌려준다.
     */
    private <T> T locked(FileTask<T> task, T fallback) {
        synchronized (LOCAL_LOCK) {
            try {
                Files.createDirectories(file.getParent());
                try (FileChannel channel = FileChannel.open(lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                     FileLock ignored = channel.lock()) {
                    return task.run();
                }
            } catch (IOException e) {
                System.out.println("최고 기록 파일을 다루지 못했습니다: " + e.getMessage());
                return fallback;
            }
        }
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

    /** 파일에 저장된 기록을 다시 읽는다. 파일이 없으면 기록이 없는 것이다. 잠금 안에서만 부른다. */
    private void reload() throws IOException {
        scores.clear();
        if (!Files.exists(file)) {
            return;
        }
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            scores.load(reader);
        } catch (IllegalArgumentException e) {
            System.out.println("최고 기록 파일의 형식이 잘못되었습니다: " + e.getMessage());
            scores.clear();
        }
    }

    /** 임시 파일에 모두 쓴 뒤 기록 파일과 한 번에 바꾼다. 잠금 안에서만 부른다. */
    private void save() throws IOException {
        Path temp = Files.createTempFile(file.getParent(), "best-scores", ".tmp");
        try {
            try (Writer writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                scores.store(writer, "BlockBlast Duo best scores");
            }
            try {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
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
