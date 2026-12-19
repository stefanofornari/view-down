package ste.viewdown;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;

import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

/**
 * Asks what to do when the chosen target file already exists. The file name
 * is editable: while it equals the original name the confirm button reads
 * "Override"; once edited to a different name it reads "Save" (and goes back
 * to "Override" if the original name is restored). The dialog result is the
 * chosen path, or {@code null} when cancelled.
 */
class ExistingFileDialog extends Dialog<Path> {

    static final String OVERRIDE_TEXT = "Override";
    static final String SAVE_TEXT = "Save";

    private final Path original;

    @FXML
    private TextField nameField;

    private final Button confirmButton;

    ExistingFileDialog(Path original) {
        this.original = original;
        String originalName = original.getFileName().toString();

        setTitle("File already exists");
        getDialogPane().getStyleClass().add("existing-file-dialog");
        getDialogPane().getStylesheets().add(
                getClass().getResource("ExistingFileDialog.css").toExternalForm());
        getDialogPane().setContent(loadContent());
        nameField.setText(originalName);

        ButtonType confirmType = new ButtonType(OVERRIDE_TEXT, ButtonBar.ButtonData.OK_DONE);
        getDialogPane().getButtonTypes().addAll(confirmType, ButtonType.CANCEL);

        confirmButton = (Button) getDialogPane().lookupButton(confirmType);
        confirmButton.textProperty().bind(Bindings.when(nameField.textProperty().isEqualTo(originalName))
                .then(OVERRIDE_TEXT).otherwise(SAVE_TEXT));
        BooleanBinding invalidName = Bindings.createBooleanBinding(
                () -> !isValidName(nameField.getText()), nameField.textProperty());
        confirmButton.disableProperty().bind(invalidName);

        setResultConverter(type -> type == confirmType ? targetPath() : null);
    }

    private VBox loadContent() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("ExistingFileDialog.fxml"));
            VBox root = new VBox();
            loader.setRoot(root);
            loader.setController(this);
            return loader.load();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    TextField nameField() {
        return nameField;
    }

    Button confirmButton() {
        return confirmButton;
    }

    Path targetPath() {
        return original.resolveSibling(nameField.getText().strip());
    }

    private boolean isValidName(String text) {
        if (text == null || text.isBlank()) {
            return false;
        }
        try {
            return Path.of(text.strip()).getNameCount() == 1;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
