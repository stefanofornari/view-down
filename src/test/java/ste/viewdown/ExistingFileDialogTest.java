package ste.viewdown;

import static org.assertj.core.api.BDDAssertions.then;

import java.nio.file.Path;
import javafx.scene.control.Button;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.util.WaitForAsyncUtils;

@ExtendWith(ApplicationExtension.class)
class ExistingFileDialogTest {

    private final Path original = Path.of("/tmp/folder/doc.md");

    private ExistingFileDialog dialog() {
        var ref = new java.util.concurrent.atomic.AtomicReference<ExistingFileDialog>();
        WaitForAsyncUtils.waitForAsyncFx(5000, () -> ref.set(new ExistingFileDialog(original)));
        return ref.get();
    }

    private void edit(ExistingFileDialog dialog, String text) {
        WaitForAsyncUtils.waitForAsyncFx(5000, () -> dialog.nameField().setText(text));
    }

    @Test
    void name_field_starts_with_the_original_name_and_button_says_override() {
        ExistingFileDialog dialog = dialog();

        then(dialog.nameField().getText()).isEqualTo("doc.md");
        then(dialog.confirmButton().getText()).isEqualTo("Override");
    }

    @Test
    void button_says_save_once_the_name_is_edited() {
        ExistingFileDialog dialog = dialog();

        edit(dialog, "other.md");

        then(dialog.confirmButton().getText()).isEqualTo("Save");
        then(dialog.targetPath()).isEqualTo(Path.of("/tmp/folder/other.md"));
    }

    @Test
    void button_goes_back_to_override_when_the_original_name_is_restored() {
        ExistingFileDialog dialog = dialog();

        edit(dialog, "other.md");
        edit(dialog, "doc.md");

        then(dialog.confirmButton().getText()).isEqualTo("Override");
        then(dialog.targetPath()).isEqualTo(original);
    }

    @Test
    void button_is_disabled_for_blank_or_path_like_names() {
        ExistingFileDialog dialog = dialog();

        edit(dialog, "  ");
        then(dialog.confirmButton().isDisable()).isTrue();

        edit(dialog, "a/b.md");
        then(dialog.confirmButton().isDisable()).isTrue();

        edit(dialog, "ok.md");
        then(dialog.confirmButton().isDisable()).isFalse();
    }
}
