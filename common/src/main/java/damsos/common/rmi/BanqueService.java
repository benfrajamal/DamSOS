package damsos.common.rmi;

import damsos.common.model.BanqueInfo;
import damsos.common.model.GroupeSanguin;
import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.List;

public interface BanqueService extends Remote {
    List<BanqueInfo> listerBanques() throws RemoteException;
    BanqueInfo consulterStock(String idBanque) throws RemoteException;
    void ajouterPoches(String idBanque, GroupeSanguin groupe, int nb) throws RemoteException;
    boolean retirerPoches(String idBanque, GroupeSanguin groupe, int nb) throws RemoteException;
}
