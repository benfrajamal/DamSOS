package damsos.server.stockage;

import damsos.common.model.Demande;
import damsos.common.model.Donneur;
import damsos.common.model.GroupeSanguin;

import java.io.*;
import java.nio.file.*;
import java.util.HashMap;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Persistance simple : un fichier (sérialisation Java) écrit à l'arrêt et toutes les 30 s. */
public class Repository {
    private static final Logger LOG = Logger.getLogger(Repository.class.getName());
    private static final Path FICHIER = Path.of("damsos-data.bin");

    public static class Donnees implements Serializable {
        private static final long serialVersionUID = 1L;
        public Map<String, Donneur> donneurs = new HashMap<>();
        public Map<String, Demande> demandes = new HashMap<>();
        public Map<String, Map<GroupeSanguin, Integer>> stocks = new HashMap<>();
    }

    public static void sauver(Donnees d) {
        Path tmp = Path.of("damsos-data.tmp");
        try (ObjectOutputStream out = new ObjectOutputStream(Files.newOutputStream(tmp))) {
            out.writeObject(d);
        } catch (IOException e) {
            LOG.log(Level.SEVERE, "Sauvegarde impossible : " + e.getMessage(), e);
            return;
        }
        try {
            Files.move(tmp, FICHIER, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            LOG.log(Level.SEVERE, "Remplacement du fichier impossible : " + e.getMessage(), e);
        }
    }

    /** Retourne null s'il n'y a pas de sauvegarde (ou si elle est illisible). */
    public static Donnees charger() {
        if (!Files.exists(FICHIER)) return null;
        try (ObjectInputStream in = new ObjectInputStream(Files.newInputStream(FICHIER))) {
            return (Donnees) in.readObject();
        } catch (IOException | ClassNotFoundException e) {
            LOG.log(Level.WARNING, "Sauvegarde illisible, démarrage à vide : " + e.getMessage());
            return null;
        }
    }
}
