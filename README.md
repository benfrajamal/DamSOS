# DamSOS : réseau d'urgence de don de sang

> **« Chaque minute compte quand un patient a besoin de sang. »**

**DamSOS** (« dam » = sang en arabe) est une application répartie qui relie les **hôpitaux**, les **banques de sang** et les **donneurs**.
Quand un hôpital déclare un besoin urgent, le système utilise d'abord le **stock des banques de sang**, puis prévient **uniquement les donneurs compatibles et proches**. Le premier qui accepte est enregistré, et le tableau de bord de l'hôpital se met à jour en direct.

Mini-projet « Développement d'applications réparties », LSI 3, Faculté des Sciences de Sfax.
Technologies : **Java 17, RMI, JMS (ActiveMQ), JNDI, JavaFX, Maven**.

---

## Architecture

```
 HÔPITAL (JavaFX) ──RMI──►  SERVEUR DamSOS  ──JMS publie──►  BROKER ActiveMQ ──JMS (sélecteur)──► DONNEUR (JavaFX)
        ▲                          ▲                                 │                                   │
        │                          └──────────── RMI : accepterDon ──┼───────────────────────────────────┘
        └───────────── JMS : sos.statuts, sos.stocks ◄───────────────┘
```

### Rôle de chaque technologie

| Technologie | Rôle dans DamSOS | Pourquoi ce choix |
|---|---|---|
| **RMI** | Créer ou annuler une demande, accepter un don, gérer le stock de la banque | Commande puis réponse immédiate et cohérente (accepté, complet, refusé) |
| **JMS** (Topics) | Diffuser les alertes aux donneurs, les statuts aux hôpitaux, les appels « stock bas » | Le serveur ne connaît pas les donneurs : découplage, filtrage par sélecteurs côté broker, abonnements durables |
| **JNDI** | Retrouver la `ConnectionFactory` et les Topics par leur nom (`jndi.properties`) | Configuration externe : changer de broker sans recompiler |

**Idée clé : RMI = commande → réponse, JMS = événement → diffusion.**

### Topics JMS

| Topic | Producteur | Consommateurs | Contenu |
|---|---|---|---|
| `sos.alertes` | Serveur | Donneurs | Une demande avec le nombre de poches manquantes |
| `sos.statuts` | Serveur | Hôpitaux, donneurs | Évolution d'une demande (poches couvertes, statut) |
| `sos.stocks` | Serveur | Hôpitaux, donneurs | Changement de stock d'une banque, avec le type `MAJ` ou `STOCK_BAS` |

### Déroulement d'une urgence

1. L'hôpital remplit le formulaire : appel RMI `creerDemande(...)`.
2. Le serveur **réserve d'abord les poches de la banque de sang** (même ville, puis même gouvernorat).
3. S'il manque des poches, il publie une alerte sur `sos.alertes`. Si la banque suffit, la demande est directement **COUVERTE** et aucune alerte n'est envoyée.
4. Chaque donneur a posé un **sélecteur JMS** à partir de son profil (groupe sanguin compatible et zone) : le **broker** ne lui livre que les alertes qui le concernent.
5. Un donneur clique **Accepter** : appel RMI `accepterDon(...)`.
6. Le serveur vérifie et modifie la demande **sous verrou**, puis publie le nouveau statut sur `sos.statuts`.
7. Le tableau de bord de l'hôpital affiche « 2 / 3 poches couvertes ».
8. Sans réponse après un délai, le serveur **élargit le rayon** et republie l'alerte.

---

## Fonctionnalités

