package user.presentation;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.stage.Stage;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import shared.dto.GroupDTO;
import shared.dto.GroupMemberDTO;
import user.presentation.ChatConversationView.SharedMediaItem;

/**
 * Ngăn kéo Cột 4 Quản trị Nhóm Chat & Tùy chọn mã hóa mẫu (Task U12 — GroupManagementDrawer)
 * Triển khai theo chuẩn docs/ui-spec/group-chat-encryption.md & base-ui-spec.md:
 * - Chiều rộng cố định 280px, chỉ có viền trái (Single Border Source: 1px solid #2A2D35)
 * - Đổi tên nhóm trực tiếp bằng icon bút ✏️ (Mục 12.b)
 * - Thêm thành viên mới từ danh bạ (Mục 12.c)
 * - Phân quyền Quản trị viên nhóm: Huy hiệu [Admin] màu vàng (Mục 12.d)
 * - Xóa thành viên khỏi nhóm: Ràng buộc bảo mật btnRemoveMember.visibleProperty().bind(isCurrentUserAdmin) (Mục 12.e)
 * - Biểu thị tùy chọn mã hóa nhóm mẫu bằng icon 🔒; chưa triển khai mã hóa (Mục 12.g).
 */
public class GroupManagementDrawer extends VBox {

    public static class MemberItem {
        private final long userId;
        private final String name;
        private final String username;
        private final boolean isSelf;
        private final boolean online;
        private final BooleanProperty isAdmin;

        public MemberItem(long userId, String name, String username, boolean isSelf, boolean online, boolean isAdmin) {
            this.userId = userId;
            this.name = name;
            this.username = username;
            this.isSelf = isSelf;
            this.online = online;
            this.isAdmin = new SimpleBooleanProperty(isAdmin);
        }

        public long getUserId() { return userId; }
        public String getName() { return name; }
        public String getUsername() { return username; }
        public boolean isSelf() { return isSelf; }
        public boolean isOnline() { return online; }
        public boolean isAdmin() { return isAdmin.get(); }
        public void setAdmin(boolean value) { isAdmin.set(value); }
        public BooleanProperty adminProperty() { return isAdmin; }
    }

    private final Stage primaryStage;
    private final Runnable onClose;
    private final Consumer<String> onRename;
    private final Runnable onAddMember;
    private final Consumer<Long> onAssignAdmin;
    private final Consumer<Long> onRemoveMember;
    private final Runnable onLeaveGroup;
    private Consumer<Long> onOpenDirectByUserId;
    private Consumer<Long> onBlockUserById;

    // Ràng buộc bảo mật giao diện: Chỉ Admin mới có quyền thao tác quản trị
    private final BooleanProperty isCurrentUserAdmin = new SimpleBooleanProperty(false);

    private String groupName = "Nhóm chat";
    private final Label lblTitle = new Label("Thông tin nhóm");
    private final Circle groupAvatar = new Circle(32, Color.web("#3653C4"));
    private final Label lblAvtText = new Label("");
    private final Label lblGroupName = new Label(groupName);
    private final Label lblCreatedDate = new Label("0 thành viên");
    private final Button btnEditName = new Button();
    private final VBox membersSection = new VBox(8);
    private final Separator sepMembers = new Separator();
    private HBox rowLeave;
    private final VBox mediaSection = new VBox(8);
    private final Label lblMediaHeader = new Label("ẢNH ĐÃ CHIA SẺ (0)");
    private final Label lblSecMembers = new Label("THÀNH VIÊN NHÓM (0)");
    private final TilePane mediaGrid = new TilePane(6, 6);
    private final VBox membersListBox = new VBox(8);
    private final List<MemberItem> members = new ArrayList<>();

