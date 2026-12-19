package ste.viewdown;

import atlantafx.base.theme.CupertinoDark;
import atlantafx.base.theme.CupertinoLight;
import atlantafx.base.theme.Dracula;
import atlantafx.base.theme.NordDark;
import atlantafx.base.theme.NordLight;
import atlantafx.base.theme.PrimerDark;
import atlantafx.base.theme.PrimerLight;
import atlantafx.base.theme.Theme;

/**
 * The AtlantaFX look and feels the application can be switched between at
 * runtime via {@code File > Theme}.
 */
public enum AppTheme {

    PRIMER_LIGHT(new PrimerLight()),
    PRIMER_DARK(new PrimerDark()),
    NORD_LIGHT(new NordLight()),
    NORD_DARK(new NordDark()),
    CUPERTINO_LIGHT(new CupertinoLight()),
    CUPERTINO_DARK(new CupertinoDark()),
    DRACULA(new Dracula());

    static final AppTheme DEFAULT = NORD_LIGHT;

    private final Theme theme;

    AppTheme(Theme theme) {
        this.theme = theme;
    }

    String displayName() {
        return theme.getName();
    }

    String userAgentStylesheet() {
        return theme.getUserAgentStylesheet();
    }
}
