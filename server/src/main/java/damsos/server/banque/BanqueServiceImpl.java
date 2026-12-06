package damsos.server.banque;

import damsos.common.model.BanqueInfo;
import damsos.common.model.GroupeSanguin;
import damsos.common.model.Zone;
import damsos.common.rmi.BanqueService;
import damsos.server.jms.JmsPublisher;

import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

public class BanqueServiceImpl extends UnicastRemoteObject implements BanqueService {
    private static final Logger LOG = Logger.getLogger(BanqueServiceImpl.class.getName());

    private final Map<String, BanqueSang> banques = new ConcurrentHashMap<>();
    private final JmsPublisher jms;

    public BanqueServiceImpl(JmsPublisher jms, boolean donneesDemo) throws RemoteException {
        super();
        this.jms = jms;
        if (donneesDemo) initDemo();
    }

    private void initDemo() {
        BanqueSang sfax = new BanqueSang("B1", "CRTS Sfax", new Zone("Sfax-Ville", "Sfax"));
        BanqueSang tunis = new BanqueSang("B2", "CRTS Tunis", new Zone("Tunis", "Tunis"));
        BanqueSang bizerte = new BanqueSang("B3", "CRTS Bizerte", new Zone("Bizerte", "Bizerte"));
        for (GroupeSanguin g : GroupeSanguin.values()) {
            sfax.ajouter(g, 6);
            tunis.ajouter(g, 10);
            bizerte.ajouter(g, 4);
        }
        sfax.retirer(GroupeSanguin.O_NEG, 4);   // Sfax : seulement 2 O- (pratique pour la démo)
        for (BanqueSang b : List.of(sfax, tunis, bizerte)) banques.put(b.getId(), b);
    }

    // ---------- RMI ----------

    @Override public List<BanqueInfo> listerBanques() {
        return banques.values().stream().map(BanqueSang::info)
                .sorted(Comparator.comparing(BanqueInfo::id)).toList();
    }

    @Override public BanqueInfo consulterStock(String idBanque) { return trouver(idBanque).info(); }

    @Override public void ajouterPoches(String idBanque, GroupeSanguin groupe, int nb) {
        if (nb <= 0) throw new IllegalArgumentException("Quantité invalide");
        BanqueSang b = trouver(idBanque);
        b.ajouter(groupe, nb);
        publier(b, groupe, false);          // JMS hors du verrou
    }

    @Override public boolean retirerPoches(String idBanque, GroupeSanguin groupe, int nb) {
        if (nb <= 0) throw new IllegalArgumentException("Quantité invalide");
        BanqueSang b = trouver(idBanque);
        boolean ok = b.retirer(groupe, nb);
        if (ok) publier(b, groupe, true);
        return ok;
    }

    // ---------- Méthodes internes (utilisées par SosServiceImpl, non distantes) ----------

    /** Réserve des poches : banques de la même ville d'abord, puis du même gouvernorat (pas de transfert national). */
    public Map<String, Map<GroupeSanguin, Integer>> reserverPourZone(Zone zone, GroupeSanguin patient, int n) {
        Map<String, Map<GroupeSanguin, Integer>> total = new HashMap<>();
        int restant = n;
        for (BanqueSang b : banquesTrieesParProximite(zone)) {
            if (restant == 0) break;
            if (!b.getZone().getGouvernorat().equals(zone.getGouvernorat())) continue;
            Map<GroupeSanguin, Integer> pris = b.reserver(patient, restant);
            if (pris.isEmpty()) continue;
            total.put(b.getId(), pris);
            restant -= pris.values().stream().mapToInt(Integer::intValue).sum();
            pris.keySet().forEach(g -> publier(b, g, true));
        }
        LOG.info("Réservation banque : " + total);
        return total;
    }

    public void restituer(Map<String, Map<GroupeSanguin, Integer>> reservations) {
        reservations.forEach((idBanque, poches) -> {
            BanqueSang b = banques.get(idBanque);
            if (b == null) return;
            b.restituer(poches);
            poches.keySet().forEach(g -> publier(b, g, false));
        });
    }

    public Map<String, Map<GroupeSanguin, Integer>> exporterStocks() {
        Map<String, Map<GroupeSanguin, Integer>> res = new HashMap<>();
        banques.forEach((id, b) -> res.put(id, b.info().stock()));
        return res;
    }

    public void importerStocks(Map<String, Map<GroupeSanguin, Integer>> sauvegarde) {
        sauvegarde.forEach((id, stock) -> {
            BanqueSang b = banques.get(id);
            if (b != null) b.charger(stock);
        });
    }

    private List<BanqueSang> banquesTrieesParProximite(Zone zone) {
        List<BanqueSang> l = new ArrayList<>(banques.values());
        l.sort(Comparator.comparingInt(b -> b.getZone().getVille().equals(zone.getVille()) ? 0
                : b.getZone().getGouvernorat().equals(zone.getGouvernorat()) ? 1 : 2));
        return l;
    }

    private BanqueSang trouver(String idBanque) {
        BanqueSang b = banques.get(idBanque);
        if (b == null) throw new IllegalArgumentException("Banque introuvable : " + idBanque);
        return b;
    }

    private void publier(BanqueSang b, GroupeSanguin g, boolean baisse) {
        jms.publierStock(b.getId(), b.getNom(), b.getZone(), g, b.quantite(g), baisse);
    }
}

