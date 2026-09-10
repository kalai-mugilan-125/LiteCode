package com.editor.ui;

import com.editor.core.EditorContext;
import com.editor.core.EditorEvent;
import com.editor.security.SecureFileSystem;
import com.editor.security.SecurityViolationException;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.logging.Logger;

/**
 * Left-panel file explorer backed by the {@link SecureFileSystem}.
 *
 * <h3>Features:</h3>
 * <ul>
 * <li>Lazy-loading tree view (children loaded on first expansion)</li>
 * <li>Context menu: <em>New File</em>, <em>New Folder</em>, <em>Rename</em>,
 * <em>Delete</em>, <em>Refresh</em></li>
 * <li>File icons by extension family</li>
 * <li>Ignores hidden directories and known build output directories</li>
 * <li>All write/delete operations go through {@link SecureFileSystem}</li>
 * </ul>
 */
public final class FileTreePanel extends VBox {

    private static final Logger LOG = Logger.getLogger(FileTreePanel.class.getName());

    /** Directory/file names that are excluded from the tree view. */
    private static final Set<String> IGNORED = Set.of(
            ".git", ".svn", ".hg", ".idea", ".vscode", ".agents",
            "target", "build", "out", "dist", "node_modules",
            "__pycache__", "tools", ".gradle", ".mvn");

    // ── Dependencies ──────────────────────────────────────────────────────────

    private final EditorContext ctx;
    private final SecureFileSystem fs;
    private final EditorTabPane editorTabPane;

    // ── UI nodes ──────────────────────────────────────────────────────────────

    private final TreeView<Path> treeView;
    private final Label workspaceLabel;
    private final VBox noFolderBox;
    private boolean folderOpened = false;
    private Runnable onOpenFolderAction;

    // ── Constructor ───────────────────────────────────────────────────────────

    public FileTreePanel(EditorContext ctx, EditorTabPane editorTabPane) {
        this.ctx = ctx;
        this.fs = ctx.getFileSystem();
        this.editorTabPane = editorTabPane;

        setSpacing(4);
        setPadding(new Insets(6));
        getStyleClass().add("tree-view-panel");
        setMinWidth(160);

        // ── Header ────────────────────────────────────────────────────────────
        workspaceLabel = new Label("EXPLORER");
        workspaceLabel.getStyleClass().add("explorer-title");
        HBox.setHgrow(workspaceLabel, Priority.ALWAYS);

        Button newFileBtn = iconButton("+", "btn-secondary", "New File");
        newFileBtn.setId("tree-new-file-btn");
        newFileBtn.setOnAction(e -> {
            if (folderOpened) promptCreate(fs.getWorkspaceRoot(), false);
            else editorTabPane.newFile();
        });

        Button newDirBtn = iconButton("📁+", "btn-secondary", "New Folder");
        newDirBtn.setId("tree-new-dir-btn");
        newDirBtn.setOnAction(e -> {
            if (folderOpened) promptCreate(fs.getWorkspaceRoot(), true);
        });

        Button refreshBtn = iconButton("⟳", "btn-secondary", "Refresh");
        refreshBtn.setId("tree-refresh-btn");
        refreshBtn.setOnAction(e -> refresh());

        HBox header = new HBox(4, workspaceLabel, newFileBtn, newDirBtn, refreshBtn);
        header.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        header.setPadding(new Insets(0, 0, 4, 0));

        // ── Tree view ─────────────────────────────────────────────────────────
        treeView = new TreeView<>();
        treeView.setShowRoot(true);
        treeView.getStyleClass().add("file-tree");
        VBox.setVgrow(treeView, Priority.ALWAYS);

        // ── No Folder placeholder ──────────────────────────────────────────────
        noFolderBox = new VBox(12);
        noFolderBox.setAlignment(javafx.geometry.Pos.CENTER);
        noFolderBox.setPadding(new Insets(20, 10, 20, 10));
        VBox.setVgrow(noFolderBox, Priority.ALWAYS);

        Label noFolderTitle = new Label("NO FOLDER OPENED");
        noFolderTitle.setStyle("-fx-font-weight: bold; -fx-font-size: 11px; -fx-text-fill: #969696;");

        Label noFolderDesc = new Label("You have not yet opened a folder.");
        noFolderDesc.setWrapText(true);
        noFolderDesc.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        noFolderDesc.setStyle("-fx-font-size: 12px; -fx-text-fill: #888888;");

        Button openFolderBtn = new Button("Open Folder");
        openFolderBtn.getStyleClass().add("btn-run");
        openFolderBtn.setOnAction(e -> {
            if (onOpenFolderAction != null) onOpenFolderAction.run();
        });

        noFolderBox.getChildren().addAll(noFolderTitle, noFolderDesc, openFolderBtn);

        setupCellFactory();
        getChildren().addAll(header, noFolderBox);

        // Re-render when the workspace changes
        ctx.getEventBus().subscribe(EditorEvent.WORKSPACE_CHANGED, (Path newRoot) -> {
            folderOpened = true;
            updateWorkspaceLabel();
            refresh();
        });
    }

