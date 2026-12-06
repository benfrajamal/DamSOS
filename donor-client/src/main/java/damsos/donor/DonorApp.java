package damsos.donor;

import damsos.common.model.*;
import damsos.common.util.Compatibilite;
import damsos.common.util.JmsConstants;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.stage.Stage;

import java.net.URL;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

public class DonorApp extends Application {
    private static final Logger LOG = Logger.getLogger(DonorApp.class.getName());

    record AlerteItem(String idDemande, String hopital, GroupeSanguin groupe, int poches,
                      Criticite criticite, String ville) {}

    private final ClientService rmi = new ClientService();
    private final JmsClient jms = new JmsClient();
    private final ObservableList<AlerteItem> alertes = FXCollections.observableArrayList();

    // éléments du profil (mis à jour par afficherProfil)
    private final Label lInitiale = new Label();
    private final Label lNom = new Label();
    private final Label lZone = new Label();
    private final Label lGroupe = new Label();
    private final Label lDons = new Label();
    private final Label lScore = new Label();
    private final FlowPane boiteBadges = new FlowPane(6, 6);
    private final Label chipEligible = chip("", "info");
    private final Label chipJms = chip("JMS : connexion...", "dark");

    private Stage stage;
    private Donneur moi;

    @Override
    public void start(Stage stage) {
        this.stage = stage;
        stage.setTitle("DamSOS - Donneur");
        stage.setScene(avecStyle(new Scene(ecranConnexion(), 520, 600)));
        stage.show();
    }

    private Scene avecStyle(Scene s) {
        URL css = getClass().getResource("/damsos.css");
        if (css != null) s.getStylesheets().add(css.toExternalForm());
        return s;
    }

    // ------------------------------------------------------------------ petits composants

    private static Label chip(String texte, String type) {
        Label l = new Label(texte);
        l.getStyleClass().addAll("chip", "chip-" + type);
        return l;
    }

    private static void majChip(Label l, String texte, String type) {
        l.setText(texte);
        l.getStyleClass().removeIf(s -> s.startsWith("chip-"));
        l.getStyleClass().add("chip-" + type);
    }

    private static VBox champ(String libelle, Node controle) {
        Label l = new Label(libelle.toUpperCase());
        l.getStyleClass().add("field-label");
        if (controle instanceof Region r) r.setMaxWidth(Double.MAX_VALUE);
        return new VBox(4, l, controle);
    }

    private static VBox statistique(Label valeur, String titre) {
        valeur.getStyleClass().add("stat-value");
        Label t = new Label(titre);
        t.getStyleClass().add("stat-title");
        VBox b = new VBox(0, valeur, t);
        b.setAlignment(Pos.CENTER);
        HBox.setHgrow(b, Priority.ALWAYS);
        b.setMaxWidth(Double.MAX_VALUE);
        return b;
    }

    // ------------------------------------------------------------------ connexion / inscription

    private StackPane ecranConnexion() {
        Label brand = new Label("DamSOS");
        brand.getStyleClass().add("login-title");
        Label sous = new Label("Donneur de sang : soyez prévenu quand une vie en dépend.");
        sous.getStyleClass().add("muted");
        sous.setWrapText(true);

        TextField nom = new TextField();
        nom.setPromptText("Votre nom");
        ComboBox<GroupeSanguin> groupe = new ComboBox<>(FXCollections.observableArrayList(GroupeSanguin.values()));
        groupe.getSelectionModel().selectFirst();
        ComboBox<Zone> zone = new ComboBox<>(FXCollections.observableArrayList(Zone.ZONES_DEMO));
        zone.getSelectionModel().selectFirst();

        Label message = new Label();
        message.getStyleClass().add("error-text");
        message.setWrapText(true);

        Button go = new Button("S'inscrire / Se connecter");
        go.getStyleClass().add("button-primary");
        go.setMaxWidth(Double.MAX_VALUE);
        go.setOnAction(e -> {
            String n = nom.getText().trim();
            if (n.isEmpty()) { message.setText("Entrez votre nom."); return; }
            GroupeSanguin g = groupe.getValue();
            Zone z = zone.getValue();
            message.setText("Connexion...");
            Async.run(() -> { rmi.connecter(); return rmi.sos().inscrireDonneur(n, g, z); },
                    d -> { moi = d; ouvrirPrincipal(); },
                    ex -> message.setText(Async.message(ex)));
        });
        nom.setOnAction(e -> go.fire());

        VBox carte = new VBox(14, brand, sous, champ("Nom", nom), champ("Groupe sanguin", groupe),
                champ("Ville", zone), go, message);
        carte.getStyleClass().add("login-card");
        carte.setMaxWidth(400);
        carte.setMaxHeight(Region.USE_PREF_SIZE);

        StackPane fond = new StackPane(carte);
        fond.getStyleClass().add("login-bg");
        return fond;
    }

