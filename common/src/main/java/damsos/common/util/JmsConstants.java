package damsos.common.util;

public final class JmsConstants {
    private JmsConstants() {}
    public static final String CONNECTION_FACTORY = "ConnectionFactory";
    public static final String TOPIC_ALERTES = "sos.alertes";
    public static final String TOPIC_STATUTS = "sos.statuts";
    public static final String TOPIC_STOCKS = "sos.stocks";
    public static final int SEUIL_STOCK_BAS = 5;
    public static final int MOIS_ENTRE_DONS = 3;
    public static final int RMI_PORT = 1099;
}