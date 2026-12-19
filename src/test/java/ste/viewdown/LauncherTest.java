package ste.viewdown;

import static org.assertj.core.api.BDDAssertions.then;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import org.junit.jupiter.api.Test;

class LauncherTest {

    @Test
    void launcher_class_is_final() {
        then(Modifier.isFinal(Launcher.class.getModifiers())).isTrue();
    }

    @Test
    void launcher_does_not_extend_javafx_application() {
        then(javafx.application.Application.class.isAssignableFrom(Launcher.class)).isFalse();
    }

    @Test
    void launcher_constructor_is_private() throws NoSuchMethodException {
        Constructor<Launcher> constructor = Launcher.class.getDeclaredConstructor();

        then(Modifier.isPrivate(constructor.getModifiers())).isTrue();
    }
}
