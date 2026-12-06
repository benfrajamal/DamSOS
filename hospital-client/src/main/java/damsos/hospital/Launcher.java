package damsos.hospital;

import javafx.application.Application;

/** Ne doit PAS étendre Application (évite l'erreur « JavaFX runtime components are missing »). */
public class Launcher {
    public static void main(String[] args) {
        Application.launch(HospitalApp.class, args);
    }
}
