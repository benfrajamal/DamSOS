package damsos.comon;

import damsos.common.model.*;
import damsos.common.util.Compatibilite;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static damsos.common.model.GroupeSanguin.*;
import static org.junit.jupiter.api.Assertions.*;

class CompatibiliteTest {
    @Test void oNegDonneATous() {
        assertEquals(8, Compatibilite.peutDonnerA(O_NEG).size());
    }

    @Test void abPosNeDonneQuAAbPos() {
        assertEquals(1, Compatibilite.peutDonnerA(AB_POS).size());
        assertTrue(Compatibilite.peutDonnerA(AB_POS).contains(AB_POS));
    }

    @Test void groupeExactDabordONegEnDernier() {
        List<GroupeSanguin> l = Compatibilite.donneursCompatibles(A_POS);
        assertEquals(A_POS, l.get(0));
        assertEquals(O_NEG, l.get(l.size() - 1));
    }

    @Test void donneurRecentNonEligible() {
        Zone z = new Zone("Sfax-Ville", "Sfax");
        Donneur d = new Donneur("1", "Ali", O_NEG, z);
        Demande dem = new Demande("D1", "H", A_POS, 1, Criticite.URGENT, z);
        assertTrue(d.estEligible(dem));
        d.setDernierDon(LocalDate.now().minusMonths(1));
        assertFalse(d.estEligible(dem));
        d.setDernierDon(LocalDate.now().minusMonths(4));
        assertTrue(d.estEligible(dem));
    }

    @Test void donneurIncompatibleNonEligible() {
        Zone z = new Zone("Sfax-Ville", "Sfax");
        Donneur d = new Donneur("1", "Ali", A_POS, z);
        Demande dem = new Demande("D1", "H", O_NEG, 1, Criticite.URGENT, z);
        assertFalse(d.estEligible(dem));
    }
}

