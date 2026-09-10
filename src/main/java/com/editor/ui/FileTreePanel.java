package com.editor.ui;

import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.io.File;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

public class FileTreePanel extends VBox {

    private final TreeView<Path> treeView;
    private final Label workspaceLabel;
    private Path rootPath;
    private final EditorTabPane editorTabPane;

    private static final Set<String> IGNORED = Set.of(
            ".git", ".svn", "target", "build", "third_party", ".vscode", ".idea",
            "__pycache__", "node_modules", "tools"
    );

    public FileTreePanel(Path initialPath, EditorTabPane editorTabPane) {
        this.rootPath = initialPath.toAbsolutePath().normalize();
        this.editorTabPane = editorTabPane;

        setSpacing(4);
        setPadding(new Insets(6, 6, 6, 6));
        getStyleClass().add("tree-view-panel");

        // Header
        HBox header = new HBox(6);
        workspaceLabel = new Label("EXPLORER: " + rootPath.getFileName());
        workspaceLabel.setStyle("-fx-font-weight: bold; -fx-text-fill: #969696; -fx-font-size: 11px;");
        HBox.setHgrow(workspaceLabel, Priority.ALWAYS);

        Button newFileBtn = new Button("+");
        newFileBtn.getStyleClass().add("btn-secondary");
        newFileBtn.setTooltip(new Tooltip("New Untitled File"));
        newFileBtn.setOnAction(e -> editorTabPane.newFile());

        Button refreshBtn = new Button("⟳");
        refreshBtn.getStyleClass().add("btn-secondary");
        refreshBtn.setTooltip(new Tooltip("Refresh File Tree"));
        refreshBtn.setOnAction(e -> refresh());

        header.getChildren().addAll(workspaceLabel, newFileBtn, refreshBtn);

        // TreeView
        treeView = new TreeView<>();
        treeView.setShowRoot(true);
        VBox.setVgrow(treeView, Priority.ALWAYS);

        setupCellFactory();
        refresh();

        getChildren().addAll(header, treeView);
    }

    public void setRootPath(Path newPath) {
        this.rootPath = newPath.toAbsolutePath().normalize();
        workspaceLabel.setText("EXPLORER: " + rootPath.getFileName());
        refresh();
    }

    public void refresh() {
        if (!Files.exists(rootPath)) return;
        TreeItem<Path> rootItem = createNode(rootPath);
        rootItem.setExpanded(true);
        treeView.setRoot(rootItem);
    }

    private TreeItem<Path> createNode(Path path) {
        return new TreeItem<>(path) {
            private boolean isLeaf;
            private boolean isFirstTimeChildren = true;
            private boolean isFirstTimeLeaf = true;

            @Override
            public ObservableList<TreeItem<Path>> getChildren() {
                if (isFirstTimeChildren) {
                    isFirstTimeChildren = false;
                    super.getChildren().setAll(buildChildren(this));
                }
                return super.getChildren();
            }

            @Override
            public boolean isLeaf() {
                if (isFirstTimeLeaf) {
                    isFirstTimeLeaf = false;
                    isLeaf = !Files.isDirectory(getValue());
                }
                return isLeaf;
            }
        };
    }

    private List<TreeItem<Path>> buildChildren(TreeItem<Path> TreeItem) {
        Path path = TreeItem.getValue();
        if (path == null || !Files.isDirectory(path)) {
            return Collections.emptyList();
        }

        List<TreeItem<Path>> children = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(path)) {
            List<Path> dirs = new ArrayList<>();
            List<Path> files = new ArrayList<>();

            for (Path entry : stream) {
                String name = entry.getFileName().toString();
                if (IGNORED.contains(name) || name.startsWith(".")) continue;

                if (Files.isDirectory(entry)) {
                    dirs.add(entry);
                } else {
                    files.add(entry);
                }
            }

            dirs.sort(Comparator.comparing(Path::getFileName));
            files.sort(Comparator.comparing(Path::getFileName));

            for (Path dir : dirs) {
                children.add(createNode(dir));
            }
            for (Path file : files) {
                children.add(createNode(file));
            }
        } catch (IOException ignored) {
        }
        return children;
    }

    private void setupCellFactory() {
        treeView.setCellFactory(tv -> {
            TreeCell<Path> cell = new TreeCell<>() {
                @Override
                protected void updateItem(Path item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setText(null);
                        setGraphic(null);
                    } else {
                        String name = item.getFileName() != null ? item.getFileName().toString() : item.toString();
                        if (Files.isDirectory(item)) {
                            setText("📁 " + name);
                        } else {
                            setText("  📄 " + name);
                        }
                    }
                }
            };

            cell.setOnMouseClicked(event -> {
                if (!cell.isEmpty()) {
                    Path path = cell.getItem();
                    if (Files.isRegularFile(path)) {
                        editorTabPane.openFile(path);
                    }
                }
            });

            // Context menu
            ContextMenu contextMenu = new ContextMenu();
            MenuItem newFileItem = new MenuItem("New File Here...");
            newFileItem.setOnAction(e -> {
                Path target = cell.isEmpty() ? rootPath : cell.getItem();
                if (!Files.isDirectory(target)) target = target.getParent();
                promptCreateFile(target);
            });

            MenuItem refreshItem = new MenuItem("Refresh");
            refreshItem.setOnAction(e -> refresh());

            contextMenu.getItems().addAll(newFileItem, new SeparatorMenuItem(), refreshItem);
            cell.setContextMenu(contextMenu);

            return cell;
        });
    }

    private void promptCreateFile(Path parentDir) {
        TextInputDialog dialog = new TextInputDialog("Untitled.java");
        dialog.setTitle("New File");
        dialog.setHeaderText("Create a new file in: " + parentDir.getFileName());
        dialog.setContentText("File name:");

        dialog.showAndWait().ifPresent(fileName -> {
            if (!fileName.trim().isEmpty()) {
                Path targetFile = parentDir.resolve(fileName.trim());
                try {
                    if (!Files.exists(targetFile)) {
                        Files.createFile(targetFile);
                    }
                    refresh();
                    editorTabPane.openFile(targetFile);
                } catch (IOException ex) {
                    Alert alert = new Alert(Alert.AlertType.ERROR, "Failed to create file: " + ex.getMessage());
                    alert.show();
                }
            }
        });
    }
}
