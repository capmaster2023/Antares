# Plan de livraison et risques

Les chiffres sont des **objectifs à mesurer**, pas des performances annoncées. Hypothèse de capacité pour ces douze semaines : deux ingénieurs Chromium C++, une personne Android et une personne automatisation/compatibilité, avec infrastructure de compilation Linux et appareils réels. Avec une seule personne, tenir le périmètre WebView et reporter la migration du moteur. Une branche Chromium de démonstration n’est pas un navigateur prêt à recevoir des données sensibles.

## Trois phases

| Période | Livraison et arbitrage | Critères de passage |
|---|---|---|
| Semaines 1–2 | Priorité 0. APK test, accueil, onglets, étoile de protection, bannissement et retour arrière, quarantaine de liens, suppression de traceurs et Zap. Constituer un laboratoire HTTPS local avec 20 pages déterministes et deux domaines. Mesurer avant de porter le moteur. | 30 démarrages à froid sur S24, p95 accueil interactif ≤ 1,8 s. Au moins 8 personnes sur 10 trouvent la quarantaine ou bannissent un site en moins de 30 s sans aide. Aucune régression sur les tests de noms proches, de suffixes privés, de paramètres signés et d’expiration. |
| Semaines 3–6 | Priorité 0. Geler une révision Chromium stable, construire le shell Android et la CI de rebase. Transférer le contrôleur de politique, les fabriques de chargement et la révocation des connexions. Prototyper le tiroir en mémoire, les permissions et le mode jetable. Priorité 1. Smart Reflow, exceptions et lecture. | Sur 1 000 essais après acquittement, zéro demande interdite observée par le serveur de test pour chaque transport pris en charge. Zéro fuite de cookies, IndexedDB ou cache entre deux partitions sur 100 cycles. Zéro vol de focus et zéro démarrage audio sur 100 fenêtres. Décision locale p95 < 1 ms sur 100 000 requêtes mixtes à chaud. |
| Semaines 7–12 | Priorité 0. Durcir SSO/3DS, récupération de crash, mise à jour et retour aux règles précédentes. Tester les appareils réels, accessibilité et consommation. Priorité 1. Hibernation, arbre, split à deux vues, recherche texte et groupes automatiques. Distribuer une bêta restreinte seulement si les contrôles passent. | ≥ 95 parcours réussis sur 100 sites distincts, aucune régression bloquante sur 20 parcours SSO/3DS de bac à sable. PSS médiane réduite de 20 % après 10 min sur 12 onglets inactifs face au même moteur sans hibernation. Hausse CPU médiane < 5 % et LCP p75 < +5 %. ≥ 99,5 % de sessions sans crash sur au moins 1 000 sessions. |

**Décision de fin de semaine 6.** Si une mise à niveau stable ne peut pas être reconstruite et validée dans les délais, maintenir l’APK WebView comme expérimentation, interdire les promesses de coupure exhaustive et continuer les essais sur le fork hors diffusion générale. Ne pas compenser un test manquant par une note marketing.

**Après la semaine 12.** Prioriser la synchronisation chiffrée, le comparateur, les rappels, les annotations, le presse-papiers et le gestionnaire de téléchargements. Ouvrir des chantiers séparés pour la traduction et l’IA locales, le traitement audio et vidéo, la reconnaissance SSAI limitée aux marqueurs explicites et le replay DevTools. Chaque chantier doit avoir une option de désactivation, un budget mesurable et une validation sur appareil modeste avant activation par défaut.

## Protocole de mesure

- Références : même révision Chromium, même appareil et même corpus avec contrôles activés puis désactivés. Alterner l’ordre des essais, isoler le cache froid du cache chaud et stabiliser la température. Compléter le S24 par un modèle de 4 Go et un émulateur x86_64.
- Collecter les traces Perfetto, PSS via dumpsys meminfo, LCP et CLS des pages de test, CPU cumulée, compteurs du serveur et sorties audio. Conserver uniquement les mesures et les identifiants de scénarios. Trente répétitions par condition pour les mesures temporelles.
- Inclure iframe imbriquée, redirections 302 et 307, script location, meta refresh, fetch, WebSocket déjà ouvert, worker hors page, BFCache, préchargement, HTTP/3 partagé, formulaires POST, OAuth avec retour annulé, 3DS défi et popup sans URL.
- Tester chaque bannissement pendant une rafale, après mort du processus réseau, en navigation arrière et après restauration. Le serveur témoin tranche pour la couverture réseau. Une interface vide ne suffit pas.
- Distinguer les bannières masquées des refus confirmés, suivre le nombre de ruptures par catégorie et le taux de recours aux exceptions. Pour les sites de test du masquage, viser au moins 90 % de bannières traitées et aucune acceptation automatique.

## Matrice des risques

| Risque | Probabilité / impact | Indicateur d’alerte | Mesure et responsable |
|---|---|---|---|
| Retard sur les correctifs Chromium | Élevée / critique | Plus de 48 h après un correctif critique ou rebase non compilable | Responsable moteur. Série de correctifs courte par composant, intégration quotidienne, compilation de secours sans fonctions expérimentales, suspension de la bêta si le correctif tarde. |
| Faux positifs et régression des sites | Élevée / élevé | Plus de 5 échecs pour 100 parcours ou achat bloqué | Responsable compatibilité. Isoler la règle fautive par identifiant, désactivation par site, listes A/B signées et restauration immédiate de la dernière révision saine. |
| SSO et paiements | Élevée / critique | Retour perdu, double débit simulé, mauvaise origine autorisée | Sécurité. Relance visible depuis le site initial, jamais de répétition automatique de POST, jeton par transaction et tests de bac à sable. |
| Isolation incomplète | Moyenne / critique | Un seul cookie, worker ou flux partagé non prévu | Moteur. Refuser l’ouverture si la partition est indisponible. Désactiver le mode concerné jusqu’à validation de non-régression. |
| DRM et Widevine | Élevée / élevé | Refus EME, qualité réduite ou absence de certification | Produit. Valider licences, support CDM et codecs avec les fournisseurs sur appareils physiques. Proposer une ouverture externe après accord. Aucune tentative de déchiffrement ou promesse HD. |
| Mémoire, CPU et batterie | Élevée / élevé | OOM, charge de fond, p95 filtre > 1 ms | Performance. Limiter les aperçus, supprimer le prerender sur réseau limité, réduire les vues simultanées et désactiver l’inférence locale sous pression. |
| Données sensibles restaurées | Moyenne / critique | Champ confidentiel présent dans une sauvegarde ou un journal | Android. Exclusion par défaut, coffre local, vérification d’origine, purge et tests de redémarrage après interruption. |
| Distribution, signature et règles compromises | Moyenne / critique | Nouvelle clé imprévue, delta invalide ou liste anormalement large | Livraison. Clé stable protégée hors dépôt avant bêta, versions monotones, validation des signatures, diff et déploiement progressif. La clé de test actuelle n’est pas réutilisable. |
| IA imprécise ou trop coûteuse | Moyenne / élevé | Chiffre inventé ou mémoire au-delà du budget | Services locaux. Citer les segments sources, validation de schéma, bascule vers extraction déterministe, aucune transmission cloud automatique. |
