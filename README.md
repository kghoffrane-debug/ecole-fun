🦉 École Fun — SaaS de gestion scolaire multi-écoles

Application web Java 21 / Spring Boot 3 (Thymeleaf, Spring Security, JPA) de gestion d'établissements scolaires, avec une interface colorée et ludique. Elle est multi-écoles : plusieurs établissements utilisent la même application et la même base de données, et chacun ne voit que ses propres données.

Projet pratique – Cloud et Big Data (ISGS Sousse). Réalisé par Jamila Kadri.

Application en ligne : https://ecole-fun-production.up.railway.app
Hébergement : Railway (application + base PostgreSQL).

Les identifiants de démonstration sont fournis par e-mail et dans le document Word joint à la remise du projet.

Rôles et droits
Rôle Ce qu'il peut faire
Super-administrateur (propriétaire du SaaS) Crée les écoles et le compte de leur directeur. Rattaché à aucune école, il ne voit aucune donnée d'élève
Directeur (administrateur de l'école) Gère son école : comptes, élèves, classes, matières, paiements ; supervise notes, devoirs, contrôles et calendrier ; accède au module Décisionnel (BI)
Enseignant Saisit les notes, publie les devoirs et planifie les contrôles de ses matières
Comptable Enregistre les paiements, imprime les reçus, suit les retards
Parent Voit uniquement ses propres enfants (fiche, bulletin, paiements, devoirs, calendrier)
Élève Voit uniquement sa propre fiche et son bulletin
Fonctionnalités
Multi-écoles et isolation des données : chaque donnée appartient à une école. L'école d'un utilisateur est déterminée côté serveur à partir de son compte, jamais depuis la page. Les requêtes filtrent par école, et un identifiant appartenant à une autre école renvoie « introuvable ».
Gestion scolaire : comptes, élèves, classes (avec capacité), matières (avec coefficients), notes, bulletin imprimable.
Devoirs, contrôles et calendrier : devoirs avec date limite, évaluations (contrôle, devoir surveillé, examen, oral de synthèse), calendrier mensuel.
Paiements : solde par élève, impayés, relances, reçu numéroté et message automatique au parent.
Messagerie entre direction, enseignants, parents et élèves.
Business Intelligence et aide à la décision (réservé au directeur, bouton « Décisionnel ») : tableaux de bord général (effectifs, capacité), financier (frais attendus, encaissé, taux de recouvrement, recettes mensuelles, retards), pédagogique (moyennes, taux de réussite, élèves en difficulté) et détection des risques.
Sécurité : rôles (RBAC), mots de passe chiffrés (BCrypt), journal d'audit, suppression logique.
PWA : installable sur mobile.
Lancer en local

Prérequis : JDK 21 et Maven 3.9+.

mvn spring-boot:run

Puis ouvrir http://localhost:8080. En local, la base H2 est créée dans ./data et un jeu de données de démonstration est généré au premier lancement : deux écoles fictives (« Les Palmiers » et « Les Oliviers ») avec un directeur, un enseignant, un comptable, un parent et un élève chacune (identifiants préfixés palmiers- et oliviers-). Les mots de passe de démonstration sont définis dans application.properties (propriété app.demo-password) et peuvent être remplacés par la variable d'environnement APP_DEMO_PASSWORD.

Pour repartir de zéro : arrêter l'application et supprimer le dossier data/.

Déploiement (Railway)

Un Dockerfile est fourni. Variables d'environnement à définir sur la plateforme (jamais dans le code) :

SPRING_PROFILES_ACTIVE=prod
DATABASE_URL=jdbc:postgresql://HOST:5432/DB
DATABASE_USER=...
DATABASE_PASSWORD=...
APP_SUPERADMIN_PASSWORD=un-mot-de-passe-long-et-unique
APP_SEED_DEMO=true # seulement pour créer les écoles de démonstration
APP_DEMO_PASSWORD=... # mot de passe des comptes de démonstration

Au premier démarrage sur une base vide, l'application crée le compte superadmin avec le mot de passe APP_SUPERADMIN_PASSWORD, et, si APP_SEED_DEMO=true, les deux écoles de démonstration. Les tables sont créées automatiquement (ddl-auto=update). Penser aux sauvegardes régulières de la base.

Structure
src/main/java/tn/ecole/fun
model/ entités JPA (School, AppUser, Student, SchoolClass, Subject, Grade, Payment, Message, Homework, Assessment, AuditLog)
repo/ dépôts Spring Data (tous filtrés par école)
service/ moyennes et badges, paiements, messagerie, devoirs, évaluations, audit, utilisateur courant
bi/ calculs du module décisionnel
web/ contrôleurs MVC
security/ Spring Security (formulaire, BCrypt, rôles)
config/ DataLoader (superadmin et données de démonstration)
src/main/resources
templates/ pages Thymeleaf
static/ CSS, JS, manifeste PWA
src/test tests d'isolation entre écoles et du module BI
Pas encore fait

Emploi du temps avec détection de conflits, suivi des absences, notifications par e-mail ou push, bulletins en vrai PDF côté serveur, import/export CSV, inscription en ligne par les parents.🦉 École Fun — SaaS de gestion scolaire multi-écoles

Application web Java 21 / Spring Boot 3 (Thymeleaf, Spring Security, JPA) de gestion d'établissements scolaires, avec une interface colorée et ludique. Elle est multi-écoles : plusieurs établissements utilisent la même application et la même base de données, et chacun ne voit que ses propres données.

Projet pratique – Cloud et Big Data (ISGS Sousse). Réalisé par Jamila Kadri.

Application en ligne : https://ecole-fun-production.up.railway.app
Hébergement : Railway (application + base PostgreSQL).

Les identifiants de démonstration sont fournis par e-mail et dans le document Word joint à la remise du projet.

Rôles et droits
Rôle Ce qu'il peut faire
Super-administrateur (propriétaire du SaaS) Crée les écoles et le compte de leur directeur. Rattaché à aucune école, il ne voit aucune donnée d'élève
Directeur (administrateur de l'école) Gère son école : comptes, élèves, classes, matières, paiements ; supervise notes, devoirs, contrôles et calendrier ; accède au module Décisionnel (BI)
Enseignant Saisit les notes, publie les devoirs et planifie les contrôles de ses matières
Comptable Enregistre les paiements, imprime les reçus, suit les retards
Parent Voit uniquement ses propres enfants (fiche, bulletin, paiements, devoirs, calendrier)
Élève Voit uniquement sa propre fiche et son bulletin
Fonctionnalités
Multi-écoles et isolation des données : chaque donnée appartient à une école. L'école d'un utilisateur est déterminée côté serveur à partir de son compte, jamais depuis la page. Les requêtes filtrent par école, et un identifiant appartenant à une autre école renvoie « introuvable ».
Gestion scolaire : comptes, élèves, classes (avec capacité), matières (avec coefficients), notes, bulletin imprimable.
Devoirs, contrôles et calendrier : devoirs avec date limite, évaluations (contrôle, devoir surveillé, examen, oral de synthèse), calendrier mensuel.
Paiements : solde par élève, impayés, relances, reçu numéroté et message automatique au parent.
Messagerie entre direction, enseignants, parents et élèves.
Business Intelligence et aide à la décision (réservé au directeur, bouton « Décisionnel ») : tableaux de bord général (effectifs, capacité), financier (frais attendus, encaissé, taux de recouvrement, recettes mensuelles, retards), pédagogique (moyennes, taux de réussite, élèves en difficulté) et détection des risques.
Sécurité : rôles (RBAC), mots de passe chiffrés (BCrypt), journal d'audit, suppression logique.
PWA : installable sur mobile.
Lancer en local

Prérequis : JDK 21 et Maven 3.9+.

mvn spring-boot:run

Puis ouvrir http://localhost:8080. En local, la base H2 est créée dans ./data et un jeu de données de démonstration est généré au premier lancement : deux écoles fictives (« Les Palmiers » et « Les Oliviers ») avec un directeur, un enseignant, un comptable, un parent et un élève chacune (identifiants préfixés palmiers- et oliviers-). Les mots de passe de démonstration sont définis dans application.properties (propriété app.demo-password) et peuvent être remplacés par la variable d'environnement APP_DEMO_PASSWORD.

Pour repartir de zéro : arrêter l'application et supprimer le dossier data/.

Déploiement (Railway)

Un Dockerfile est fourni. Variables d'environnement à définir sur la plateforme (jamais dans le code) :

SPRING_PROFILES_ACTIVE=prod
DATABASE_URL=jdbc:postgresql://HOST:5432/DB
DATABASE_USER=...
DATABASE_PASSWORD=...
APP_SUPERADMIN_PASSWORD=un-mot-de-passe-long-et-unique
APP_SEED_DEMO=true # seulement pour créer les écoles de démonstration
APP_DEMO_PASSWORD=... # mot de passe des comptes de démonstration

Au premier démarrage sur une base vide, l'application crée le compte superadmin avec le mot de passe APP_SUPERADMIN_PASSWORD, et, si APP_SEED_DEMO=true, les deux écoles de démonstration. Les tables sont créées automatiquement (ddl-auto=update). Penser aux sauvegardes régulières de la base.

Structure
src/main/java/tn/ecole/fun
model/ entités JPA (School, AppUser, Student, SchoolClass, Subject, Grade, Payment, Message, Homework, Assessment, AuditLog)
repo/ dépôts Spring Data (tous filtrés par école)
service/ moyennes et badges, paiements, messagerie, devoirs, évaluations, audit, utilisateur courant
bi/ calculs du module décisionnel
web/ contrôleurs MVC
security/ Spring Security (formulaire, BCrypt, rôles)
config/ DataLoader (superadmin et données de démonstration)
src/main/resources
templates/ pages Thymeleaf
static/ CSS, JS, manifeste PWA
src/test tests d'isolation entre écoles et du module BI
Pas encore fait

Emploi du temps avec détection de conflits, suivi des absences, notifications par e-mail ou push, bulletins en vrai PDF côté serveur, import/export CSV, inscription en ligne par les parents.

```

```
