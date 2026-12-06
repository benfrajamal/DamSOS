package damsos.common.util;

import damsos.common.model.GroupeSanguin;

import java.util.*;

import static damsos.common.model.GroupeSanguin.*;

public final class Compatibilite {
    private Compatibilite() {}

    private static final Map<GroupeSanguin, Set<GroupeSanguin>> PEUT_DONNER_A = new EnumMap<>(GroupeSanguin.class);

    static {
        PEUT_DONNER_A.put(O_NEG, EnumSet.allOf(GroupeSanguin.class));
        PEUT_DONNER_A.put(O_POS, EnumSet.of(O_POS, A_POS, B_POS, AB_POS));
        PEUT_DONNER_A.put(A_NEG, EnumSet.of(A_NEG, A_POS, AB_NEG, AB_POS));
        PEUT_DONNER_A.put(A_POS, EnumSet.of(A_POS, AB_POS));
        PEUT_DONNER_A.put(B_NEG, EnumSet.of(B_NEG, B_POS, AB_NEG, AB_POS));
        PEUT_DONNER_A.put(B_POS, EnumSet.of(B_POS, AB_POS));
        PEUT_DONNER_A.put(AB_NEG, EnumSet.of(AB_NEG, AB_POS));
        PEUT_DONNER_A.put(AB_POS, EnumSet.of(AB_POS));
    }

    public static Set<GroupeSanguin> peutDonnerA(GroupeSanguin donneur) {
        return PEUT_DONNER_A.get(donneur);
    }

    /** Groupes utilisables pour un patient : groupe exact d'abord, O- en dernier (donneur universel à préserver). */
    public static List<GroupeSanguin> donneursCompatibles(GroupeSanguin patient) {
        List<GroupeSanguin> res = new ArrayList<>();
        for (GroupeSanguin g : GroupeSanguin.values())
            if (PEUT_DONNER_A.get(g).contains(patient)) res.add(g);
        res.sort(Comparator.comparingInt(g -> g == patient ? 0 : g == O_NEG ? 2 : 1));
        return res;
    }
}
