package admin;

import admin.presentation.AdminApplication;
import javafx.application.Application;

/** Điểm vào của Admin.jar; không kế thừa Application để tránh lỗi "JavaFX runtime components are missing". */
public final class AdminLauncher {
    private AdminLauncher() {
    }

    public static void main(String[] args) {
        Application.launch(AdminApplication.class, args);
    }
}
