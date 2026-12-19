package ste.viewdown;

/**
 * Plain (non-{@code Application}) entry point used when launching the app
 * from a bare classpath (e.g. {@code java -cp lib/* ...}, as done by the
 * distribution's start script). Some JDK launchers refuse to run a main
 * class that directly extends {@link javafx.application.Application} unless
 * the JavaFX modules are on the module path; delegating to {@link MainApp}
 * from a separate class avoids that check.
 */
public final class Launcher {

    private Launcher() {
    }

    public static void main(String[] args) {
        MainApp.main(args);
    }
}
