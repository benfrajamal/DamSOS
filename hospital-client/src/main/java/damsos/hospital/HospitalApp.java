package damsos.hospital;

import damsos.common.model.*;
import damsos.common.util.JmsConstants;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.net.URL;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;

public class HospitalApp extends Application {
    private static final Logger LOG = Logger.getLogger(HospitalApp.class.getName());

    record StockRow(GroupeSanguin groupe, int quantite) {}
    record Chargement(List<Demande> demandes, Map<String, Integer> stats) {}

    private final ClientService rmi = new ClientService();
    private final JmsClient jms = new JmsClient();

    private final ObservableList<Demande> demandes = FXCollections.observableArrayList();
    private final ObservableList<StockRow> lignesStock = FXCollections.observableArrayList();
    private final TableView<Demande> table = new TableView<>(demandes);
    private final ComboBox<BanqueInfo> banques = new ComboBox<>();

    private final Label kVies = new Label("0");
    private final Label kDonneurs = new Label("0");
    private final Label kDons = new Label("0");
    private final Label chipRmi = chip("Serveur : connexion...", "dark");
    private final Label chipJms = chip("JMS : connexion...", "dark");
    private String hopital;

    // ------------------------------------------------------------------ démarrage

    @Override
    public void start(Stage stage) {
        TextInputDialog dlg = new TextInputDialog("CHU Hedi Chaker Sfax");
        dlg.setTitle("DamSOS");
        dlg.setHeaderText("Nom de l'hôpital");
        Optional<String> nom = dlg.showAndWait();
        if (nom.isEmpty() || nom.get().isBlank()) { Platform.exit(); return; }
        hopital = nom.get().trim();

        Label brand = new Label("DamSOS");
        brand.getStyleClass().add("brand");
        Label sous = new Label("Espace hôpital  |  " + hopital);
        sous.getStyleClass().add("subtitle");
        Button reco = new Button("Reconnecter");
        reco.getStyleClass().add("button-ghost");
        reco.setOnAction(e -> connecterServeur());
        Region espace = new Region();
        HBox.setHgrow(espace, Priority.ALWAYS);
        HBox header = new HBox(12, new VBox(0, brand, sous), espace, chipRmi, chipJms, reco);
        header.getStyleClass().add("header");
        header.setAlignment(Pos.CENTER_LEFT);

        Tab t1 = new Tab("Demandes", construireOngletDemandes());
        Tab t2 = new Tab("Banque de sang", construireOngletBanque());
        TabPane tabs = new TabPane(t1, t2);
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

        BorderPane root = new BorderPane(tabs);
        root.setTop(header);
        BorderPane.setMargin(tabs, new Insets(10, 18, 18, 18));

        Scene scene = new Scene(root, 1180, 700);
        URL css = getClass().getResource("/damsos.css");
        if (css != null) scene.getStylesheets().add(css.toExternalForm());
        stage.setScene(scene);
        stage.setTitle("DamSOS - Hôpital");
        stage.show();

        connecterServeur();
        demarrerJms();

        Timeline seconde = new Timeline(new KeyFrame(Duration.seconds(1), e -> table.refresh()));
        seconde.setCycleCount(Animation.INDEFINITE);
        seconde.play();
        Timeline rechargement = new Timeline(new KeyFrame(Duration.seconds(5), e -> chargerDemandes()));
        rechargement.setCycleCount(Animation.INDEFINITE);
        rechargement.play();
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

    private static Label titre(String texte) {
        Label l = new Label(texte);
        l.getStyleClass().add("card-title");
        return l;
    }

    private static VBox champ(String libelle, Node controle) {
        Label l = new Label(libelle.toUpperCase());
        l.getStyleClass().add("field-label");
        if (controle instanceof Region r) r.setMaxWidth(Double.MAX_VALUE);
        return new VBox(4, l, controle);
    }

    private static VBox kpi(String titre, Label valeur) {
        valeur.getStyleClass().add("kpi-value");
        Label t = new Label(titre.toUpperCase());
        t.getStyleClass().add("kpi-title");
        VBox b = new VBox(2, t, valeur);
        b.getStyleClass().add("card");
        b.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(b, Priority.ALWAYS);
        return b;
    }

    // ------------------------------------------------------------------ connexions

    private void connecterServeur() {
        majChip(chipRmi, "Serveur : connexion...", "dark");
        Async.run(() -> { rmi.connecter(); return Boolean.TRUE; },
                ok -> {
                    majChip(chipRmi, "Serveur : connecté", "ok");
                    chargerDemandes();
                    chargerBanques();
                },
                e -> majChip(chipRmi, "Serveur injoignable", "err"));
    }

    private void demarrerJms() {
        Thread t = new Thread(() -> {
            try {
                jms.connecter(null);
                String h = hopital.replace("'", "''");
                jms.abonner(JmsConstants.TOPIC_STATUTS, "hopital = '" + h + "'", null,
                        m -> Platform.runLater(this::chargerDemandes));
                jms.abonner(JmsConstants.TOPIC_STOCKS, null, null, m -> {
                    String idBanque = m.getString("idBanque");
                    Platform.runLater(() -> stockModifie(idBanque));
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

    // ------------------------------------------------------------------ onglet Demandes

    private Parent construireOngletDemandes() {
        HBox kpis = new HBox(16, kpi("Vies sauvées", kVies), kpi("Donneurs inscrits", kDonneurs),
                kpi("Dons enregistrés", kDons));

        // --- formulaire
        ComboBox<GroupeSanguin> groupe = new ComboBox<>(FXCollections.observableArrayList(GroupeSanguin.values()));
        groupe.getSelectionModel().selectFirst();
        Spinner<Integer> poches = new Spinner<>(1, 20, 3);
        ComboBox<Criticite> criticite = new ComboBox<>(FXCollections.observableArrayList(Criticite.values()));
        criticite.getSelectionModel().select(Criticite.URGENT);
        ComboBox<Zone> zone = new ComboBox<>(FXCollections.observableArrayList(Zone.ZONES_DEMO));
        zone.getSelectionModel().selectFirst();

        Button lancer = new Button("Lancer l'alerte");
        lancer.getStyleClass().add("button-primary");
        lancer.setMaxWidth(Double.MAX_VALUE);
        lancer.setOnAction(e -> {
            GroupeSanguin g = groupe.getValue();
            int n = poches.getValue();
            Criticite c = criticite.getValue();
            Zone z = zone.getValue();
            Async.run(() -> rmi.sos().creerDemande(hopital, g, n, c, z), id -> chargerDemandes());
        });

        VBox formCard = new VBox(14, titre("Nouvelle alerte"),
                champ("Groupe du patient", groupe), champ("Nombre de poches", poches),
                champ("Criticité", criticite), champ("Zone", zone), lancer);
        formCard.getStyleClass().add("card");
        formCard.setPrefWidth(290);
        formCard.setMinWidth(290);

        // --- tableau
        table.getColumns().add(col("ID", Demande::getId));
        table.getColumns().add(col("Groupe", d -> d.getGroupe().toString()));
        table.getColumns().add(col("Poches", d -> d.pochesCouvertes() + " / " + d.getPochesRequises()
                + "   (banque " + d.getPochesBanque() + ", donneurs " + d.getDonneurs().size() + ")"));
        table.getColumns().add(colProgression());
        table.getColumns().add(col("Criticité", d -> d.getCriticite().name()));
        table.getColumns().add(col("Rayon", d -> switch (d.getRayon()) {
            case 1 -> "Ville"; case 2 -> "Gouvernorat"; default -> "National"; }));
        table.getColumns().add(colStatut());
        table.getColumns().add(colCompteARebours());
        table.getColumns().forEach(c -> c.setSortable(false));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.setPlaceholder(new Label("Aucune demande. Lancez une alerte avec le formulaire."));

        Button annuler = new Button("Annuler la demande");
        annuler.getStyleClass().add("button-danger");
        annuler.setOnAction(e -> {
            Demande d = table.getSelectionModel().getSelectedItem();
            if (d == null) { Async.info("Sélectionnez une demande dans le tableau."); return; }
            Async.run(() -> { rmi.sos().annulerDemande(d.getId()); return Boolean.TRUE; },
                    ok -> chargerDemandes());
        });
        Button simuler = new Button("Simuler 15 donneurs");
        simuler.setOnAction(e -> {
            Demande d = table.getSelectionModel().getSelectedItem();
            if (d == null) { Async.info("Sélectionnez une demande ouverte dans le tableau."); return; }
            Async.run(() -> { rmi.sos().lancerSimulation(d.getId(), 15); return Boolean.TRUE; }, ok -> { });
        });
        Region espace = new Region();
        HBox.setHgrow(espace, Priority.ALWAYS);
        HBox barre = new HBox(10, titre("Mes demandes"), espace, simuler, annuler);
        barre.setAlignment(Pos.CENTER_LEFT);

        VBox tableCard = new VBox(12, barre, table);
        tableCard.getStyleClass().add("card");
        VBox.setVgrow(table, Priority.ALWAYS);
        HBox.setHgrow(tableCard, Priority.ALWAYS);

        HBox milieu = new HBox(16, formCard, tableCard);
        VBox page = new VBox(16, kpis, milieu);
        VBox.setVgrow(milieu, Priority.ALWAYS);
        page.setPadding(new Insets(10, 0, 0, 0));
        return page;
    }

    private TableColumn<Demande, String> col(String titre, Function<Demande, String> f) {
        TableColumn<Demande, String> c = new TableColumn<>(titre);
        c.setCellValueFactory(x -> new SimpleStringProperty(f.apply(x.getValue())));
        return c;
    }

    private TableColumn<Demande, Demande> colProgression() {
        TableColumn<Demande, Demande> c = new TableColumn<>("Progression");
        c.setCellValueFactory(x -> new ReadOnlyObjectWrapper<>(x.getValue()));
        c.setCellFactory(k -> new TableCell<>() {
            private final ProgressBar barre = new ProgressBar();
            @Override protected void updateItem(Demande d, boolean empty) {
                super.updateItem(d, empty);
                if (empty || d == null) { setGraphic(null); return; }
                barre.setProgress(Math.min(1.0, d.pochesCouvertes() / (double) d.getPochesRequises()));
                barre.setPrefWidth(110);
                setGraphic(barre);
            }
        });
        return c;
    }

    private TableColumn<Demande, Demande> colStatut() {
        TableColumn<Demande, Demande> c = new TableColumn<>("Statut");
        c.setCellValueFactory(x -> new ReadOnlyObjectWrapper<>(x.getValue()));
        c.setCellFactory(k -> new TableCell<>() {
            @Override protected void updateItem(Demande d, boolean empty) {
                super.updateItem(d, empty);
                if (empty || d == null) { setGraphic(null); return; }
                switch (d.getStatut()) {
                    case OUVERTE -> setGraphic(chip("Ouverte", "warn"));
                    case COUVERTE -> setGraphic(chip("Couverte", "ok"));
                    case ANNULEE -> setGraphic(chip("Annulée", "info"));
                    case EXPIREE -> setGraphic(chip("Expirée", "err"));
                }
            }
        });
        return c;
    }

    private TableColumn<Demande, Demande> colCompteARebours() {
        TableColumn<Demande, Demande> c = new TableColumn<>("Temps restant");
        c.setCellValueFactory(x -> new ReadOnlyObjectWrapper<>(x.getValue()));
        c.setCellFactory(k -> new TableCell<>() {
            @Override protected void updateItem(Demande d, boolean empty) {
                super.updateItem(d, empty);
                if (empty || d == null) { setText(null); setStyle(""); return; }
                if (d.getStatut() != Statut.OUVERTE) { setText("-"); setStyle(""); return; }
                long ms = d.tempsRestantMs();
                long s = ms / 1000;
                setText(String.format("%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60));
                double ratio = ms / (double) d.getCriticite().dureeMs();
                String couleur = ratio > 0.5 ? "#16A34A" : ratio > 0.2 ? "#D97706" : "#DC2626";
                setStyle("-fx-text-fill:" + couleur + ";-fx-font-weight:bold;");
            }
        });
        return c;
    }

    private void chargerDemandes() {
        if (rmi.sos() == null) return;
        Demande sel = table.getSelectionModel().getSelectedItem();
        String idSel = sel == null ? null : sel.getId();
        Async.silencieux(() -> new Chargement(rmi.sos().demandesDe(hopital), rmi.sos().statistiques()), c -> {
            demandes.setAll(c.demandes());
            if (idSel != null)
                demandes.stream().filter(d -> d.getId().equals(idSel)).findFirst()
                        .ifPresent(d -> table.getSelectionModel().select(d));
            kVies.setText(String.valueOf(c.stats().getOrDefault("viesSauvees", 0)));
            kDonneurs.setText(String.valueOf(c.stats().getOrDefault("donneurs", 0)));
            kDons.setText(String.valueOf(c.stats().getOrDefault("dons", 0)));
        });
    }

    // ------------------------------------------------------------------ onglet Banque de sang

    private Parent construireOngletBanque() {
        banques.setPromptText("Choisir une banque");
        banques.setPrefWidth(300);
        banques.setOnAction(e -> { if (banques.getValue() != null) afficherStock(banques.getValue()); });

        TableView<StockRow> t = new TableView<>(lignesStock);
        TableColumn<StockRow, String> cg = new TableColumn<>("Groupe");
        cg.setCellValueFactory(x -> new SimpleStringProperty(x.getValue().groupe().toString()));
        TableColumn<StockRow, String> cs = new TableColumn<>("Stock (poches)");
        cs.setCellValueFactory(x -> new SimpleStringProperty(String.valueOf(x.getValue().quantite())));
        TableColumn<StockRow, StockRow> ci = new TableColumn<>("Niveau");
        ci.setCellValueFactory(x -> new ReadOnlyObjectWrapper<>(x.getValue()));
        ci.setCellFactory(k -> new TableCell<>() {
            @Override protected void updateItem(StockRow r, boolean empty) {
                super.updateItem(r, empty);
                if (empty || r == null) { setGraphic(null); return; }
                int q = r.quantite();
                if (q < JmsConstants.SEUIL_STOCK_BAS) setGraphic(chip("Critique", "err"));
                else if (q < 10) setGraphic(chip("Faible", "warn"));
                else setGraphic(chip("Suffisant", "ok"));
            }
        });
        t.getColumns().add(cg);
        t.getColumns().add(cs);
        t.getColumns().add(ci);
        t.getColumns().forEach(c -> c.setSortable(false));
        t.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);

        ComboBox<GroupeSanguin> g = new ComboBox<>(FXCollections.observableArrayList(GroupeSanguin.values()));
        g.getSelectionModel().selectFirst();
        Spinner<Integer> qte = new Spinner<>(1, 100, 1);
        Button ajouter = new Button("Ajouter au stock");
        ajouter.getStyleClass().add("button-primary");
        Button retirer = new Button("Retirer du stock");
        retirer.getStyleClass().add("button-danger");

        ajouter.setOnAction(e -> {
            BanqueInfo b = banques.getValue();
            if (b == null) return;
            GroupeSanguin gr = g.getValue();
            int n = qte.getValue();
            Async.run(() -> { rmi.banque().ajouterPoches(b.id(), gr, n); return rmi.banque().consulterStock(b.id()); },
                    this::afficherStock);
        });
        retirer.setOnAction(e -> {
            BanqueInfo b = banques.getValue();
            if (b == null) return;
            GroupeSanguin gr = g.getValue();
            int n = qte.getValue();
            Async.run(() -> {
                boolean ok = rmi.banque().retirerPoches(b.id(), gr, n);
                return Map.entry(ok, rmi.banque().consulterStock(b.id()));
            }, r -> {
                if (!r.getKey()) Async.info("Stock insuffisant pour retirer " + n + " poche(s).");
                afficherStock(r.getValue());
            });
        });

        HBox haut = new HBox(12, titre("Banque de sang"), banques);
        haut.setAlignment(Pos.CENTER_LEFT);
        HBox bas = new HBox(12, champ("Groupe", g), champ("Quantité", qte), ajouter, retirer);
        bas.setAlignment(Pos.BOTTOM_LEFT);

        VBox card = new VBox(14, haut, t, bas);
        card.getStyleClass().add("card");
        VBox.setVgrow(t, Priority.ALWAYS);
        VBox page = new VBox(card);
        VBox.setVgrow(card, Priority.ALWAYS);
        page.setPadding(new Insets(10, 0, 0, 0));
        return page;
    }

    private void chargerBanques() {
        Async.silencieux(() -> rmi.banque().listerBanques(), liste -> {
            banques.getItems().setAll(liste);
            if (!liste.isEmpty()) {
                banques.getSelectionModel().selectFirst();
                afficherStock(liste.get(0));
            }
        });
    }

    private void afficherStock(BanqueInfo b) {
        lignesStock.setAll(Arrays.stream(GroupeSanguin.values())
                .map(g -> new StockRow(g, b.stock().getOrDefault(g, 0))).toList());
    }

    private void stockModifie(String idBanque) {
        BanqueInfo courante = banques.getValue();
        if (courante == null || !courante.id().equals(idBanque) || rmi.banque() == null) return;
        Async.silencieux(() -> rmi.banque().consulterStock(idBanque), this::afficherStock);
    }

    @Override public void stop() { jms.close(); }
}
