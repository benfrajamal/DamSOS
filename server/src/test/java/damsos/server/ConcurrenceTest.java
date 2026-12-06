package damsos.server;

import damsos.common.model.*;
import damsos.server.banque.BanqueServiceImpl;
import damsos.server.jms.JmsPublisher;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ConcurrenceTest {
    private final Zone sfax = new Zone("Sfax-Ville", "Sfax");

    private SosServiceImpl service() throws Exception {
        JmsPublisher jms = new JmsPublisher(false);                // pas de broker dans les tests
        return new SosServiceImpl(new BanqueServiceImpl(jms, false), jms);   // banques vides
    }

    @Test void uneSeulePocheUnSeulGagnant() throws Exception {
        SosServiceImpl s = service();
        String id = s.creerDemande("CHU", GroupeSanguin.O_NEG, 1, Criticite.CRITIQUE, sfax);
        int n = 20;
        List<String> donneurs = new ArrayList<>();
        for (int i = 0; i < n; i++) donneurs.add(s.inscrireDonneur("Donneur" + i, GroupeSanguin.O_NEG, sfax).getId());

        ExecutorService ex = Executors.newFixedThreadPool(n);
        CountDownLatch depart = new CountDownLatch(1);
        AtomicInteger acceptes = new AtomicInteger(), refuses = new AtomicInteger();
        List<Future<?>> fs = new ArrayList<>();
        for (String d : donneurs)
            fs.add(ex.submit(() -> {
                depart.await();                                        // tous partent en même temps
                ResultatAcceptation r = s.accepterDon(id, d);
                if (r == ResultatAcceptation.ACCEPTE) acceptes.incrementAndGet();
                else if (r == ResultatAcceptation.DEMANDE_COMPLETE) refuses.incrementAndGet();
                return null;
            }));
        depart.countDown();
        for (Future<?> f : fs) f.get();
        ex.shutdown();

        assertEquals(1, acceptes.get());
        assertEquals(n - 1, refuses.get());
        assertEquals(Statut.COUVERTE, s.demandesDe("CHU").get(0).getStatut());
    }

    @Test void stockInsuffisantPochesManquantes() throws Exception {
        JmsPublisher jms = new JmsPublisher(false);
        BanqueServiceImpl banque = new BanqueServiceImpl(jms, true);   // données démo : Sfax a 2 O-
        SosServiceImpl s = new SosServiceImpl(banque, jms);
        String id = s.creerDemande("CHU", GroupeSanguin.O_NEG, 3, Criticite.URGENT, sfax);
        Demande d = s.demandesDe("CHU").get(0);
        assertEquals(id, d.getId());
        assertEquals(2, d.getPochesBanque());
        assertEquals(1, d.pochesManquantes());
        assertEquals(Statut.OUVERTE, d.getStatut());
    }

    @Test void banqueSuffisanteAucuneAlerte() throws Exception {
        JmsPublisher jms = new JmsPublisher(false);
        SosServiceImpl s = new SosServiceImpl(new BanqueServiceImpl(jms, true), jms);
        s.creerDemande("CHU", GroupeSanguin.A_POS, 3, Criticite.URGENT, sfax);   // Sfax a 6 A+
        assertEquals(Statut.COUVERTE, s.demandesDe("CHU").get(0).getStatut());
    }

    @Test void annulationRestitueLesPoches() throws Exception {
        JmsPublisher jms = new JmsPublisher(false);
        BanqueServiceImpl banque = new BanqueServiceImpl(jms, true);
        SosServiceImpl s = new SosServiceImpl(banque, jms);
        int avant = banque.consulterStock("B1").stock().get(GroupeSanguin.A_POS);
        String id = s.creerDemande("CHU", GroupeSanguin.A_POS, 3, Criticite.URGENT, sfax);
        assertEquals(avant - 3, banque.consulterStock("B1").stock().get(GroupeSanguin.A_POS));
        s.annulerDemande(id);
        assertEquals(avant, banque.consulterStock("B1").stock().get(GroupeSanguin.A_POS));
    }
}