    public GroupManagementDrawer(
            Stage primaryStage,
            Runnable onClose,
            Consumer<String> onRename,
            Runnable onAddMember,
            Consumer<Long> onAssignAdmin,
            Consumer<Long> onRemoveMember,
            Runnable onLeaveGroup) {
        this.primaryStage = primaryStage;
        this.onClose = onClose;
        this.onRename = onRename;
        this.onAddMember = onAddMember;
        this.onAssignAdmin = onAssignAdmin;
        this.onRemoveMember = onRemoveMember;
        this.onLeaveGroup = onLeaveGroup;

        setMinWidth(240);
        setPrefWidth(280);
        setMaxWidth(Double.MAX_VALUE);
        setPadding(new Insets(1));
        getStyleClass().addAll("right-drawer", "island-panel");

        buildUI();
    }

    private void buildUI() {
        ScrollPane scrollPane = new ScrollPane();
        scrollPane.setFitToWidth(true);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollPane.getStyleClass().add("transparent-scroll");
        JavaFXTheme.applyRoundedClip(scrollPane, 15);

        VBox content = new VBox(14);
        content.setMinWidth(0);
        content.maxWidthProperty().bind(scrollPane.widthProperty().subtract(2));
        content.setPadding(new Insets(16));

        // 1. Header ngăn kéo
        HBox topRow = new HBox(8);
        topRow.setAlignment(Pos.CENTER_LEFT);

        lblTitle.setStyle("-fx-font-size: 14.5px; -fx-font-weight: bold; -fx-text-fill: -text-normal;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button btnClose = new Button();
        btnClose.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_CLOSE, 15, JavaFXTheme.IconTone.DEFAULT));
        btnClose.setOnAction(e -> {
            if (onClose != null) onClose.run();
        });
        JavaFXTheme.applyCloseButton(btnClose);

        topRow.getChildren().addAll(lblTitle, spacer, btnClose);

        // 2. Avatar nhóm & Tên có tính năng sửa trực tiếp Inline (Mục 12.b)
        VBox profileCard = new VBox(8);
        profileCard.setAlignment(Pos.CENTER);
        profileCard.setPadding(new Insets(8, 0, 8, 0));

        lblAvtText.setStyle("-fx-font-size: 24px;");
        StackPane avtBox = new StackPane(groupAvatar, lblAvtText);

        // Container đổi tên nhóm trực tiếp (Inline Edit - Không dùng pop-up)
        HBox displayBox = new HBox(6);
        displayBox.setAlignment(Pos.CENTER);
        lblGroupName.setStyle("-fx-font-size: 14.5px; -fx-font-weight: bold; -fx-text-fill: -text-normal; -fx-cursor: hand;");
        Tooltip.install(lblGroupName, new Tooltip("Nhấp đúp hoặc bấm bút chì để sửa tên trực tiếp"));

