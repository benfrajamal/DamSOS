package damsos.common.model;

import java.io.Serializable;
import java.util.List;
import java.util.Objects;

public class Zone implements Serializable {
    private static final long serialVersionUID = 1L;

    public static final List<Zone> ZONES_DEMO = List.of(
            new Zone("Sfax-Ville", "Sfax"), new Zone("Sfax-Sud", "Sfax"),
            new Zone("Tunis", "Tunis"), new Zone("Ariana", "Ariana"),
            new Zone("Sousse", "Sousse"), new Zone("Monastir", "Monastir"),
            new Zone("Bizerte", "Bizerte"), new Zone("Menzel-Bourguiba", "Bizerte"),
            new Zone("Gabes", "Gabes"));

    private final String ville;
    private final String gouvernorat;

    public Zone(String ville, String gouvernorat) {
        this.ville = ville;
        this.gouvernorat = gouvernorat;
    }

    public String getVille() { return ville; }
    public String getGouvernorat() { return gouvernorat; }

    /** Rayon 1 = même ville, 2 = même gouvernorat, 3 = national. */
    public boolean dansRayon(int rayon, Zone autre) {
        return switch (rayon) {
            case 1 -> ville.equals(autre.ville);
            case 2 -> gouvernorat.equals(autre.gouvernorat);
            default -> true;
        };
    }

    @Override public boolean equals(Object o) {
        return o instanceof Zone z && ville.equals(z.ville) && gouvernorat.equals(z.gouvernorat);
    }
    @Override public int hashCode() { return Objects.hash(ville, gouvernorat); }
    @Override public String toString() { return ville + " (" + gouvernorat + ")"; }
}
