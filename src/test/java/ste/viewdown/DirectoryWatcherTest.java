package ste.viewdown;

import static org.assertj.core.api.BDDAssertions.then;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DirectoryWatcherTest {

    private static final Duration DEBOUNCE = Duration.ofMillis(100);
    private static final Duration POLL = Duration.ofMillis(50);

    @TempDir
    Path tempDir;

    private final AtomicInteger changes = new AtomicInteger();
    private DirectoryWatcher watcher;

    @AfterEach
    void close_watcher() {
        if (watcher != null) {
            watcher.close();
        }
    }

    @Test
    void reports_a_file_created_in_a_watched_directory() throws Exception {
        watcher = new DirectoryWatcher(changes::incrementAndGet, DEBOUNCE, POLL, false);
        watcher.watch(Set.of(tempDir));

        Files.createFile(tempDir.resolve("new.md"));

        awaitChanges(1);
    }

    @Test
    void reports_a_file_deleted_from_a_watched_directory() throws Exception {
        Path file = Files.createFile(tempDir.resolve("old.md"));
        watcher = new DirectoryWatcher(changes::incrementAndGet, DEBOUNCE, POLL, false);
        watcher.watch(Set.of(tempDir));

        Files.delete(file);

        awaitChanges(1);
    }

    @Test
    void reports_a_file_modified_in_a_watched_directory() throws Exception {
        Path file = Files.writeString(tempDir.resolve("doc.md"), "one");
        watcher = new DirectoryWatcher(changes::incrementAndGet, DEBOUNCE, POLL, false);
        watcher.watch(Set.of(tempDir));

        Files.writeString(file, "two, longer");

        awaitChanges(1);
    }

    @Test
    void reports_a_modification_by_polling() throws Exception {
        Path file = Files.writeString(tempDir.resolve("doc.md"), "one");
        watcher = new DirectoryWatcher(changes::incrementAndGet, DEBOUNCE, POLL, true);
        watcher.watch(Set.of(tempDir));

        Files.writeString(file, "two, longer");

        awaitChanges(1);
    }

    @Test
    void reports_changes_by_polling_when_native_watching_is_unavailable() throws Exception {
        Path file = Files.createFile(tempDir.resolve("old.md"));
        watcher = new DirectoryWatcher(changes::incrementAndGet, DEBOUNCE, POLL, true);
        watcher.watch(Set.of(tempDir));

        Files.delete(file);

        awaitChanges(1);
    }

    @Test
    void a_burst_of_changes_is_reported_once() throws Exception {
        watcher = new DirectoryWatcher(changes::incrementAndGet, Duration.ofMillis(500), POLL, true);
        watcher.watch(Set.of(tempDir));

        for (int i = 0; i < 10; i++) {
            Files.createFile(tempDir.resolve("file" + i + ".md"));
        }

        awaitChanges(1);
        Thread.sleep(1000);
        then(changes.get()).isEqualTo(1);
    }

    @Test
    void directories_no_longer_listed_are_not_watched_any_more() throws Exception {
        watcher = new DirectoryWatcher(changes::incrementAndGet, DEBOUNCE, POLL, true);
        watcher.watch(Set.of(tempDir));
        watcher.watch(Set.of());

        Files.createFile(tempDir.resolve("ignored.md"));

        Thread.sleep(500);
        then(changes.get()).isZero();
    }

    @Test
    void nothing_is_reported_after_close() throws Exception {
        watcher = new DirectoryWatcher(changes::incrementAndGet, DEBOUNCE, POLL, false);
        watcher.watch(Set.of(tempDir));
        watcher.close();

        Files.createFile(tempDir.resolve("late.md"));

        Thread.sleep(500);
        then(changes.get()).isZero();
    }

    private void awaitChanges(int expected) throws IOException, InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        while (changes.get() < expected && System.nanoTime() < deadline) {
            Thread.sleep(20);
        }
        then(changes.get()).isGreaterThanOrEqualTo(expected);
    }
}