    // ------------------------------------------------------------------ écran principal

    private void ouvrirPrincipal() {
        afficherProfil();

        // --- en-tête
        Label brand = new Label("DamSOS");
        brand.getStyleClass().add("brand");
        Label sous = new Label("Espace donneur");
        sous.getStyleClass().add("subtitle");
        Label bonjour = new Label(moi.getNom());
        bonjour.getStyleClass().add("header-name");
        Region espace = new Region();
        HBox.setHgrow(espace, Priority.ALWAYS);
        HBox header = new HBox(14, new VBox(0, brand, sous), espace, bonjour, chipJms);
        header.getStyleClass().add("header");
        header.setAlignment(Pos.CENTER_LEFT);

        // --- carte profil (gauche)
        Circle fondAvatar = new Circle(30, Color.web("#0B2545"));
        lInitiale.setStyle("-fx-text-fill:white;-fx-font-size:22px;-fx-font-weight:bold;");
        StackPane avatar = new StackPane(fondAvatar, lInitiale);
        lNom.getStyleClass().add("profile-name");
        lZone.getStyleClass().add("muted");
        HBox identite = new HBox(14, avatar, new VBox(2, lNom, lZone));
        identite.setAlignment(Pos.CENTER_LEFT);

        Circle fondGroupe = new Circle(26, Color.web("#DC2626"));
        lGroupe.setStyle("-fx-text-fill:white;-fx-font-size:16px;-fx-font-weight:bold;");
        StackPane badgeGroupe = new StackPane(fondGroupe, lGroupe);
        Label titreGroupe = new Label("Groupe sanguin");
        titreGroupe.getStyleClass().add("stat-title");
        VBox groupeBox = new VBox(4, badgeGroupe, titreGroupe);
        groupeBox.setAlignment(Pos.CENTER);
        HBox.setHgrow(groupeBox, Priority.ALWAYS);
        groupeBox.setMaxWidth(Double.MAX_VALUE);

        HBox stats = new HBox(8, groupeBox, statistique(lDons, "Dons"), statistique(lScore, "Score"));
        stats.setAlignment(Pos.CENTER);

        Label titreBadges = new Label("MES BADGES");
        titreBadges.getStyleClass().add("field-label");
        Label titreDon = new Label("PROCHAIN DON");
        titreDon.getStyleClass().add("field-label");

        VBox profil = new VBox(16, identite, new Separator(), stats, new Separator(),
                titreBadges, boiteBadges, titreDon, chipEligible);
        profil.getStyleClass().add("card");
        profil.setPrefWidth(300);
        profil.setMinWidth(300);

        // --- liste d'alertes (droite)
        ListView<AlerteItem> liste = new ListView<>(alertes);
        Label vide1 = new Label("Aucune alerte pour le moment");
        vide1.getStyleClass().add("empty-title");
        Label vide2 = new Label("Vous serez prévenu dès qu'un patient compatible avec votre groupe a besoin de sang.");
        vide2.getStyleClass().add("muted");
        vide2.setWrapText(true);
        vide2.setMaxWidth(380);
        VBox vide = new VBox(6, vide1, vide2);
        vide.setAlignment(Pos.CENTER);
        liste.setPlaceholder(vide);
        liste.setCellFactory(l -> new ListCell<>() {
            @Override protected void updateItem(AlerteItem a, boolean empty) {
                super.updateItem(a, empty);
                if (empty || a == null) { setGraphic(null); setText(null); return; }
                setText(null);
                setGraphic(carteAlerte(a));
            }
        });

        Label titreAlertes = new Label("Alertes reçues");
        titreAlertes.getStyleClass().add("card-title");
        VBox cadreAlertes = new VBox(12, titreAlertes, liste);
        cadreAlertes.getStyleClass().add("card");
        VBox.setVgrow(liste, Priority.ALWAYS);
        HBox.setHgrow(cadreAlertes, Priority.ALWAYS);

        HBox corps = new HBox(16, profil, cadreAlertes);
        corps.setPadding(new Insets(18));

        BorderPane root = new BorderPane(corps);
        root.setTop(header);
        stage.setScene(avecStyle(new Scene(root, 1000, 620)));
        stage.setTitle("DamSOS - Donneur : " + moi.getNom());
        demarrerJms();
    }

