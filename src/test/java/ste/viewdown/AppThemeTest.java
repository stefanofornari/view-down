package ste.viewdown;

import static org.assertj.core.api.BDDAssertions.then;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class AppThemeTest {

    @Test
    void default_theme_is_nord_light() {
        then(AppTheme.DEFAULT).isEqualTo(AppTheme.NORD_LIGHT);
    }

    @Test
    void every_theme_has_a_non_blank_display_name() {
        for (AppTheme theme : AppTheme.values()) {
            then(theme.displayName()).isNotBlank();
        }
    }

    @Test
    void every_theme_has_a_non_blank_user_agent_stylesheet() {
        for (AppTheme theme : AppTheme.values()) {
            then(theme.userAgentStylesheet()).isNotBlank();
        }
    }

    @Test
    void themes_have_distinct_display_names() {
        long distinctNames = Arrays.stream(AppTheme.values())
                .map(AppTheme::displayName)
                .distinct()
                .count();

        then(distinctNames).isEqualTo(AppTheme.values().length);
    }
}
