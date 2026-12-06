package damsos.hospital;

import javafx.application.Platform;
import javafx.scene.control.Alert;

import java.rmi.RemoteException;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Exécute les appels réseau hors du thread JavaFX, puis revient dessus avec Platform.runLater. */
final class Async {
    private static final Logger LOG = Logger.getLogger(Async.class.getName());
    private Async() {}

    static <T> void run(Callable<T> travail, Consumer<T> succes, Consumer<Exception> erreur) {
        Thread t = new Thread(() -> {
            try {
                T r = travail.call();
                Platform.runLater(() -> succes.accept(r));
            } catch (Exception e) {
                LOG.log(Level.WARNING, "Appel échoué : " + e);
                Platform.runLater(() -> erreur.accept(e));
            }
        }, "appel-rmi");
        t.setDaemon(true);
        t.start();
    }

    /** Avec boîte de dialogue en cas d'erreur. */
    static <T> void run(Callable<T> travail, Consumer<T> succes) {
        run(travail, succes, e -> erreur(message(e)));
    }

    /** Sans dialogue (rafraîchissements automatiques). */
    static <T> void silencieux(Callable<T> travail, Consumer<T> succes) {
        run(travail, succes, e -> { });
    }

    static String message(Exception e) {
        if (e instanceof RemoteException)
            return "Serveur DamSOS injoignable. Vérifiez qu'il est démarré, puis réessayez.";
        return e.getMessage() == null ? e.toString() : e.getMessage();
    }

    static void erreur(String msg) { new Alert(Alert.AlertType.ERROR, msg).show(); }
    static void info(String msg) { new Alert(Alert.AlertType.INFORMATION, msg).show(); }
}