    private HBox carteAlerte(AlerteItem a) {
        Label hopital = new Label(a.hopital());
        hopital.getStyleClass().add("alert-title");
        Label detail = new Label("Besoin de " + a.poches() + " poche(s) du groupe " + a.groupe()
                + "  |  " + a.ville());
        detail.getStyleClass().add("muted");
        String type = switch (a.criticite()) { case CRITIQUE -> "err"; case URGENT -> "warn"; default -> "ok"; };
        Label niveau = chip(a.criticite().name(), type);

        Button ok = new Button("Accepter");
        ok.getStyleClass().add("button-primary");
        ok.setOnAction(e -> accepter(a));
        Button non = new Button("Refuser");
        non.setOnAction(e -> alertes.remove(a));

        VBox texte = new VBox(4, new HBox(8, hopital, niveau), detail);
        Region espace = new Region();
        HBox.setHgrow(espace, Priority.ALWAYS);
        HBox carte = new HBox(12, texte, espace, ok, non);
        carte.setAlignment(Pos.CENTER_LEFT);
        carte.getStyleClass().addAll("alert-card", switch (a.criticite()) {
            case CRITIQUE -> "alert-critique"; case URGENT -> "alert-urgent"; default -> "alert-normal"; });
        return carte;
    }

    private void afficherProfil() {
        lInitiale.setText(moi.getNom().substring(0, 1).toUpperCase());
        lNom.setText(moi.getNom());
        lZone.setText(moi.getZone().toString());
        lGroupe.setText(moi.getGroupe().toString());
        lDons.setText(String.valueOf(moi.getNbDons()));
        lScore.setText(String.valueOf(moi.getScore()));
        boiteBadges.getChildren().clear();
        if (moi.badges().isEmpty()) {
            Label aucun = new Label("Aucun badge pour l'instant (3 dons = Sauveur).");
            aucun.getStyleClass().add("muted");
            boiteBadges.getChildren().add(aucun);
        } else {
            moi.badges().forEach(b -> boiteBadges.getChildren().add(chip(b, "info")));
        }
        if (moi.peutDonnerMaintenant()) majChip(chipEligible, "Éligible maintenant", "ok");
        else majChip(chipEligible, "À partir du " + moi.prochainDonPossible(), "warn");
    }

    private void rafraichirProfil() {
        Async.silencieux(() -> rmi.sos().getDonneur(moi.getId()), d -> { moi = d; afficherProfil(); });
    }

    private void accepter(AlerteItem a) {
        Async.run(() -> rmi.sos().accepterDon(a.idDemande(), moi.getId()), res -> {
            switch (res) {
                case ACCEPTE -> { Async.info("Merci ! Votre don est enregistré."); alertes.remove(a); rafraichirProfil(); }
                case DEMANDE_COMPLETE -> { Async.info("Trop tard : la demande est déjà couverte."); alertes.remove(a); }
                case DEJA_ACCEPTE -> Async.info("Vous avez déjà accepté cette demande.");
                case NON_ELIGIBLE -> Async.info("Non éligible : groupe incompatible ou dernier don de moins de "
                        + JmsConstants.MOIS_ENTRE_DONS + " mois.");
                case DEMANDE_INTROUVABLE -> { Async.info("Demande introuvable."); alertes.remove(a); }
            }
        });
    }