        btnEditName.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_EDIT, 14, JavaFXTheme.IconTone.DEFAULT));
        btnEditName.getStyleClass().add("btn-icon-subtle");
        btnEditName.setTooltip(new Tooltip("Đổi tên nhóm trực tiếp"));
        JavaFXTheme.applyIconButton(btnEditName);
        displayBox.getChildren().addAll(lblGroupName, btnEditName);

        HBox editBox = new HBox(4);
        editBox.setAlignment(Pos.CENTER);
        editBox.setVisible(false);
        editBox.setManaged(false);

        TextField txtInlineEdit = new TextField();
        txtInlineEdit.setStyle(
            "-fx-background-color: -bg-input; " +
            "-fx-border-color: -accent-primary; " +
            "-fx-border-radius: 6px; " +
            "-fx-background-radius: 6px; " +
            "-fx-text-fill: -text-normal; " +
            "-fx-font-size: 13px; " +
            "-fx-padding: 3 8; " +
            "-fx-pref-width: 175px;"
        );

        Button btnSaveName = new Button("✓");
        btnSaveName.setStyle(
            "-fx-background-color: -status-online; " +
            "-fx-text-fill: #FFFFFF; " +
            "-fx-font-size: 11px; " +
            "-fx-font-weight: bold; " +
            "-fx-background-radius: 6px; " +
            "-fx-padding: 3 7; " +
            "-fx-cursor: hand;"
        );
        Tooltip.install(btnSaveName, new Tooltip("Lưu tên mới (Enter)"));
        JavaFXTheme.applyTactileButton(btnSaveName);

        Button btnCancelName = new Button("✕");
        btnCancelName.getStyleClass().add("btn-secondary");
        btnCancelName.setStyle("-fx-font-size: 11px; -fx-padding: 3 7; -fx-background-radius: 6px; -fx-border-radius: 6px;");
        Tooltip.install(btnCancelName, new Tooltip("Hủy bỏ (Esc)"));
        JavaFXTheme.applyTactileButton(btnCancelName);

        editBox.getChildren().addAll(txtInlineEdit, btnSaveName, btnCancelName);

        Runnable enterEditMode = () -> {
            txtInlineEdit.setText(this.groupName);
            displayBox.setVisible(false);
            displayBox.setManaged(false);
            editBox.setVisible(true);
            editBox.setManaged(true);
            txtInlineEdit.selectAll();
            txtInlineEdit.requestFocus();
        };

        Runnable exitEditMode = () -> {
            editBox.setVisible(false);
            editBox.setManaged(false);
            displayBox.setVisible(true);
            displayBox.setManaged(true);
        };

        Runnable commitEdit = () -> {
            String trimmed = txtInlineEdit.getText().trim();
            if (!trimmed.isEmpty()) {
                this.groupName = trimmed;
                lblGroupName.setText(trimmed);
                if (onRename != null) onRename.accept(trimmed);
            }
            exitEditMode.run();
        };

        btnEditName.setOnAction(e -> enterEditMode.run());
        lblGroupName.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) enterEditMode.run();
        });

        btnSaveName.setOnAction(e -> commitEdit.run());
        btnCancelName.setOnAction(e -> exitEditMode.run());
        txtInlineEdit.setOnAction(e -> commitEdit.run());
        txtInlineEdit.setOnKeyPressed(e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.ESCAPE) {
                exitEditMode.run();
            }
        });

        StackPane nameRowStack = new StackPane(displayBox, editBox);

        lblCreatedDate.setStyle("-fx-font-size: 11.5px; -fx-text-fill: -text-muted;");

        profileCard.getChildren().addAll(avtBox, nameRowStack, lblCreatedDate);

        // 3. Phân đoạn Thành viên & Nút Thêm Thành viên bọc trong section card (chuẩn S03 Figma)
        membersSection.getChildren().clear();
        membersSection.setMinWidth(0);
        membersListBox.setMinWidth(0);
        membersSection.getStyleClass().add("drawer-section-box");
        HBox membersHeaderRow = new HBox(8);
        membersHeaderRow.setMinWidth(0);
        membersHeaderRow.setAlignment(Pos.CENTER_LEFT);

        lblSecMembers.setText("THÀNH VIÊN (" + members.size() + ")");
        lblSecMembers.setStyle("-fx-font-size: 10.5px; -fx-font-weight: bold; -fx-text-fill: -text-muted;");

        Region sp2 = new Region();
        HBox.setHgrow(sp2, Priority.ALWAYS);

        Button btnAddMember = new Button("+ Thêm");
        btnAddMember.setStyle(
            "-fx-background-color: -accent-soft; " +
            "-fx-text-fill: -accent-primary; " +
            "-fx-font-size: 11.5px; " +
            "-fx-font-weight: bold; " +
            "-fx-background-radius: 8px; " +
            "-fx-padding: 4px 10px; " +
            "-fx-cursor: hand;"
        );
        btnAddMember.setOnAction(e -> {
            if (onAddMember != null) onAddMember.run();
        });
        JavaFXTheme.applyTactileButton(btnAddMember);

        membersHeaderRow.getChildren().addAll(lblSecMembers, sp2, btnAddMember);
        renderMembersList();

        membersSection.getChildren().addAll(membersHeaderRow, membersListBox);

        // 4. Nút Rời nhóm viền đỏ nổi bật chuẩn S03 Figma
        Button btnLeave = new Button("Rời khỏi nhóm trò chuyện");
        btnLeave.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_CLOSE, 13, JavaFXTheme.IconTone.DANGER));
        btnLeave.setGraphicTextGap(8);
        btnLeave.setMaxWidth(Double.MAX_VALUE);
        btnLeave.getStyleClass().add("drawer-leave-btn");
        btnLeave.setOnAction(e -> handleLeaveGroup());
        JavaFXTheme.applyTactileButton(btnLeave);

        rowLeave = new HBox(btnLeave);
        rowLeave.setPadding(new Insets(10, 16, 14, 16));
        rowLeave.setStyle("-fx-border-color: -border-subtle transparent transparent transparent; -fx-border-width: 1px 0 0 0;");
        HBox.setHgrow(btnLeave, Priority.ALWAYS);

        mediaSection.getStyleClass().add("drawer-section-box");
        mediaSection.setMinWidth(0);
        lblMediaHeader.setStyle("-fx-font-size: 10.5px; -fx-font-weight: bold; -fx-text-fill: -text-muted;");
        mediaGrid.setPrefColumns(3);
        mediaGrid.setPrefTileWidth(60);
        mediaGrid.setPrefTileHeight(60);
        mediaGrid.setTileAlignment(Pos.CENTER);
        mediaSection.getChildren().addAll(lblMediaHeader, mediaGrid);
        mediaSection.setVisible(false);
        mediaSection.setManaged(false);

        content.getChildren().addAll(
            topRow,
            profileCard,
            mediaSection,
            membersSection
        );

        scrollPane.setContent(content);
        VBox.setVgrow(scrollPane, Priority.ALWAYS);
        getChildren().setAll(scrollPane, rowLeave);
    }

    public void setOnOpenDirectByUserId(Consumer<Long> onOpenDirectByUserId) {
        this.onOpenDirectByUserId = onOpenDirectByUserId;
    }

    public void setOnBlockUserById(Consumer<Long> onBlockUserById) {
        this.onBlockUserById = onBlockUserById;
    }

    private HBox createDangerListRow(Node iconGraphic, String title, Runnable action) {
        HBox row = new HBox(10);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(8, 10, 8, 10));
        row.setStyle("-fx-background-color: transparent; -fx-background-radius: 8px; -fx-cursor: hand;");

        Label lblText = new Label(title);
        lblText.setStyle("-fx-font-size: 12.5px; -fx-font-weight: 500; -fx-text-fill: #FA777C;");
        HBox.setHgrow(lblText, Priority.ALWAYS);

        if (iconGraphic != null) {
            row.getChildren().add(iconGraphic);
        }
        row.getChildren().add(lblText);

        row.setOnMouseEntered(e -> {
            row.setStyle("-fx-background-color: rgba(250, 119, 124, 0.12); -fx-background-radius: 8px; -fx-cursor: hand;");
            row.setScaleX(1.02);
            row.setScaleY(1.02);
        });
        row.setOnMouseExited(e -> {
            row.setStyle("-fx-background-color: transparent; -fx-background-radius: 8px; -fx-cursor: hand;");
            row.setScaleX(1.0);
            row.setScaleY(1.0);
        });
        row.setOnMousePressed(e -> {
            row.setScaleX(0.975);
            row.setScaleY(0.975);
        });
        row.setOnMouseReleased(e -> {
            row.setScaleX(1.02);
            row.setScaleY(1.02);
        });
        row.setOnMouseClicked(e -> {
            if (action != null) action.run();
        });
        return row;
    }

    private void renderMembersList() {
        membersListBox.getChildren().clear();

        for (MemberItem m : members) {
            HBox row = new HBox(10);
            row.setMinWidth(0);
            row.setAlignment(Pos.CENTER_LEFT);
            row.setPadding(new Insets(5, 0, 5, 0));

            // Avatar tròn 32px kèm chấm xanh Online ở góc dưới
            StackPane avtPane = new StackPane();
            avtPane.setPrefSize(32, 32);
            avtPane.setMinSize(32, 32);
            avtPane.setMaxSize(32, 32);
            avtPane.setAlignment(Pos.CENTER);

            UserUiModel.AvatarTone tone = JavaFXTheme.avatarTone(m.getName());
            Circle avtCircle = new Circle(16, Color.web(tone.bgHex()));
            Label lblInitials = new Label(getMemberInitials(m.getName()));
            lblInitials.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: " + tone.fgHex() + ";");
            lblInitials.setAlignment(Pos.CENTER);
            lblInitials.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
            StackPane.setAlignment(avtCircle, Pos.CENTER);
            StackPane.setAlignment(lblInitials, Pos.CENTER);
            avtPane.getChildren().addAll(avtCircle, lblInitials);

            String onlineHex = JavaFXTheme.isDarkMode() ? "#49B882" : "#2FA86E";
            String offlineHex = JavaFXTheme.isDarkMode() ? "#7E8899" : "#8C96A6";
            Circle onlineDot = new Circle(3.5, Color.web(m.isOnline() ? onlineHex : offlineHex));
            onlineDot.setStyle("-fx-stroke: -bg-subtle; -fx-stroke-width: 1.5;");
            StackPane.setAlignment(onlineDot, Pos.BOTTOM_RIGHT);
            avtPane.getChildren().add(onlineDot);

            Runnable openDmCb = (!m.isSelf() && onOpenDirectByUserId != null)
                    ? () -> onOpenDirectByUserId.accept(m.getUserId()) : null;
            Runnable blockCb = (!m.isSelf() && onBlockUserById != null)
                    ? () -> onBlockUserById.accept(m.getUserId()) : null;

            // Popover tương tác Avatar
            avtPane.setStyle("-fx-cursor: hand;");
            avtPane.setOnMouseClicked(e -> {
                JavaFXTheme.showMiniProfilePopover(
                    avtPane,
                    m.getName(),
                    m.getUsername(),
                    m.isOnline(),
                    getMemberColor(m.getName()),
                    getMemberInitials(m.getName()),
                    openDmCb,
                    blockCb
                );
            });

            VBox meta = new VBox(2);
            meta.setMinWidth(0);
            HBox nameBadgeRow = new HBox(6);
            nameBadgeRow.setMinWidth(0);
            nameBadgeRow.setAlignment(Pos.CENTER_LEFT);

            Label lblName = new Label(m.getName() + (m.isSelf() ? " (Bạn)" : ""));
            lblName.setMinWidth(0);
            lblName.setMaxWidth(Double.MAX_VALUE);
            lblName.setTextOverrun(OverrunStyle.ELLIPSIS);
            HBox.setHgrow(lblName, Priority.SOMETIMES);
            lblName.setStyle("-fx-font-size: 12.5px; -fx-font-weight: bold; -fx-text-fill: -text-normal; -fx-cursor: hand;");
            lblName.setOnMouseClicked(e -> {
                JavaFXTheme.showMiniProfilePopover(
                    lblName,
                    m.getName(),
                    m.getUsername(),
                    m.isOnline(),
                    getMemberColor(m.getName()),
                    getMemberInitials(m.getName()),
                    openDmCb,
                    blockCb
                );
            });
            nameBadgeRow.getChildren().add(lblName);

            if (m.isAdmin()) {
                Label badge = new Label("Admin");
                badge.setMinWidth(Region.USE_PREF_SIZE);
                badge.setStyle("-fx-font-size: 10px; -fx-font-weight: bold; -fx-text-fill: -admin-badge-text; -fx-background-color: -admin-badge-bg; -fx-padding: 1px 6px; -fx-background-radius: 5px;");
                nameBadgeRow.getChildren().add(badge);
            }

            Label lblUser = new Label(m.getUsername());
            lblUser.setMinWidth(0);
            lblUser.setMaxWidth(Double.MAX_VALUE);
            lblUser.setTextOverrun(OverrunStyle.ELLIPSIS);
            lblUser.setStyle("-fx-font-size: 11px; -fx-text-fill: -text-muted;");

            meta.getChildren().addAll(nameBadgeRow, lblUser);
            HBox.setHgrow(meta, Priority.ALWAYS);

            row.getChildren().addAll(avtPane, meta);

            // Nút thao tác Quản trị viên (Chỉ hiển thị cho người khác, không áp dụng cho chính mình)
            if (!m.isSelf()) {
                Button btnMore = new Button();
                btnMore.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_MORE_HORIZONTAL, 16, JavaFXTheme.IconTone.DEFAULT));
                btnMore.getStyleClass().add("btn-icon-subtle");
                btnMore.setTooltip(new Tooltip("Thao tác quản trị viên"));
                JavaFXTheme.applyIconButton(btnMore);

                // Ràng buộc bảo mật: Nút hành động chỉ hiển thị khi người dùng hiện tại có quyền Admin
                btnMore.visibleProperty().bind(isCurrentUserAdmin);
                btnMore.managedProperty().bind(isCurrentUserAdmin);

                btnMore.setOnAction(e -> {
                    ContextMenu menu = new ContextMenu();
                    JavaFXTheme.applyContextMenuTheme(menu);

                    if (!m.isAdmin()) {
                        MenuItem miAssignAdmin = new MenuItem("Gán quyền Admin nhóm");
                        miAssignAdmin.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_SHIELD, 14, JavaFXTheme.IconTone.ACCENT));
                        miAssignAdmin.setOnAction(ev -> {
                            if (onAssignAdmin != null) {
                                onAssignAdmin.accept(m.getUserId());
                            }
                        });
                        menu.getItems().add(miAssignAdmin);
                        menu.getItems().add(new SeparatorMenuItem());
                    }

                    MenuItem miRemove = new MenuItem("Xóa khỏi nhóm");
                    miRemove.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_TRASH, 14, JavaFXTheme.IconTone.DANGER));
                    miRemove.getStyleClass().add("menu-item-danger");
                    miRemove.setOnAction(ev -> {
                        boolean ok = JavaFXTheme.showDestructiveConfirmDialog(
                            primaryStage,
                            "Xác nhận loại bỏ thành viên",
                            "Xóa " + m.getUsername() + " khỏi nhóm",
                            "Bạn có chắc chắn muốn xóa thành viên " + m.getName() + " ra khỏi nhóm không?",
                            "Loại bỏ khỏi nhóm"
                        );
                        if (ok && onRemoveMember != null) {
                            onRemoveMember.accept(m.getUserId());
                        }
                    });

                    menu.getItems().add(miRemove);
                    menu.show(btnMore, javafx.geometry.Side.BOTTOM, 0, 0);
                });

                row.getChildren().add(btnMore);
            }

            membersListBox.getChildren().add(row);
        }
    }

    private void handleRenameGroup() {
        JavaFXTheme.showInputDialog(
            primaryStage,
            "Đổi tên nhóm",
            "Thay đổi tên nhóm chat",
            "Nhập tên nhóm mới:",
            groupName
        ).ifPresent(newName -> {
            String trimmed = newName.trim();
            if (!trimmed.isEmpty()) {
                this.groupName = trimmed;
                lblGroupName.setText(trimmed);
                if (onRename != null) onRename.accept(trimmed);
            }
        });
    }

    private void handleLeaveGroup() {
        boolean confirmed = JavaFXTheme.showDestructiveConfirmDialog(
            primaryStage,
            "Rời khỏi nhóm",
            "Xác nhận rời khỏi nhóm chat",
            "Bạn sẽ không thể xem hoặc nhận tin nhắn mới trong nhóm này cho đến khi được thêm lại.",
            "Rời nhóm"
        );
        if (confirmed && onLeaveGroup != null) {
            onLeaveGroup.run();
        }
    }

    public void setGroupDetail(GroupDTO group, List<GroupMemberDTO> memberDtos, long currentUserId) {
        if (group == null) {
            return;
        }
        this.groupName = group.groupName();
        this.lblGroupName.setText(group.groupName());
        this.lblTitle.setText("Thông tin nhóm");
        UserUiModel.AvatarTone groupTone = JavaFXTheme.avatarTone(group.groupName());
        this.groupAvatar.setFill(Color.web(groupTone.bgHex()));
        this.lblAvtText.setText(UserUiModel.initials(group.groupName()));
        this.lblAvtText.setStyle("-fx-font-size: 20px; -fx-font-weight: bold; -fx-text-fill: " + groupTone.fgHex() + ";");

        members.clear();
        boolean selfAdmin = false;
        if (memberDtos != null) {
            for (GroupMemberDTO dto : memberDtos) {
                boolean isSelf = dto.userId() == currentUserId;
                if (isSelf && dto.admin()) {
                    selfAdmin = true;
                }
                String displayName = dto.fullName() != null && !dto.fullName().isBlank()
                        ? dto.fullName() : "@" + dto.username();
                members.add(new MemberItem(
                        dto.userId(), displayName, "@" + dto.username(), isSelf, dto.online(), dto.admin()));
            }
        }
        isCurrentUserAdmin.set(selfAdmin);

        String encLabel = group.encrypted() ? " · Mã hóa AES-GCM" : "";
        lblCreatedDate.setText(members.size() + " thành viên" + encLabel);
        lblCreatedDate.setStyle("-fx-font-size: 11.5px; -fx-text-fill: -text-muted;");
        lblSecMembers.setText("THÀNH VIÊN (" + members.size() + ")");
        renderMembersList();
    }

    public void refreshTheme() {
        UserUiModel.AvatarTone groupTone = JavaFXTheme.avatarTone(groupName);
        this.groupAvatar.setFill(Color.web(groupTone.bgHex()));
        this.lblAvtText.setStyle("-fx-font-size: 20px; -fx-font-weight: bold; -fx-text-fill: " + groupTone.fgHex() + ";");
        renderMembersList();
    }

    public void setGroupName(String name) {
        this.groupName = name;
        this.lblGroupName.setText(name);
    }

    public BooleanProperty currentUserAdminProperty() {
        return isCurrentUserAdmin;
    }

    public void setSharedMedia(List<SharedMediaItem> items) {
        mediaGrid.getChildren().clear();
        if (items == null || items.isEmpty()) {
            mediaSection.setVisible(false);
            mediaSection.setManaged(false);
            return;
        }
        lblMediaHeader.setText("ẢNH ĐÃ CHIA SẺ (" + items.size() + ")");
        int limit = Math.min(9, items.size());
        for (int i = 0; i < limit; i++) {
            SharedMediaItem item = items.get(i);
            byte[] bytes = ImageAttachmentCodec.decodeBytes(item.image());
            ImageView iv = JavaFXTheme.createSquareThumbnail(new Image(new ByteArrayInputStream(bytes)), 60, 8);

            Button thumbBtn = new Button();
            thumbBtn.setGraphic(iv);
            thumbBtn.getStyleClass().add("media-thumb-btn");
            thumbBtn.setOnAction(e -> new ImageLightboxDialog(
                    primaryStage, item.image(), item.senderName(), item.timestamp()).show());
            Tooltip.install(thumbBtn, new Tooltip(item.image().fileName()));
            mediaGrid.getChildren().add(thumbBtn);
        }
        mediaSection.setVisible(true);
        mediaSection.setManaged(true);
    }

    private String getMemberColor(String name) {
        if (name == null || name.isEmpty()) return "#4E6BF2";
        if (name.contains("Minh")) return "#3B82F6";
        if (name.contains("Hải")) return "#10B981";
        if (name.contains("Lan Anh")) return "#EC4899";
        if (name.contains("Nam")) return "#8B5CF6";
        if (name.contains("Huy")) return "#F59E0B";
        return "#3B82F6";
    }

    private String getMemberInitials(String name) {
        if (name == null || name.isEmpty()) return "?";
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase();
        return (parts[parts.length - 2].substring(0, 1) + parts[parts.length - 1].substring(0, 1)).toUpperCase();
    }
}
