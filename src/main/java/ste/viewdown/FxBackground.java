package ste.viewdown;

import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javafx.application.Platform;

/**
 * Shared helpers to keep blocking file/index I/O off the JavaFX Application
 * Thread: a small daemon thread pool for the work itself, and a way to hand
 * the result back to the FX thread.
 */
final class FxBackground {

    private static final ExecutorService IO = Executors.newFixedThreadPool(2, runnable -> {
        Thread thread = new Thread(runnable, "view-down-io");
        thread.setDaemon(true);
        return thread;
    });

    private FxBackground() {
    }

    static Executor io() {
        return IO;
    }

    /** Runs {@code action} on the FX thread (immediately if already there); ignored once the toolkit is gone. */
    static void runOnFx(Runnable action) {
        if (Platform.isFxApplicationThread()) {
            action.run();
            return;
        }
        try {
            Platform.runLater(action);
        } catch (IllegalStateException e) {
            // The JavaFX toolkit has already shut down; nothing left to update.
        }
    }
}