    // ------------------------------------------------------------------ JMS : abonnements durables avec sélecteurs

    private void demarrerJms() {
        Thread t = new Thread(() -> {
            try {
                String id = moi.getId();
                jms.connecter("donneur-" + id);     // clientID unique = nécessaire à l'abonnement durable

                // 1) alertes : filtrées PAR LE BROKER selon mon groupe et ma zone
                String groupes = Compatibilite.peutDonnerA(moi.getGroupe()).stream()
                        .map(g -> "'" + g.name() + "'").collect(Collectors.joining(","));
                String ville = moi.getZone().getVille();
                String gouv = moi.getZone().getGouvernorat();
                String selecteurAlertes = "groupePatient IN (" + groupes + ") AND ("
                        + "(rayon = 1 AND ville = '" + ville + "') OR "
                        + "(rayon = 2 AND gouvernorat = '" + gouv + "') OR rayon = 3)";
                jms.abonner(JmsConstants.TOPIC_ALERTES, selecteurAlertes, "alertes-" + id, m -> {
                    AlerteItem a = new AlerteItem(m.getString("idDemande"), m.getString("hopital"),
                            GroupeSanguin.valueOf(m.getString("groupe")), m.getInt("poches"),
                            Criticite.valueOf(m.getString("criticite")), m.getString("ville"));
                    Platform.runLater(() -> recevoirAlerte(a));
                });

                // 2) appel à collecte : stock bas de MON groupe dans MON gouvernorat
                String selecteurStock = "type = 'STOCK_BAS' AND groupeStock = '" + moi.getGroupe().name()
                        + "' AND gouvernorat = '" + gouv + "'";
                jms.abonner(JmsConstants.TOPIC_STOCKS, selecteurStock, "stocks-" + id, m -> {
                    String banque = m.getString("nomBanque");
                    int q = m.getInt("quantite");
                    Platform.runLater(() -> appelCollecte(banque, q));
                });

                // 3) demandes terminées : on retire l'alerte de la liste
                jms.abonner(JmsConstants.TOPIC_STATUTS, "statut <> 'OUVERTE'", null, m -> {
                    String idDem = m.getString("idDemande");
                    Platform.runLater(() -> alertes.removeIf(x -> x.idDemande().equals(idDem)));
                });

                jms.demarrer();
                Platform.runLater(() -> majChip(chipJms, "JMS : connecté", "ok"));
            } catch (Exception e) {
                LOG.log(Level.SEVERE, "JMS indisponible : " + e.getMessage(), e);
                Platform.runLater(() -> majChip(chipJms, "JMS : broker injoignable", "err"));
            }
        }, "jms-connexion");
        t.setDaemon(true);
        t.start();
    }

    private void recevoirAlerte(AlerteItem a) {
        alertes.removeIf(x -> x.idDemande().equals(a.idDemande()));   // une alerte escaladée remplace l'ancienne
        alertes.add(0, a);
        if (a.criticite() == Criticite.CRITIQUE) {
            try { java.awt.Toolkit.getDefaultToolkit().beep(); } catch (Throwable ignore) { }
            Alert popup = new Alert(Alert.AlertType.WARNING,
                    a.hopital() + " a un besoin CRITIQUE de " + a.poches() + " poche(s) " + a.groupe() + ".");
            popup.setHeaderText("ALERTE CRITIQUE");
            popup.show();
        }
    }

    private void appelCollecte(String banque, int quantite) {
        if (!moi.peutDonnerMaintenant()) return;   // inutile de déranger un donneur non éligible
        Alert a = new Alert(Alert.AlertType.INFORMATION, "Stock bas de " + moi.getGroupe() + " à la banque "
                + banque + " (" + quantite + " poche(s)). Pouvez-vous donner ?");
        a.setHeaderText("Appel à collecte");
        a.show();
    }

    @Override public void stop() { jms.close(); }
}