### Cœur du projet
- **Banque de sang** : réservation automatique des poches compatibles (groupe exact d'abord, O- en dernier car donneur universel), restitution des poches si la demande est annulée ou expire.
- **Alerte ciblée** : un donneur ne reçoit que les demandes de son groupe et de sa zone, grâce aux **sélecteurs JMS** évalués par le broker.
- **Concurrence** : un verrou (`ReentrantLock`) par demande et par banque. Si deux donneurs prennent la dernière poche en même temps, un seul gagne.
- **Abonnements durables** : un donneur hors ligne retrouve ses alertes à sa reconnexion.

### Touche spéciale
- **Escalade automatique du rayon** : Ville → Gouvernorat → National. Les délais dépendent de la criticité (valeurs courtes pour la démo : CRITIQUE 20 s, URGENT 40 s, NORMAL 60 s).
- **Règle d'éligibilité** : un donneur ayant donné il y a moins de 3 mois n'est pas éligible (vérifié côté serveur).
- **Appel à collecte** : quand le stock d'un groupe passe sous 5 poches, les donneurs de ce groupe dans le gouvernorat sont prévenus.
- **Score et badges** : « Éclair » pour une réponse en moins d'une minute, « Sauveur » après 3 dons.
- **Mode simulation** : un bouton lance 15 donneurs virtuels qui répondent en parallèle, pour démontrer la concurrence et l'escalade.
- **Statistiques** : vies sauvées, donneurs inscrits, dons enregistrés.

### Robustesse
- Envois JMS **asynchrones** côté serveur : un appel RMI n'attend jamais le broker. Nouvelle tentative automatique (3 essais) si le broker est arrêté.
- Clients JMS avec transport `failover:` : reconnexion automatique si le broker redémarre.
- Erreurs réseau affichées à l'utilisateur, avec un bouton **Reconnecter** côté hôpital.
- Journalisation avec `java.util.logging`.
- Persistance : les donneurs, demandes et stocks sont sauvegardés dans `damsos-data.bin` (toutes les 30 secondes et à l'arrêt).

---

## Prérequis

- **JDK 17**
- **Maven** (intégré à IntelliJ IDEA)
- **Apache ActiveMQ Classic 5.18.x** (broker JMS, version `javax.jms`) :
  - soit avec **Docker** : `docker compose up -d`
  - soit avec le **zip** : https://activemq.apache.org/components/classic/download

---

## Lancement pas à pas

### 1. Démarrer le broker ActiveMQ

**Avec Docker :**
```bash
docker compose up -d
```

**Avec le zip (Windows, PowerShell)** : exécuter ces commandes une par une, puis laisser la fenêtre ouverte :
```powershell
$env:JAVA_HOME="C:\chemin\vers\jdk-17"
cd "C:\chemin\vers\apache-activemq-5.18.x\bin"
.\activemq start
```

Vérification : http://localhost:8161 (identifiants `admin` / `admin`).

### 2. Ouvrir le projet dans IntelliJ IDEA
1. *File → Open* : choisir le dossier du projet (le `pom.xml` racine).
2. Recharger Maven (**Ctrl+Shift+O**), puis *Build → Rebuild Project*.

### 3. Créer les configurations de lancement
*Run → Edit Configurations → + → Application* :

| Nom | Module | Main class | Options |
|---|---|---|---|
| `Server` | `server` | `damsos.server.SosServer` | VM options : `-Djava.rmi.server.hostname=127.0.0.1` |
| `Hospital` | `hospital-client` | `damsos.hospital.Launcher` | |
| `Donor` | `donor-client` | `damsos.donor.Launcher` | *Modify options → Allow multiple instances* |

### 4. Lancer dans cet ordre
1. **Server**, puis attendre `Serveur DamSOS prêt (RMI port 1099)`.
2. **Donor** (plusieurs fois, avec des noms différents).
3. **Hospital**.

Les badges « Serveur » et « JMS » doivent être verts.

> Les classes `Launcher` n'étendent pas `Application` : c'est ce qui évite l'erreur « JavaFX runtime components are missing » au lancement depuis l'IDE.

### Utilisation sur plusieurs machines
- Serveur : `-Djava.rmi.server.hostname=<IP du serveur>`
- Clients : `-Ddamsos.host=<IP du serveur>`
- Modifier `java.naming.provider.url` dans les `jndi.properties` des clients pour pointer vers l'IP du broker.

---

## Scénario de test rapide

1. Lancer deux donneurs : `Zahra` (**O-**, Sfax-Ville) `Sami` (**A+**, Sfax-Ville)
2. Hôpital : demande de **10 poches O-**, criticité URGENT, zone Sfax-Ville.
3. La banque de Sfax fournit ses poches O-, la demande indique les poches restantes. Seule **Zahra** reçoit l'alerte. **Sami ne reçoit rien**.
4. Zahra clique **Accepter** : le tableau de l'hôpital avance en direct.
5. Sélectionner une demande ouverte, cliquer **Simuler 15 donneurs** : la console du serveur affiche des `ACCEPTE`, puis des `DEMANDE_COMPLETE` (un seul gagnant par poche).
6. Sans donneur dans la zone (ex. patient AB- à Gabes), la colonne **Rayon** passe à Gouvernorat puis National (`ESCALADE` dans la console).
7. Onglet **Banque de sang** : retirer des poches pour descendre sous 5. Les donneurs concernés reçoivent un appel à collecte.

| Scénario | Résultat attendu |
|---|---|
| Banque suffisante | Demande COUVERTE, aucune alerte aux donneurs |
| Banque insuffisante | La banque donne ce qu'elle a, alerte pour les poches manquantes |
| Deux donneurs sur la dernière poche | Un `ACCEPTE`, l'autre `DEMANDE_COMPLETE` |
| Personne ne répond | Escalade Ville → Gouvernorat → National |
| Donneur ayant donné il y a moins de 3 mois | `NON_ELIGIBLE` |
| Demande annulée | Poches restituées à la banque |
| Donneur hors ligne pendant l'alerte | Il la reçoit à sa reconnexion (abonnement durable) |

---

## Tests

```bash
mvn test
```

| Test | Vérifie |
|---|---|
| `CompatibiliteTest` | Table de compatibilité des groupes, ordre de préférence (O- en dernier), éligibilité à 3 mois |
| `BanqueSangTest` | Réservation concurrente (10 threads sur 5 poches : exactement 5 réussites), stock insuffisant, restitution |
| `ConcurrenceTest` | 20 donneurs sur 1 poche : un seul `ACCEPTE`. Réservation par la banque, annulation |

Les tests n'ont pas besoin du broker (`JmsPublisher` est désactivable).

---

## Structure du projet

```
damsos/
├── pom.xml                    projet Maven parent (4 modules)
├── docker-compose.yml         broker ActiveMQ
├── README.md
├── common/                    partagé par tous
│   └── damsos.common
│       ├── model/             GroupeSanguin, Criticite, Statut, Zone, Demande, Donneur,
│       │                      ResultatAcceptation, BanqueInfo
│       ├── rmi/               SosService, BanqueService (interfaces distantes)
│       └── util/              Compatibilite, JmsConstants
├── server/
│   ├── SosServer, SosServiceImpl
│   ├── banque/                BanqueSang, BanqueServiceImpl
│   ├── jms/                   JmsPublisher
│   ├── escalade/              EscaladeManager
│   ├── stockage/              Repository
│   └── resources/jndi.properties
├── hospital-client/           JavaFX : demandes + banque de sang
└── donor-client/              JavaFX : alertes, profil, badges
```

Le module `common` est partagé par le serveur et les clients : toutes les classes échangées par RMI y sont `Serializable`.

---

## Problèmes courants

| Symptôme | Cause et solution |
|---|---|
| « JMS : broker injoignable » | ActiveMQ n'est pas démarré, ou `jndi.properties` est absent de `target/classes` : *Rebuild Project* |
| « Serveur injoignable » | Le serveur n'est pas lancé. Le lancer, puis cliquer **Reconnecter** (hôpital) ou rouvrir le donneur |
| Un donneur ne reçoit pas d'alerte | Il n'est ni compatible (groupe), ni dans le rayon, ou il s'est connecté après l'envoi |
| `InvalidClientIDException` | Le même donneur est ouvert deux fois : fermer l'une des fenêtres |
| `JavaFX runtime components are missing` | Lancer `Launcher`, pas `HospitalApp` ou `DonorApp` |
| Problème d'adresse RMI sur le réseau | Lancer le serveur avec `-Djava.rmi.server.hostname=<IP>` |
| Repartir de zéro | Arrêter le serveur et supprimer `damsos-data.bin` |

|


