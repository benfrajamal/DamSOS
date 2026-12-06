package damsos.hospital;

import damsos.common.util.JmsConstants;

import javax.jms.*;
import javax.naming.InitialContext;
import javax.naming.NamingException;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Connexion JMS d'un client. Les noms (ConnectionFactory, Topics) viennent de jndi.properties.
 * Le transport "failover:" reconnecte automatiquement si le broker redémarre.
 */
public class JmsClient implements AutoCloseable {
    private static final Logger LOG = Logger.getLogger(JmsClient.class.getName());

    @FunctionalInterface
    public interface Handler { void on(MapMessage m) throws JMSException; }

    private InitialContext ctx;
    private Connection connection;
    private Session session;

    /** clientId : obligatoire pour les abonnements durables (doit être unique par donneur). */
    public void connecter(String clientId) throws NamingException, JMSException {
        ctx = new InitialContext();
        ConnectionFactory cf = (ConnectionFactory) ctx.lookup(JmsConstants.CONNECTION_FACTORY);
        connection = cf.createConnection();
        if (clientId != null) connection.setClientID(clientId);
        connection.setExceptionListener(e -> LOG.log(Level.WARNING, "Problème JMS : " + e.getMessage()));
        session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);
    }

    /** nomDurable == null : abonnement normal ; sinon abonnement durable (messages gardés hors ligne). */
    public void abonner(String topicName, String selecteur, String nomDurable, Handler handler)
            throws NamingException, JMSException {
        Topic topic = (Topic) ctx.lookup(topicName);
        MessageConsumer consumer = (nomDurable == null)
                ? session.createConsumer(topic, selecteur)
                : session.createDurableSubscriber(topic, nomDurable, selecteur, false);
        consumer.setMessageListener(msg -> {
            try {
                if (msg instanceof MapMessage mm) handler.on(mm);
            } catch (JMSException e) {
                LOG.log(Level.WARNING, "Message illisible : " + e.getMessage());
            }
        });
    }

    /** À appeler après tous les abonnements. */
    public void demarrer() throws JMSException { connection.start(); }

    @Override public void close() {
        try { if (connection != null) connection.close(); } catch (JMSException e) { LOG.warning(e.getMessage()); }
    }
}

