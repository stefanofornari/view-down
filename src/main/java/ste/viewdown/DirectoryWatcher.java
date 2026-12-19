package ste.viewdown;

import com.sun.nio.file.SensitivityWatchEventModifier;
import java.io.IOException;
import java.nio.file.ClosedWatchServiceException;
import java.nio.file.DirectoryStream;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Reports, on a daemon thread, that entries were created, deleted or modified in a set
 * of directories. Directories of the default file system are watched with a
 * {@link WatchService}; any other directory, or every one when polling is
 * forced, is polled for a changed listing every {@code pollInterval}. Bursts
 * of changes are coalesced: {@code onChange} runs once the directories have
 * been quiet for {@code debounce}.
 */
final class DirectoryWatcher implements AutoCloseable {

    private final Runnable onChange;
    private final Duration debounce;
    private final Duration pollInterval;
    private final boolean forcePolling;
    private final Map<Path, WatchKey> watched = new ConcurrentHashMap<>();
    private final Map<Path, List<String>> polled = new ConcurrentHashMap<>();
    private final WatchService service;
    private final Thread thread;
    private volatile boolean closed;

    DirectoryWatcher(Runnable onChange, Duration debounce, Duration pollInterval) {
        this(onChange, debounce, pollInterval, false);
    }

    DirectoryWatcher(Runnable onChange, Duration debounce, Duration pollInterval, boolean forcePolling) {
        this.onChange = onChange;
        this.debounce = debounce;
        this.pollInterval = pollInterval;
        this.forcePolling = forcePolling;
        this.service = newDefaultService();
        this.thread = Thread.ofPlatform().daemon().name("directory-watcher").start(this::run);
    }

    /** Makes {@code directories} exactly the set being watched; registration is complete on return. */
    synchronized void watch(Set<Path> directories) {
        if (closed) {
            return;
        }
        for (Path stale : new HashSet<>(watched.keySet())) {
            if (!directories.contains(stale) || !watched.get(stale).isValid()) {
                watched.remove(stale).cancel();
            }
        }
        polled.keySet().retainAll(directories);
        for (Path directory : directories) {
            if (!watched.containsKey(directory) && !polled.containsKey(directory)) {
                register(directory);
            }
        }
    }

    @Override
    public synchronized void close() {
        closed = true;
        thread.interrupt();
        try {
            if (service != null) {
                service.close();
            }
        } catch (IOException e) {
            // nothing left to release
        }
        watched.clear();
        polled.clear();
    }

    private static WatchService newDefaultService() {
        try {
            return FileSystems.getDefault().newWatchService();
        } catch (IOException | UnsupportedOperationException e) {
            return null;
        }
    }

    private void register(Path directory) {
        if (!forcePolling && service != null && directory.getFileSystem() == FileSystems.getDefault()) {
            try {
                watched.put(directory, registerNatively(directory));
                return;
            } catch (IOException | UnsupportedOperationException e) {
                // fall through to polling
            }
        }
        polled.put(directory, signature(directory));
    }

    private WatchKey registerNatively(Path directory) throws IOException {
        var kinds = new java.nio.file.WatchEvent.Kind<?>[] {
            StandardWatchEventKinds.ENTRY_CREATE, StandardWatchEventKinds.ENTRY_DELETE,
            StandardWatchEventKinds.ENTRY_MODIFY };
        try {
            return directory.register(service, kinds, SensitivityWatchEventModifier.HIGH);
        } catch (UnsupportedOperationException | IllegalArgumentException e) {
            return directory.register(service, kinds);
        }
    }

    private void run() {
        boolean pending = false;
        while (!closed) {
            try {
                Duration wait = pending ? debounce : pollInterval;
                boolean changed = awaitNativeChange(wait) | pollingChanged();
                if (changed) {
                    pending = true;
                } else if (pending) {
                    pending = false;
                    onChange.run();
                }
            } catch (InterruptedException | ClosedWatchServiceException e) {
                return;
            }
        }
    }

    private boolean awaitNativeChange(Duration wait) throws InterruptedException {
        if (service == null) {
            Thread.sleep(wait);
            return false;
        }
        WatchKey key = service.poll(wait.toMillis(), TimeUnit.MILLISECONDS);
        boolean changed = false;
        while (key != null) {
            changed |= !key.pollEvents().isEmpty();
            if (!key.reset()) {
                changed = true;
            }
            key = service.poll();
        }
        return changed;
    }

    private boolean pollingChanged() {
        boolean changed = false;
        for (Path directory : new ArrayList<>(polled.keySet())) {
            List<String> current = signature(directory);
            if (!current.equals(polled.replace(directory, current))) {
                changed = polled.containsKey(directory) || changed;
            }
        }
        return changed;
    }

    private static String stamp(Path child) {
        try {
            BasicFileAttributes attributes = Files.readAttributes(child, BasicFileAttributes.class);
            return attributes.size() + "/" + attributes.lastModifiedTime().toMillis();
        } catch (IOException | RuntimeException e) {
            return "?";
        }
    }

    private static List<String> signature(Path directory) {
        List<String> names = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(directory)) {
            for (Path child : stream) {
                names.add(child.getFileName() + ":" + stamp(child));
            }
        } catch (IOException | RuntimeException e) {
            // an unreadable or closed file system counts as an empty listing
            return List.of();
        }
        Collections.sort(names);
        return names;
    }
}
