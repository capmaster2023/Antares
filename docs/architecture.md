# Architecture cible et décision de départ

**Statut — proposition pour le fork.** Le code installé par la version 0.1 utilise WebView, sans correctif Chromium. L’interface Java, les préférences locales et le noyau de filtrage C++ servent à tester les usages Android. Un fork ultérieur devra réimplémenter les points d’intégration. Le passage au fork est une décision de sécurité et de coût de maintenance à prendre après les mesures de la semaine 6.

## Frontières d’exécution

| Zone | Responsabilité cible | Interface et limite |
|---|---|---|
| Android, UI Chromium | Barre d’adresse non recouvrable, actions du bouclier, arbre des onglets, tiroir, espaces et commandes | Transmet une intention identifiée par onglet et génération. Ne reçoit aucun objet réseau vivant. |
| Processus navigateur, C++ | Un contrôleur par profil possède les règles, le graphe parent/enfant, les exceptions et les autorisations. Un observateur de WebContents suit navigation, activation, audio, crash et fermeture. | Source d’autorité. Le renderer ne choisit ni l’identité ni la partition. Accès par interfaces Mojo étroites et versionnées. |
| Navigation, C++ | NavigationThrottle via le registre de navigation du ContentBrowserClient. Vérifier démarrage, redirection et réponse des cadres principaux et secondaires. | Les activations BFCache, pages préchargées et navigations même document nécessitent aussi des contrôles de cycle de vie. |
| Réseau, C++ | Interposer une URLLoaderFactory côté navigateur pour HTTP(S), workers et sous-ressources. Réserver les contrôles bas niveau de sockets et l’annulation au Network Service. | Politique compilée immuable par NetworkContext. Aucune lecture disque, aucun appel bloquant vers l’UI par requête. Vérifier aussi FollowRedirect et les voies non HTTP. |
| Identité, C++ | Associer chaque espace et conteneur à un BrowserContext ou une StoragePartition dédiée, et celle-ci à un contexte réseau. | Profil privé en mémoire pour le jetable. Séparer cookies, DOMStorage, IndexedDB, caches, workers, autorisations, auth HTTP et pools de connexions. |
| Renderer Blink | Monde isolé pour le masquage, les sélecteurs Zap, l’extraction de texte et la détection de longues tâches | Aucune politique secrète. Un renderer compromis ne peut pas désactiver le blocage réseau. |
| Services utilitaires isolés | Compilation des listes, index plein texte, modèles locaux, scan des téléchargements | Échanges bornés, quotas de mémoire, arrêt sur dépassement. Aucun accès au profil complet. |

### Trajet d’une navigation

1. L’UI résout l’espace et l’identité **avant** de créer le WebContents. Une règle de changement d’identité ouvre une nouvelle instance et ne transfère ni cookies ni historique.
2. Le navigateur associe à la requête un identifiant de partition, un site principal, une origine initiatrice, un type de ressource et une génération de politique. Les métadonnées proviennent du navigateur.
3. Le contrôle de navigation et le filtre réseau consultent la même décision déterministe. Un refus affiche un interstitiel local pour le document principal et renvoie une erreur bloquée pour une sous-ressource. Dédupliquer les compteurs par identifiant de requête.
4. Une fois le document validé, le navigateur transmet uniquement les sélecteurs applicables au renderer. Un changement d’origine invalide les résultats tardifs, y compris les actions du tiroir.
5. La télémétrie locale agrège par jour et par motif. N’enregistrer ni paramètres de requête, ni corps, ni texte des formulaires dans ces compteurs.

## Performance, session et restauration

- **Budgets**. Attribuer la mémoire privée et une fraction des processus partagés à chaque espace. Échantillonner PSS, temps CPU et tâches longues toutes les 5 s, puis ralentir la collecte sur batterie. Seuil souple initial à 80 % du budget pendant 15 s, puis gel des onglets invisibles. Au dépassement, écarter le moins récemment utilisé. Une limite stricte exige des processus dédiés et des mécanismes du système. Aucun plafond dur promis pour des renderers partagés.
- **Hibernation**. États actif → masqué → gelé → écarté. Exclure audio, appel, capture, transaction, téléversement et saisie non restaurable. Conserver une miniature réduite, l’URL, le défilement et les champs ordinaires autorisés par origine. Écriture atomique chiffrée par clé Android Keystore. Au retour, vérifier l’origine, la forme du document et les noms de champs avant restauration, sans renvoyer de POST. Jamais de carte, code, mot de passe, fichier ni session jetable. Prévoir une purge à 24 h et une action d’effacement.
- **Fuites JS**. Combiner croissance du tas après plusieurs GC, longues tâches et charge CPU sur trois fenêtres de 30 s. Afficher « activité élevée » avec gel proposé. Une corrélation ne prouve pas une fuite. Ne pas provoquer de GC forcé en production.
- **Préchargement**. Une seule anticipation de même site sur Wi-Fi non limité, sans économie de données ni économie de batterie. Annuler au changement de réseau, au bannissement ou au passage hors écran. Aucun préchargement pour une URL signée, une fenêtre retenue ou une session éphémère.
- **Liens morts**. Sur demande, archiver titre, extrait, date et empreinte du texte lisible chiffrés. Respecter no-store, les pages privées et les suppressions. Sur 404 ou 410 proposer une copie datée, sans exécuter de script archivé.

## Confidentialité et contrôles

