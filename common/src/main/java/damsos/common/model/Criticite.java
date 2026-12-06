package damsos.common.model;

public enum Criticite {
    CRITIQUE(30 * 60_000L, 20_000L),
    URGENT(2 * 3_600_000L, 40_000L),
    NORMAL(24 * 3_600_000L, 60_000L);

    private final long dureeMs;
    private final long delaiEscaladeMs;
    Criticite(long dureeMs, long delaiEscaladeMs) {
        this.dureeMs = dureeMs; this.delaiEscaladeMs = delaiEscaladeMs;
    }
    public long dureeMs() { return dureeMs; }
    public long delaiEscaladeMs() { return delaiEscaladeMs; }
}