    // ── Public API ────────────────────────────────────────────────────────────

    public void setOnOpenFolderAction(Runnable action) {
        this.onOpenFolderAction = action;
    }

    /** Changes the explorer root and refreshes the tree. */
    public void setRootPath(Path newPath) {
        this.folderOpened = true;
        ctx.changeWorkspace(newPath.toAbsolutePath().normalize());
    }

    /** Fully reloads the tree from the file system. */
    public void refresh() {
        if (!folderOpened) {
            if (getChildren().contains(treeView)) {
                getChildren().remove(treeView);
            }
            if (!getChildren().contains(noFolderBox)) {
                getChildren().add(noFolderBox);
            }
            workspaceLabel.setText("EXPLORER");
            return;
        }

        if (getChildren().contains(noFolderBox)) {
            getChildren().remove(noFolderBox);
        }
        if (!getChildren().contains(treeView)) {
            getChildren().add(treeView);
        }

        Path root = fs.getWorkspaceRoot();
        if (!Files.exists(root))
            return;
        TreeItem<Path> rootItem = createLazyNode(root);
        rootItem.setExpanded(true);
        treeView.setRoot(rootItem);
        updateWorkspaceLabel();
    }

    // ── Private: lazy tree ────────────────────────────────────────────────────

    /**
     * Creates a lazy {@link TreeItem} whose children are populated on first
     * expansion.
     * This avoids walking the entire directory tree at startup.
     */
    private TreeItem<Path> createLazyNode(Path path) {
        return new TreeItem<>(path) {
            private boolean childrenLoaded = false;
            private Boolean leafCache = null;

            @Override
            public javafx.collections.ObservableList<TreeItem<Path>> getChildren() {
                if (!childrenLoaded) {
                    childrenLoaded = true;
                    super.getChildren().setAll(buildChildren(path));
                }
                return super.getChildren();
            }

            @Override
            public boolean isLeaf() {
                if (leafCache == null) {
                    leafCache = !Files.isDirectory(getValue());
                }
                return leafCache;
            }
        };
    }

    private List<TreeItem<Path>> buildChildren(Path directory) {
        if (!Files.isDirectory(directory))
            return Collections.emptyList();

        List<Path> dirs = new ArrayList<>();
        List<Path> files = new ArrayList<>();

        for (Path child : fs.listDirectory(directory)) {
            String name = child.getFileName().toString();
            if (name.startsWith(".") || IGNORED.contains(name))
                continue;
            if (Files.isDirectory(child))
                dirs.add(child);
            else
                files.add(child);
        }

        dirs.sort(Comparator.comparing(p -> p.getFileName().toString().toLowerCase()));
        files.sort(Comparator.comparing(p -> p.getFileName().toString().toLowerCase()));

        List<TreeItem<Path>> children = new ArrayList<>(dirs.size() + files.size());
        for (Path d : dirs)
            children.add(createLazyNode(d));
        for (Path f : files)
            children.add(createLazyNode(f));
        return children;
    }

    // ── Private: cell factory ─────────────────────────────────────────────────

