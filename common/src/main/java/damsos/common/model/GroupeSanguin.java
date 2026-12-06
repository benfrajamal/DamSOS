package damsos.common.model;

public enum GroupeSanguin {
    O_NEG("O-"), O_POS("O+"), A_NEG("A-"), A_POS("A+"),
    B_NEG("B-"), B_POS("B+"), AB_NEG("AB-"), AB_POS("AB+");

    private final String libelle;
    GroupeSanguin(String libelle) { this.libelle = libelle; }
    @Override public String toString() { return libelle; }
}