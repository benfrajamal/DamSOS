package damsos.server.jms;

import damsos.common.model.Demande;
import damsos.common.model.GroupeSanguin;
import damsos.common.model.Zone;
import damsos.common.util.JmsConstants;

import javax.jms.*;
import javax.naming.InitialContext;
import javax.naming.NamingException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Publie sur les 3 Topics (alertes, statuts, stocks). Les envois sont asynchrones :
 * un appel RMI n'est jamais bloqué par le broker. Si le broker est arrêté,
 * la connexion est refaite automatiquement à l'envoi suivant.
 */
public class JmsPublisher implements AutoCloseable {
    private static final Logger LOG = Logger.getLogger(JmsPublisher.class.getName());

    @FunctionalInterface
    private interface Remplisseur { void remplir(MapMessage m) throws JMSException; }

    private final boolean actif;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "jms-publisher");
        t.setDaemon(true);
        return t;
    });

    private InitialContext ctx;
    private Connection connection;
    private Session session;
    private final Map<String, MessageProducer> producers = new HashMap<>();

    public JmsPublisher() { this(true); }

    /** actif = false : ne fait rien (utile pour les tests unitaires sans broker). */
    public JmsPublisher(boolean actif) { this.actif = actif; }

    public void publierAlerte(Demande d) {
        envoyer(JmsConstants.TOPIC_ALERTES, d.getCriticite().dureeMs(), m -> {
            m.setString("idDemande", d.getId());
            m.setString("hopital", d.getHopital());
            m.setString("groupe", d.getGroupe().name());
            m.setInt("poches", d.pochesManquantes());
            m.setString("criticite", d.getCriticite().name());
            m.setString("ville", d.getZone().getVille());
            m.setStringProperty("groupePatient", d.getGroupe().name());
            m.setStringProperty("ville", d.getZone().getVille());
            m.setStringProperty("gouvernorat", d.getZone().getGouvernorat());
            m.setIntProperty("rayon", d.getRayon());
        });
    }

    public void publierStatut(Demande d) {
        envoyer(JmsConstants.TOPIC_STATUTS, 3_600_000L, m -> {
            m.setString("idDemande", d.getId());
            m.setString("statut", d.getStatut().name());
            m.setInt("pochesRequises", d.getPochesRequises());
            m.setInt("pochesBanque", d.getPochesBanque());
            m.setInt("pochesDonneurs", d.getDonneurs().size());
            m.setStringProperty("hopital", d.getHopital());
            m.setStringProperty("statut", d.getStatut().name());
        });
    }

    public void publierStock(String idBanque, String nomBanque, Zone zone,
                             GroupeSanguin groupe, int quantite, boolean baisse) {
        boolean bas = baisse && quantite < JmsConstants.SEUIL_STOCK_BAS;
        envoyer(JmsConstants.TOPIC_STOCKS, 6 * 3_600_000L, m -> {
            m.setString("idBanque", idBanque);
            m.setString("nomBanque", nomBanque);
            m.setString("groupe", groupe.name());
            m.setInt("quantite", quantite);
            m.setStringProperty("type", bas ? "STOCK_BAS" : "MAJ");
            m.setStringProperty("groupeStock", groupe.name());
            m.setStringProperty("ville", zone.getVille());
            m.setStringProperty("gouvernorat", zone.getGouvernorat());
        });
    }

    private void envoyer(String topicName, long ttlMs, Remplisseur remplisseur) {
        if (!actif) return;
        executor.submit(() -> {
            for (int essai = 1; essai <= 3; essai++) {
                try {
                    connecter();
                    MapMessage m = session.createMapMessage();
                    remplisseur.remplir(m);
                    MessageProducer p = producer(topicName);
                    p.setTimeToLive(ttlMs);
                    p.send(m);
                    return;
                } catch (JMSException | NamingException e) {
                    LOG.log(Level.WARNING, "Envoi JMS impossible sur " + topicName
                            + " (essai " + essai + "/3) : " + e.getMessage());
                    fermerConnexion();
                    try { Thread.sleep(2000); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); return; }
                }
            }
            LOG.severe("Message abandonné sur " + topicName + " : le broker est injoignable.");
        });
    }

    private void connecter() throws NamingException, JMSException {
        if (connection != null) return;
        ctx = new InitialContext();   // lit jndi.properties
        ConnectionFactory cf = (ConnectionFactory) ctx.lookup(JmsConstants.CONNECTION_FACTORY);
        connection = cf.createConnection();
        connection.start();
        session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);
        LOG.info("Connecté au broker JMS.");
    }

    private MessageProducer producer(String topicName) throws NamingException, JMSException {
        MessageProducer p = producers.get(topicName);
        if (p == null) {
            Topic topic = (Topic) ctx.lookup(topicName);
            p = session.createProducer(topic);
            producers.put(topicName, p);
        }
        return p;
    }

    private void fermerConnexion() {
        producers.clear();
        try { if (connection != null) connection.close(); } catch (JMSException ignore) { }
        try { if (ctx != null) ctx.close(); } catch (NamingException ignore) { }
        connection = null; session = null; ctx = null;
    }

    @Override public void close() {
        executor.submit(this::fermerConnexion);
        executor.shutdown();
    }
}
