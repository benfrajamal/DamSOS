package damsos.server.escalade;

import damsos.server.SosServiceImpl;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Toutes les 5 s, demande au service d'élargir le rayon des demandes restées sans réponse. */
public class EscaladeManager {
    private static final Logger LOG = Logger.getLogger(EscaladeManager.class.getName());

    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "escalade");
        t.setDaemon(true);
        return t;
    });

    public void demarrer(SosServiceImpl service) {
        scheduler.scheduleWithFixedDelay(() -> {
            try { service.verifierEscalades(); }
            catch (Throwable t) { LOG.log(Level.SEVERE, "Erreur d'escalade : " + t, t); } // ne jamais tuer la tâche
        }, 5, 5, TimeUnit.SECONDS);
        LOG.info("Escalade automatique démarrée.");
    }

    public void arreter() { scheduler.shutdownNow(); }
}

