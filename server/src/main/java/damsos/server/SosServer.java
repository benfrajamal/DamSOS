package damsos.server;

import damsos.common.rmi.BanqueService;
import damsos.common.rmi.SosService;
import damsos.common.util.JmsConstants;
import damsos.server.banque.BanqueServiceImpl;
import damsos.server.escalade.EscaladeManager;
import damsos.server.jms.JmsPublisher;
import damsos.server.stockage.Repository;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

public class SosServer {
    private static final Logger LOG = Logger.getLogger(SosServer.class.getName());

    public static void main(String[] args) {
        try {
            // adresse annoncée aux clients RMI (surchargeable avec -Djava.rmi.server.hostname=<IP>)
            System.setProperty("java.rmi.server.hostname",
                    System.getProperty("java.rmi.server.hostname", "127.0.0.1"));

            JmsPublisher jms = new JmsPublisher();
            BanqueServiceImpl banque = new BanqueServiceImpl(jms, true);
            SosServiceImpl sos = new SosServiceImpl(banque, jms);

            Repository.Donnees sauvegarde = Repository.charger();
            if (sauvegarde != null) {
                sos.importer(sauvegarde.donneurs, sauvegarde.demandes);
                banque.importerStocks(sauvegarde.stocks);
                LOG.info("Données restaurées : " + sauvegarde.donneurs.size() + " donneurs, "
                        + sauvegarde.demandes.size() + " demandes.");
            }

            Registry registry = LocateRegistry.createRegistry(JmsConstants.RMI_PORT);
            registry.rebind("BanqueService", (BanqueService) banque);
            registry.rebind("SosService", (SosService) sos);

            EscaladeManager escalade = new EscaladeManager();
            escalade.demarrer(sos);

            Runnable sauver = () -> Repository.sauver(snapshot(sos, banque));
            ScheduledExecutorService auto = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "sauvegarde"); t.setDaemon(true); return t;
            });
            auto.scheduleWithFixedDelay(sauver, 30, 30, TimeUnit.SECONDS);
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                sauver.run();
                escalade.arreter();
                jms.close();
            }));

            LOG.info("Serveur DamSOS prêt (RMI port " + JmsConstants.RMI_PORT + ").");
        } catch (Exception e) {
            LOG.log(Level.SEVERE, "Démarrage impossible : " + e.getMessage(), e);
            System.exit(1);
        }
    }

    private static Repository.Donnees snapshot(SosServiceImpl sos, BanqueServiceImpl banque) {
        Repository.Donnees d = new Repository.Donnees();
        d.donneurs = sos.exporterDonneurs();
        d.demandes = sos.exporterDemandes();
        d.stocks = banque.exporterStocks();
        return d;
    }
}

