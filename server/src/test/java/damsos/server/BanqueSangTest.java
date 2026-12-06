package damsos.server;

import damsos.common.model.GroupeSanguin;
import damsos.common.model.Zone;
import damsos.server.banque.BanqueSang;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BanqueSangTest {
    private BanqueSang banque() {
        return new BanqueSang("T", "Test", new Zone("Sfax-Ville", "Sfax"));
    }

    @Test void reservationConcurrente() throws Exception {
        BanqueSang b = banque();
        b.ajouter(GroupeSanguin.O_NEG, 5);
        ExecutorService ex = Executors.newFixedThreadPool(10);
        AtomicInteger obtenues = new AtomicInteger();
        List<Future<?>> fs = new ArrayList<>();
        for (int i = 0; i < 10; i++)
            fs.add(ex.submit(() -> obtenues.addAndGet(
                    b.reserver(GroupeSanguin.O_NEG, 1).values().stream().mapToInt(Integer::intValue).sum())));
        for (Future<?> f : fs) f.get();
        ex.shutdown();
        assertEquals(5, obtenues.get());
        assertEquals(0, b.info().stock().get(GroupeSanguin.O_NEG));
    }

    @Test void stockInsuffisantDonneCeQuilYa() {
        BanqueSang b = banque();
        b.ajouter(GroupeSanguin.O_NEG, 2);
        int pris = b.reserver(GroupeSanguin.O_NEG, 3).values().stream().mapToInt(Integer::intValue).sum();
        assertEquals(2, pris);   // il manquera 1 poche -> alerte aux donneurs
    }

    @Test void groupeExactUtiliseAvantONeg() {
        BanqueSang b = banque();
        b.ajouter(GroupeSanguin.A_POS, 1);
        b.ajouter(GroupeSanguin.O_NEG, 1);
        b.reserver(GroupeSanguin.A_POS, 1);
        assertEquals(1, b.quantite(GroupeSanguin.O_NEG));   // O- préservé
        assertEquals(0, b.quantite(GroupeSanguin.A_POS));
    }

    @Test void restitutionRemetLesPoches() {
        BanqueSang b = banque();
        b.ajouter(GroupeSanguin.O_NEG, 3);
        var pris = b.reserver(GroupeSanguin.O_NEG, 3);
        assertEquals(0, b.quantite(GroupeSanguin.O_NEG));
        b.restituer(pris);
        assertEquals(3, b.quantite(GroupeSanguin.O_NEG));
    }
}
