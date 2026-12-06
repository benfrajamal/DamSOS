package damsos.common.rmi;

import damsos.common.model.*;
import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.List;
import java.util.Map;

public interface SosService extends Remote {
    String creerDemande(String hopital, GroupeSanguin groupe, int poches,
                        Criticite criticite, Zone zone) throws RemoteException;
    ResultatAcceptation accepterDon(String idDemande, String idDonneur) throws RemoteException;
    void annulerDemande(String idDemande) throws RemoteException;
    List<Demande> demandesActives() throws RemoteException;
    List<Demande> demandesDe(String hopital) throws RemoteException;
    Donneur inscrireDonneur(String nom, GroupeSanguin groupe, Zone zone) throws RemoteException;
    Donneur getDonneur(String idDonneur) throws RemoteException;
    void lancerSimulation(String idDemande, int nbDonneurs) throws RemoteException;
    Map<String, Integer> statistiques() throws RemoteException;
}