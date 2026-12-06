package damsos.server;

import damsos.common.model.*;
import damsos.common.rmi.SosService;
import damsos.common.util.Compatibilite;
import damsos.server.banque.BanqueServiceImpl;
import damsos.server.jms.JmsPublisher;

import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

public class SosServiceImpl extends UnicastRemoteObject implements SosService {
    private static final Logger LOG = Logger.getLogger(SosServiceImpl.class.getName());

    private final Map<String, Demande> demandes = new ConcurrentHashMap<>();
    private final Map<String, Donneur> donneurs = new ConcurrentHashMap<>();
    private final BanqueServiceImpl banque;
    private final JmsPublisher jms;
    private final Random rnd = new Random();
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(4, r -> {
        Thread t = new Thread(r, "simulation");
        t.setDaemon(true);
        return t;
    });

    public SosServiceImpl(BanqueServiceImpl banque, JmsPublisher jms) throws RemoteException {
        super();
        this.banque = banque;
        this.jms = jms;
    }

    // =====================================================================
    //  RMI
    // =====================================================================

    @Override
    public String creerDemande(String hopital, GroupeSanguin groupe, int poches,
                               Criticite criticite, Zone zone) {
        if (hopital == null || hopital.isBlank() || groupe == null || criticite == null || zone == null)
            throw new IllegalArgumentException("Champs obligatoires manquants");
        if (poches < 1 || poches > 50)
            throw new IllegalArgumentException("Nombre de poches invalide (1 à 50)");

        String id = "D-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        Demande d = new Demande(id, hopital, groupe, poches, criticite, zone);

        // 1) la banque de sang d'abord
        d.setReservationsBanque(banque.reserverPourZone(zone, groupe, poches));
        demandes.put(id, d);

        // 2) seules les poches manquantes déclenchent l'alerte aux donneurs
        Demande snap;
        d.getVerrou().lock();
        try {
            if (d.pochesManquantes() <= 0) d.setStatut(Statut.COUVERTE);
            d.setDernierEnvoi(System.currentTimeMillis());
            snap = d.copie();
        } finally {
            d.getVerrou().unlock();
        }
        if (snap.getStatut() == Statut.OUVERTE) jms.publierAlerte(snap);
        jms.publierStatut(snap);
        LOG.info("Demande " + id + " (" + hopital + ", " + poches + " x " + groupe + ") : banque="
                + snap.getPochesBanque() + ", manquantes=" + snap.pochesManquantes());
        return id;
    }

    @Override
    public ResultatAcceptation accepterDon(String idDemande, String idDonneur) {
        Demande d = demandes.get(idDemande);
        if (d == null) return ResultatAcceptation.DEMANDE_INTROUVABLE;
        Donneur don = donneurs.get(idDonneur);
        if (don == null) return ResultatAcceptation.NON_ELIGIBLE;

        ResultatAcceptation res;
        Demande snap = null;
        d.getVerrou().lock();                       // un verrou PAR demande
        try {
            if (d.getStatut() != Statut.OUVERTE) {
                res = ResultatAcceptation.DEMANDE_COMPLETE;
            } else if (d.getDonneurs().contains(idDonneur)) {
                res = ResultatAcceptation.DEJA_ACCEPTE;
            } else {
                synchronized (don) {                // le même donneur ne peut pas accepter 2 demandes en parallèle
                    if (!don.estEligible(d)) {
                        res = ResultatAcceptation.NON_ELIGIBLE;
                    } else {
                        boolean rapide = System.currentTimeMillis() - d.getDernierEnvoi() < 60_000;
                        d.getDonneurs().add(idDonneur);
                        don.enregistrerDon(rapide);
                        if (d.pochesManquantes() <= 0) d.setStatut(Statut.COUVERTE);
                        res = ResultatAcceptation.ACCEPTE;
                        snap = d.copie();
                    }
                }
            }
        } finally {
            d.getVerrou().unlock();
        }
        if (res == ResultatAcceptation.ACCEPTE) {   // JMS hors du verrou
            jms.publierStatut(snap);
            LOG.info("Don accepté : " + don.getNom() + " -> " + idDemande + " (" + snap.pochesCouvertes()
                    + "/" + snap.getPochesRequises() + ")");
        }
        return res;
    }

    @Override
    public void annulerDemande(String idDemande) {
        Demande d = demandes.get(idDemande);
        if (d == null) throw new IllegalArgumentException("Demande introuvable : " + idDemande);
        Demande snap = null;
        d.getVerrou().lock();
        try {
            if (d.getStatut() == Statut.OUVERTE || d.getStatut() == Statut.COUVERTE) {
                d.setStatut(Statut.ANNULEE);
                banque.restituer(d.getReservationsBanque());   // les poches retournent à la banque
                snap = d.copie();
            }
        } finally {
            d.getVerrou().unlock();
        }
        if (snap != null) {
            jms.publierStatut(snap);
            LOG.info("Demande " + idDemande + " annulée, poches restituées.");
        }
    }

    @Override
    public List<Demande> demandesActives() {
        return demandes.values().stream().filter(d -> d.getStatut() == Statut.OUVERTE)
                .map(this::snapshot).toList();
    }

    @Override
    public List<Demande> demandesDe(String hopital) {
        return demandes.values().stream().filter(d -> d.getHopital().equals(hopital))
                .map(this::snapshot)
                .sorted(Comparator.comparingLong(Demande::getCreation).reversed()).toList();
    }