    private void setupCellFactory() {
        treeView.setCellFactory(tv -> {
            TreeCell<Path> cell = new TreeCell<>() {
                @Override
                protected void updateItem(Path item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setText(null);
                        setGraphic(null);
                        setStyle("");
                    } else {
                        String name = item.getFileName() != null
                                ? item.getFileName().toString()
                                : item.toString();
                        setText(fileIcon(item) + " " + name);
                        setStyle("");
                    }
                }
            };

            // Single-click to open file
            cell.setOnMouseClicked(event -> {
                if (cell.isEmpty())
                    return;
                Path p = cell.getItem();
                if (event.getClickCount() == 2 && Files.isRegularFile(p)) {
                    editorTabPane.openFile(p);
                }
            });

            // Context menu
            cell.setContextMenu(buildContextMenu(cell));
            return cell;
        });
    }

    private ContextMenu buildContextMenu(TreeCell<Path> cell) {
        ContextMenu menu = new ContextMenu();

        MenuItem newFile = new MenuItem("📄 New File Here");
        newFile.setOnAction(e -> {
            Path target = contextTarget(cell);
            promptCreate(target, false);
        });

        MenuItem newFolder = new MenuItem("📁 New Folder Here");
        newFolder.setOnAction(e -> {
            Path target = contextTarget(cell);
            promptCreate(target, true);
        });

        MenuItem rename = new MenuItem("✏ Rename");
        rename.setOnAction(e -> {
            if (!cell.isEmpty())
                promptRename(cell.getItem());
        });

        MenuItem delete = new MenuItem("🗑 Delete");
        delete.setStyle("-fx-text-fill: #f87171;");
        delete.setOnAction(e -> {
            if (!cell.isEmpty())
                promptDelete(cell.getItem());
        });

        MenuItem refresh = new MenuItem("⟳ Refresh");
        refresh.setOnAction(e -> refresh());

        menu.getItems().addAll(newFile, newFolder, new SeparatorMenuItem(),
                rename, delete, new SeparatorMenuItem(), refresh);
        return menu;
    }

    /** Returns the directory that is the context target for creation operations. */
    private Path contextTarget(TreeCell<Path> cell) {
        if (cell.isEmpty())
            return fs.getWorkspaceRoot();
        Path p = cell.getItem();
        return Files.isDirectory(p) ? p : (p.getParent() != null ? p.getParent() : fs.getWorkspaceRoot());
    }

    // ── Private: file operations ──────────────────────────────────────────────

    private void promptCreate(Path parentDir, boolean isDir) {
        String defaultName = isDir ? "new-folder" : "Untitled.java";
        TextInputDialog dlg = new TextInputDialog(defaultName);
        dlg.setTitle(isDir ? "New Folder" : "New File");
        dlg.setHeaderText("Create in: " + shortenPath(parentDir));
        dlg.setContentText("Name:");

        dlg.showAndWait().ifPresent(name -> {
            if (name.isBlank())
                return;
            try {
                Path target = fs.resolveSafe(parentDir, name.strip());
                if (isDir) {
                    fs.createDirectories(target);
                } else {
                    fs.createDirectories(target.getParent() != null ? target.getParent() : parentDir);
                    if (!Files.exists(target)) {
                        fs.writeFileAtomic(target, "");
                    }
                    editorTabPane.openFile(target);
                }
                refresh();
            } catch (SecurityViolationException ex) {
                showError("Security Error", ex.getMessage());
            } catch (IOException ex) {
                showError("Create Error", ex.getMessage());
            }
        });
    }

    private void promptRename(Path target) {
        String current = target.getFileName().toString();
        TextInputDialog dlg = new TextInputDialog(current);
        dlg.setTitle("Rename");
        dlg.setHeaderText("Rename '" + current + "'");
        dlg.setContentText("New name:");

        dlg.showAndWait().ifPresent(newName -> {
            if (newName.isBlank() || newName.strip().equals(current))
                return;
            try {
                Path newPath = fs.resolveSafe(target.getParent() != null
                        ? target.getParent()
                        : fs.getWorkspaceRoot(), newName.strip());
                fs.renameFile(target, newPath);
                refresh();
            } catch (SecurityViolationException ex) {
                showError("Security Error", ex.getMessage());
            } catch (IOException ex) {
                showError("Rename Error", ex.getMessage());
            }
        });
    }

    private void promptDelete(Path target) {
        String name = target.getFileName().toString();
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "Permanently delete '" + name + "'?  This cannot be undone.",
                ButtonType.YES, ButtonType.CANCEL);
        confirm.setTitle("Delete File");
        confirm.setHeaderText(null);

        confirm.showAndWait().ifPresent(btn -> {
            if (btn == ButtonType.YES) {
                try {
                    fs.deleteFile(target);
                    refresh();
                } catch (SecurityViolationException ex) {
                    showError("Security Error", ex.getMessage());
                } catch (IOException ex) {
                    showError("Delete Error", ex.getMessage());
                }
            }
        });
    }

    // ── Private: utilities ────────────────────────────────────────────────────

    private void updateWorkspaceLabel() {
        Path root = fs.getWorkspaceRoot();
        String name = root.getFileName() != null ? root.getFileName().toString() : root.toString();
        workspaceLabel.setText("EXPLORER: " + name.toUpperCase());
    }

    /** Returns an appropriate emoji icon for the given path. */
    private static String fileIcon(Path path) {
        if (Files.isDirectory(path))
            return "📁";
        String name = path.getFileName().toString().toLowerCase();
        if (name.endsWith(".java"))
            return "☕";
        if (name.endsWith(".py"))
            return "🐍";
        if (name.endsWith(".js") || name.endsWith(".ts"))
            return "📜";
        if (name.endsWith(".cpp") || name.endsWith(".c") || name.endsWith(".cc"))
            return "⚙";
        if (name.endsWith(".rs"))
            return "🦀";
        if (name.endsWith(".go"))
            return "🐹";
        if (name.endsWith(".md"))
            return "📝";
        if (name.endsWith(".json") || name.endsWith(".xml") || name.endsWith(".yaml")
                || name.endsWith(".yml"))
            return "📋";
        if (name.endsWith(".css"))
            return "🎨";
        if (name.endsWith(".sh") || name.endsWith(".bat"))
            return "💻";
        return "📄";
    }

    private static String shortenPath(Path path) {
        return path.getFileName() != null ? path.getFileName().toString() : path.toString();
    }

    private static Button iconButton(String label, String styleClass, String tooltip) {
        Button btn = new Button(label);
        btn.getStyleClass().add(styleClass);
        btn.setTooltip(new Tooltip(tooltip));
        return btn;
    }

    private void showError(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR, message, ButtonType.OK);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.show();
    }

}
