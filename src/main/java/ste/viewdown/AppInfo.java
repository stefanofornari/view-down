package ste.viewdown;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * Reads basic application metadata (name, version) from the
 * {@code app.properties} classpath resource, which is populated by Maven
 * resource filtering from the project's {@code pom.xml} (see the
 * {@code app.name}/{@code app.version} placeholders).
 */
final class AppInfo {

    private static final String RESOURCE = "/app.properties";
    private static final String DEFAULT_NAME = "view-down";
    private static final String DEFAULT_VERSION = "development";

    private static final Properties PROPERTIES = load();

    private AppInfo() {
    }

    static String name() {
        return PROPERTIES.getProperty("app.name", DEFAULT_NAME);
    }

    static String version() {
        return PROPERTIES.getProperty("app.version", DEFAULT_VERSION);
    }

    private static Properties load() {
        Properties properties = new Properties();
        try (InputStream in = AppInfo.class.getResourceAsStream(RESOURCE)) {
            if (in != null) {
                properties.load(in);
            }
        } catch (IOException e) {
            // fall back to defaults
        }
        return properties;
    }
}