Le mode jetable cible un contexte hors disque par session. La fermeture du dernier onglet révoque les permissions, arrête workers et connexions, détruit le contexte, purge miniatures, index, historique et presse-papiers interne. Tester aussi l’arrêt brutal du processus et le redémarrage. Les données déjà reçues par un serveur ne sont pas récupérables.

Séparer le proxy par contexte et appliquer la même route au DNS et aux transports autorisés. Si le proxy tombe, refuser la sortie directe. Un conteneur n’obtient une autre IP que si une autre sortie est disponible. Harmoniser User-Agent et Client Hints. Le pare-feu utilise une clé (profil, site principal, origine du cadre, permission), un geste et une échéance monotone. Caméra, micro, géolocalisation, notifications et lecture du presse-papiers sont refusés par défaut. Proposer une fois, jusqu’à fermeture ou 10 minutes, après accord Android. Révoquer aussi les flux actifs.

## Politique et distribution

Exemple de **format cible**, à versionner dans Git sans historique, secrets ou valeurs des formulaires.

```json
{
  "schema": 1,
  "revision": 42,
  "workspaces": [{
    "id": "lecture",
    "memorySoftMiB": 512,
    "cpuSoftPercentOfOneCore": 40,
    "prefetch": "unmetered-same-site",
    "openHosts": ["fr.wikipedia.org"]
  }],
  "deny": [{"host":"ads.example.org","scope":"subtree","expiry":"session"}],
  "popup": {"default":"hold","maxEntries":30}
}
```

Convertir JSON ou TOML en une représentation canonique. Valider schéma, taille, plages, suffixes publics et collisions avant prévisualisation du diff. Appliquer une transaction avec journal de migration, conserver la dernière révision valide et permettre l’annulation. Les règles de sécurité locales priment sur la synchronisation. Synchroniser les espaces et leurs règles par chiffrement de bout en bout sur adhésion explicite, avec tombstones de suppression et arbitrage manuel des conflits sensibles.

Pour les listes, distribuer des deltas signés, vérifier version et empreinte, reconstruire hors ligne, permuter atomiquement deux emplacements et restaurer le précédent en un geste. Pour l’application Android, conserver une identité de signature stable et utiliser le mécanisme de mise à jour du canal choisi. Un retour moteur doit être livré comme une nouvelle version signée de code supérieur et compatible avec les données. Ne pas promettre une rétrogradation silencieuse de l’APK. WebView est mis à jour indépendamment par son fournisseur.

## Fonctions après le socle de sécurité

| Fonction | Choix d’implémentation et condition de livraison |
|---|---|
| Accueil, aperçu et thème | Cartes locales par heure et reprise explicite. Appui long sur mobile ou survol sur ordinateur. Réutiliser miniature, extrait et durée de lecture en cache, sans visite cachée. Respecter color-scheme, exclure images et vidéo de la transformation. |
| Arbre, split et anti-chaos | Stocker parent, espace, dernière activation et épinglage. Commandes Ctrl/Cmd + K. Deux vues sur téléphone et jusqu’à quatre sur tablette si le budget le permet. Regrouper les doublons par URL, résumer les groupes et offrir Annuler. |
| Recherche et IA | FTS local sur texte visible des onglets, index vectoriel de l’historique sur consentement. ONNX Runtime dans un processus isolé, accélération WebGPU si validée. Traduction de sélection, résumé, extraction JSON contrôlée par schéma ou CSV neutralisant les formules. Aucun repli cloud. |
| Lecture et comparaison | Extracteur local de texte, données Recipe et Product, unités et devises conservées. Saut vers étapes ou ingrédients. Comparer deux onglets avec liens vers les passages sources. Afficher « inconnu » en cas d’absence de preuve. |
| Saisie et annotations | Nettoyage des liens au collage explicite, texte brut ou formaté selon le champ. Notes ancrées par fragment et contexte textuel, export Markdown. Réveil avec WorkManager et notification autorisée, sans rouvrir de page en arrière-plan. |
| Média | Gain et limiteur par onglet, détection de pics sonores, vitesse, égaliseur, sous-titres et Picture-in-Picture. Capture seulement après geste et accord système. Exclure les flux protégés. |
| Téléchargements | Reprise conditionnée par Range et ETag, deux segments maximum par origine au départ. Stockage temporaire privé, vérification d’intégrité, scan local et classement par MIME validé avant export via le sélecteur Android. |
| DevTools | Enregistrement local à durée limitée et opt-in. Occulter cookies, jetons et corps sensibles. Rejouer les GET dans une partition de test, confirmation pour toute écriture, serveur de simulation sur boucle locale et inspection DOM. Pas de port de débogage public. |

## Références à réexaminer au gel de la branche

- [Contrat WebViewClient et limites des redirections](https://developer.android.com/reference/android/webkit/WebViewClient#shouldInterceptRequest(android.webkit.WebView,%20android.webkit.WebResourceRequest))
- [Transport des fenêtres Android WebView](https://chromium.googlesource.com/chromium/src/+/HEAD/android_webview/docs/how-does-on-create-window-work.md)
- [Network Service](https://chromium.googlesource.com/chromium/src/+/HEAD/services/network/README.md) et [NavigationThrottle](https://chromium.googlesource.com/chromium/src/+/HEAD/content/public/browser/navigation_throttle.h)
- [StoragePartition](https://chromium.googlesource.com/chromium/src/+/HEAD/content/public/browser/storage_partition.h) et [ContentBrowserClient](https://chromium.googlesource.com/chromium/src/+/HEAD/content/public/browser/content_browser_client.h)
