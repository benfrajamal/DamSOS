package damsos.server.banque;

import damsos.common.model.BanqueInfo;
import damsos.common.model.GroupeSanguin;
import damsos.common.model.Zone;
import damsos.common.util.Compatibilite;

import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

/** Banque de sang côté serveur uniquement (avec son verrou). Les clients ne voient que BanqueInfo. */
public class BanqueSang {
    private final String id;
    private final String nom;
    private final Zone zone;
    private final Map<GroupeSanguin, Integer> stock = new EnumMap<>(GroupeSanguin.class);
    private final ReentrantLock verrou = new ReentrantLock();

    public BanqueSang(String id, String nom, Zone zone) {
        this.id = id; this.nom = nom; this.zone = zone;
        for (GroupeSanguin g : GroupeSanguin.values()) stock.put(g, 0);
    }

    public String getId() { return id; }
    public String getNom() { return nom; }
    public Zone getZone() { return zone; }

    public void ajouter(GroupeSanguin g, int nb) {
        verrou.lock();
        try { stock.merge(g, nb, Integer::sum); } finally { verrou.unlock(); }
    }

    /** Retire nb poches du groupe g seulement si le stock suffit (vérification + retrait atomiques). */
    public boolean retirer(GroupeSanguin g, int nb) {
        verrou.lock();
        try {
            if (stock.get(g) < nb) return false;
            stock.merge(g, -nb, Integer::sum);
            return true;
        } finally { verrou.unlock(); }
    }

    /** Prend jusqu'à 'voulu' poches compatibles avec le patient. Retourne ce qui a été pris, par groupe. */
    public Map<GroupeSanguin, Integer> reserver(GroupeSanguin patient, int voulu) {
        verrou.lock();
        try {
            Map<GroupeSanguin, Integer> pris = new EnumMap<>(GroupeSanguin.class);
            int restant = voulu;
            for (GroupeSanguin g : Compatibilite.donneursCompatibles(patient)) {
                if (restant == 0) break;
                int n = Math.min(stock.get(g), restant);
                if (n > 0) {
                    stock.merge(g, -n, Integer::sum);
                    pris.put(g, n);
                    restant -= n;
                }
            }
            return pris;
        } finally { verrou.unlock(); }
    }

    public void restituer(Map<GroupeSanguin, Integer> poches) {
        verrou.lock();
        try { poches.forEach((g, n) -> stock.merge(g, n, Integer::sum)); }
        finally { verrou.unlock(); }
    }

    public int quantite(GroupeSanguin g) {
        verrou.lock();
        try { return stock.get(g); } finally { verrou.unlock(); }
    }

    public void charger(Map<GroupeSanguin, Integer> sauvegarde) {
        verrou.lock();
        try { sauvegarde.forEach(stock::put); } finally { verrou.unlock(); }
    }

    public BanqueInfo info() {
        verrou.lock();
        try { return new BanqueInfo(id, nom, zone, new EnumMap<>(stock)); }
        finally { verrou.unlock(); }
    }
}

