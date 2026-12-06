package damsos.common.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

public class Demande implements Serializable {
    private static final long serialVersionUID = 1L;

    private final String id;
    private final String hopital;
    private final GroupeSanguin groupe;
    private final int pochesRequises;
    private final Criticite criticite;
    private final Zone zone;
    private final long creation;

    private int rayon = 1;
    private Statut statut = Statut.OUVERTE;
    private long dernierEnvoi;
    private List<String> donneurs = new ArrayList<>();
    /** idBanque -> (groupe -> nombre de poches réservées). */
    private Map<String, Map<GroupeSanguin, Integer>> reservationsBanque = new HashMap<>();
    private int pochesBanque;

    /** Verrou propre à la demande : transient, jamais sérialisé. */
    private transient ReentrantLock verrou;

    public Demande(String id, String hopital, GroupeSanguin groupe, int pochesRequises,
                   Criticite criticite, Zone zone) {
        this.id = id;
        this.hopital = hopital;
        this.groupe = groupe;
        this.pochesRequises = pochesRequises;
        this.criticite = criticite;
        this.zone = zone;
        this.creation = System.currentTimeMillis();
        this.dernierEnvoi = this.creation;
    }

    private Demande(Demande o) {
        this(o.id, o.hopital, o.groupe, o.pochesRequises, o.criticite, o.zone, o.creation);
        this.rayon = o.rayon;
        this.statut = o.statut;
        this.dernierEnvoi = o.dernierEnvoi;
        this.donneurs = new ArrayList<>(o.donneurs);
        this.pochesBanque = o.pochesBanque;
        for (var e : o.reservationsBanque.entrySet())
            this.reservationsBanque.put(e.getKey(), new EnumMap<>(e.getValue()));
    }

    private Demande(String id, String hopital, GroupeSanguin groupe, int poches,
                    Criticite criticite, Zone zone, long creation) {
        this.id = id; this.hopital = hopital; this.groupe = groupe; this.pochesRequises = poches;
        this.criticite = criticite; this.zone = zone; this.creation = creation;
    }

    /** Copie indépendante (à appeler sous verrou) : c'est elle qu'on envoie par RMI / JMS. */
    public Demande copie() { return new Demande(this); }

    public synchronized ReentrantLock getVerrou() {
        if (verrou == null) verrou = new ReentrantLock();
        return verrou;
    }

    public String getId() { return id; }
    public String getHopital() { return hopital; }
    public GroupeSanguin getGroupe() { return groupe; }
    public int getPochesRequises() { return pochesRequises; }
    public Criticite getCriticite() { return criticite; }
    public Zone getZone() { return zone; }
    public long getCreation() { return creation; }
    public int getRayon() { return rayon; }
    public void setRayon(int rayon) { this.rayon = rayon; }
    public Statut getStatut() { return statut; }
    public void setStatut(Statut statut) { this.statut = statut; }
    public long getDernierEnvoi() { return dernierEnvoi; }
    public void setDernierEnvoi(long t) { this.dernierEnvoi = t; }
    public List<String> getDonneurs() { return donneurs; }
    public int getPochesBanque() { return pochesBanque; }
    public Map<String, Map<GroupeSanguin, Integer>> getReservationsBanque() { return reservationsBanque; }

    public void setReservationsBanque(Map<String, Map<GroupeSanguin, Integer>> r) {
        this.reservationsBanque = r;
        int total = 0;
        for (Map<GroupeSanguin, Integer> m : r.values())
            for (int n : m.values()) total += n;
        this.pochesBanque = total;
    }

    public int pochesCouvertes() { return pochesBanque + donneurs.size(); }
    public int pochesManquantes() { return Math.max(0, pochesRequises - pochesCouvertes()); }

    public long tempsRestantMs() {
        return Math.max(0, creation + criticite.dureeMs() - System.currentTimeMillis());
    }
}