    @Override
    public synchronized Donneur inscrireDonneur(String nom, GroupeSanguin groupe, Zone zone) {
        if (nom == null || nom.isBlank() || groupe == null || zone == null)
            throw new IllegalArgumentException("Nom, groupe et zone obligatoires");
        for (Donneur existant : donneurs.values())
            if (existant.getNom().equalsIgnoreCase(nom.trim())) return existant.copie();
        Donneur d = new Donneur("U-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase(),
                nom.trim(), groupe, zone);
        donneurs.put(d.getId(), d);
        LOG.info("Donneur inscrit : " + d.getNom() + " (" + groupe + ", " + zone + ")");
        return d.copie();
    }

    @Override
    public Donneur getDonneur(String idDonneur) {
        Donneur d = donneurs.get(idDonneur);
        if (d == null) throw new IllegalArgumentException("Donneur introuvable");
        return d.copie();
    }

    @Override
    public Map<String, Integer> statistiques() {
        int vies = (int) demandes.values().stream().filter(d -> d.getStatut() == Statut.COUVERTE).count();
        int dons = donneurs.values().stream().mapToInt(Donneur::getNbDons).sum();
        Map<String, Integer> s = new HashMap<>();
        s.put("viesSauvees", vies);
        s.put("donneurs", donneurs.size());
        s.put("dons", dons);
        return s;
    }

    // ---------- Mode simulation ----------

    @Override
    public void lancerSimulation(String idDemande, int nb) {
        Demande d = demandes.get(idDemande);
        if (d == null) throw new IllegalArgumentException("Demande introuvable");
        List<GroupeSanguin> compat = Compatibilite.donneursCompatibles(d.getGroupe());
        for (int i = 1; i <= nb; i++) {
            GroupeSanguin g = compat.get(rnd.nextInt(compat.size()));
            Donneur sim = inscrireDonneur("Sim-" + idDemande + "-" + i, g, zoneAleatoire(d.getZone()));
            long delai = (1 + rnd.nextInt(8)) * 2000L;     // délais identiques fréquents => vraie concurrence
            scheduler.schedule(() -> repondreSimule(idDemande, sim.getId()), delai, TimeUnit.MILLISECONDS);
        }
        LOG.info("Simulation lancée : " + nb + " donneurs virtuels pour " + idDemande);
    }

    private void repondreSimule(String idDemande, String idDonneur) {
        try {
            Demande d = demandes.get(idDemande);
            Donneur don = donneurs.get(idDonneur);
            if (d == null || don == null || d.getStatut() != Statut.OUVERTE) return;
            if (!d.getZone().dansRayon(d.getRayon(), don.getZone())) {
                // le donneur n'a pas encore reçu l'alerte (rayon trop petit) : on réessaie plus tard
                scheduler.schedule(() -> repondreSimule(idDemande, idDonneur), 2, TimeUnit.SECONDS);
                return;
            }
            LOG.info("[SIM] " + don.getNom() + " -> " + accepterDon(idDemande, idDonneur));
        } catch (Throwable t) {
            LOG.log(Level.WARNING, "Erreur de simulation : " + t, t);
        }
    }

    private Zone zoneAleatoire(Zone base) {
        int r = rnd.nextInt(10);
        if (r < 4) return base;
        if (r < 7) {
            List<Zone> proches = Zone.ZONES_DEMO.stream()
                    .filter(z -> z.getGouvernorat().equals(base.getGouvernorat()) && !z.equals(base)).toList();
            if (!proches.isEmpty()) return proches.get(rnd.nextInt(proches.size()));
            return base;
        }
        return Zone.ZONES_DEMO.get(rnd.nextInt(Zone.ZONES_DEMO.size()));
    }

    // =====================================================================
    //  Escalade (appelée toutes les 5 s par EscaladeManager)
    // =====================================================================

    public void verifierEscalades() {
        long now = System.currentTimeMillis();
        for (Demande d : demandes.values()) {
            if (d.getStatut() != Statut.OUVERTE) continue;
            Demande aPublier = null;
            boolean expiree = false;
            d.getVerrou().lock();
            try {
                if (d.getStatut() != Statut.OUVERTE) continue;
                if (now - d.getCreation() >= d.getCriticite().dureeMs()) {
                    d.setStatut(Statut.EXPIREE);
                    banque.restituer(d.getReservationsBanque());
                    expiree = true;
                    aPublier = d.copie();
                } else if (d.getRayon() < 3 && now - d.getDernierEnvoi() >= d.getCriticite().delaiEscaladeMs()) {
                    d.setRayon(d.getRayon() + 1);
                    d.setDernierEnvoi(now);
                    aPublier = d.copie();
                }
            } finally {
                d.getVerrou().unlock();
            }
            if (aPublier != null) {
                if (!expiree) {
                    LOG.info("ESCALADE : " + aPublier.getId() + " -> rayon " + aPublier.getRayon());
                    jms.publierAlerte(aPublier);
                } else {
                    LOG.info("Demande " + aPublier.getId() + " expirée.");
                }
                jms.publierStatut(aPublier);
            }
        }
    }

    // =====================================================================
    //  Persistance
    // =====================================================================

    public void importer(Map<String, Donneur> d, Map<String, Demande> dem) {
        donneurs.putAll(d);
        demandes.putAll(dem);
    }

    public Map<String, Donneur> exporterDonneurs() {
        Map<String, Donneur> m = new HashMap<>();
        donneurs.forEach((k, v) -> m.put(k, v.copie()));
        return m;
    }

    public Map<String, Demande> exporterDemandes() {
        Map<String, Demande> m = new HashMap<>();
        demandes.forEach((k, v) -> m.put(k, snapshot(v)));
        return m;
    }

    private Demande snapshot(Demande d) {
        d.getVerrou().lock();
        try { return d.copie(); } finally { d.getVerrou().unlock(); }
    }
}
