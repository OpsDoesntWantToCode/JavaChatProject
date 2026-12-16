package admin.presentation;

import admin.network.AdminClientException;

import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.util.Duration;

/** Tiện ích bất đồng bộ cho View Admin: khe "mới nhất thắng" và debounce. */
final class AdminAsync {
    private static final Logger LOG = Logger.getLogger(AdminAsync.class.getName());

    private AdminAsync() {
    }

    /** Một khe request: chỉ kết quả của lần gọi mới nhất được giao, trên FX thread. */
    static final class Latest {
        private final Node owner;
        private long generation;

        Latest(Node owner) {
            this.owner = owner;
        }

        <T> void run(Supplier<CompletableFuture<T>> call, Consumer<T> onSuccess, Consumer<String> onError) {
            long mine = ++generation;
            CompletableFuture<T> future;
            try {
                future = call.get();
            } catch (RuntimeException ex) {
                future = CompletableFuture.failedFuture(ex);
            }
            future.whenComplete((value, error) -> Platform.runLater(() -> {
                if (mine != generation || owner.getScene() == null) {
                    return;
                }
                if (error == null) {
                    onSuccess.accept(value);
                } else if (AdminClientException.isNetwork(error)) {
                    LOG.log(Level.FINE, "Bỏ qua lỗi mạng: {0}", error.toString());
                } else {
                    onError.accept(AdminClientException.messageOf(error));
                }
            }));
        }

        /** Tăng thế hệ: bỏ kết quả đang chờ. */
        void cancel() {
            generation++;
        }
    }

    /** Hoãn action tới khi ngừng kích hoạt 300 ms; chạy trên FX thread. */
    static final class Debouncer {
        private final PauseTransition pause = new PauseTransition(Duration.millis(300));
        private final Runnable action;
        private boolean suppressed;

        Debouncer(Runnable action) {
            this.action = action;
            pause.setOnFinished(event -> action.run());
        }

        void trigger() {
            if (!suppressed) {
                pause.playFromStart();
            }
        }

        void now() {
            if (!suppressed) {
                pause.stop();
                action.run();
            }
        }

        void stop() {
            pause.stop();
        }

        void suppressDuring(Runnable updates) {
            boolean prev = suppressed;
            suppressed = true;
            try {
                updates.run();
            } finally {
                suppressed = prev;
            }
        }
    }
}
