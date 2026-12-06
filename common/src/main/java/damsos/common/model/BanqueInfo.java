package damsos.common.model;

import java.io.Serializable;
import java.util.Map;

public record BanqueInfo(String id, String nom, Zone zone, Map<GroupeSanguin, Integer> stock)
        implements Serializable {
    @Override public String toString() { return nom + " - " + zone.getVille(); }
}