package damsos.hospital;

import damsos.common.rmi.BanqueService;
import damsos.common.rmi.SosService;
import damsos.common.util.JmsConstants;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;

/** Accès RMI au serveur (l'interface graphique ne connaît que cette classe). */
public class ClientService {
    private volatile SosService sos;
    private volatile BanqueService banque;

    public void connecter() throws Exception {
        String host = System.getProperty("damsos.host", "localhost");
        Registry registry = LocateRegistry.getRegistry(host, JmsConstants.RMI_PORT);
        sos = (SosService) registry.lookup("SosService");
        banque = (BanqueService) registry.lookup("BanqueService");
    }

    public SosService sos() { return sos; }
    public BanqueService banque() { return banque; }
}

