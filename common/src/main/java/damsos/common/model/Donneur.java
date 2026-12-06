package damsos.common.model;

import damsos.common.util.Compatibilite;
import damsos.common.util.JmsConstants;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class Donneur implements Serializable {
    private static final long serialVersionUID = 1L;

    private final String id;
    private final String nom;
    private final GroupeSanguin groupe;
    private final Zone zone;
    private LocalDate dernierDon;   // null = n'a jamais donné
    private int score;
    private int nbDons;
    private int eclairs;

    public Donneur(String id, String nom, GroupeSanguin groupe, Zone zone) {
        this.id = id; this.nom = nom; this.groupe = groupe; this.zone = zone;
    }

    public String getId() { return id; }
    public String getNom() { return nom; }
    public GroupeSanguin getGroupe() { return groupe; }
    public Zone getZone() { return zone; }
    public synchronized LocalDate getDernierDon() { return dernierDon; }
    public synchronized int getScore() { return score; }
    public synchronized int getNbDons() { return nbDons; }

    public synchronized void setDernierDon(LocalDate d) { this.dernierDon = d; }

    public synchronized LocalDate prochainDonPossible() {
        return dernierDon == null ? LocalDate.now() : dernierDon.plusMonths(JmsConstants.MOIS_ENTRE_DONS);
    }

    public synchronized boolean peutDonnerMaintenant() {
        return !prochainDonPossible().isAfter(LocalDate.now());
    }

    /** Règle d'éligibilité vérifiée côté serveur : groupe compatible + dernier don assez ancien. */
    public synchronized boolean estEligible(Demande d) {
        return Compatibilite.peutDonnerA(groupe).contains(d.getGroupe()) && peutDonnerMaintenant();
    }

    public synchronized void enregistrerDon(boolean reponseRapide) {
        nbDons++;
        score += reponseRapide ? 15 : 10;
        if (reponseRapide) eclairs++;
        dernierDon = LocalDate.now();
    }

    public synchronized List<String> badges() {
        List<String> b = new ArrayList<>();
        if (nbDons >= 3) b.add("Sauveur");
        if (eclairs >= 1) b.add("Éclair");
        return b;
    }

    public synchronized Donneur copie() {
        Donneur c = new Donneur(id, nom, groupe, zone);
        c.dernierDon = dernierDon; c.score = score; c.nbDons = nbDons; c.eclairs = eclairs;
        return c;
    }
}

