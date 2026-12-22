# Filtrage, bannissement et quarantaine

## Ce que garantit le prototype

Les trois mécanismes sont indépendants. Une exception publicitaire ne lève jamais un bannissement. La version WebView refuse les permissions de capture, la géolocalisation et les téléchargements. Elle ne fournit pas de séparation de stockage entre les onglets.

| Action | Version Android 0.1 | Limite vérifiable |
|---|---|---|
| Requête de sous-ressource | WebViewClient et ServiceWorkerClient interrogent le filtre C++ de suffixes via JNI. | Les sous-requêtes redirigées, certaines données déjà en cache et les sockets peuvent échapper aux callbacks. Les workers n’héritent pas des exceptions par onglet. |
| Nettoyage | Suppression des clés connues dans les URL saisies et certains liens GET avec geste. Préservation des paramètres répétés, fragments et de plusieurs signatures. | Les liens signés non reconnus peuvent casser. Un GET réémis peut perdre son référent. |
| Cosmétique | CSS après chargement de la page, sélecteurs publicitaires et bannières connues. Zap enregistre un chemin DOM par hôte. | Flash possible. Les pages à structure variable peuvent masquer le mauvais élément. Une bannière masquée ne signifie ni acceptation ni refus. |
| Bannissement | Appui long pour la session, menu pour une durée de 24 h ou permanente. Hôte et descendants ou extension au domaine enregistrable selon la liste des suffixes publics. Ferme les vues correspondantes, y compris celles masquées. | Ne révoque pas tous les flux déjà ouverts dans les autres pages. IPv6 littéral non pris en charge dans la saisie. |
| Quarantaine | Transport WebView transitoire sans affichage, JavaScript ni chargements réseau autorisés, interception de la première URL disponible, destruction sous 2 s. File en mémoire, trois captures simultanées et trente entrées. | Aucune partition privée. Destination initiale parfois inconnue. Une ouverture validée recrée une navigation GET dans le profil courant, ce qui casse certains parcours POST ou avec opener. |

## 1. Filtre cible C++

**Entrées.** Un compilateur hors processus convertit des listes autorisées par leur licence en tables de suffixes inversés, index de jetons d’URL, types de ressources, domaines initiateurs et exceptions. Une règle compilée comprend un identifiant, une priorité, un prédicat première ou tierce partie, une action et une échéance. Rejeter les expressions trop coûteuses, les transformations de code arbitraire et les options non gérées. Publier un rapport de couverture et une empreinte de chaque source.

**Chemin critique.** Normaliser avec GURL et le service de domaines enregistrables Chromium, en incluant les suffixes privés. Ne jamais découper aux deux derniers labels. Classer les sites selon le schéma et le domaine enregistrable. Traiter les IP comme des valeurs exactes. Conserver la casse des chemins et les octets d’origine des valeurs de requête. Pour chaque saut, appliquer cet ordre déterministe.

1. Refuser une destination bannie ou une chaîne explicitement révoquée, y compris pour une exception de site.
2. Vérifier les paramètres obligatoires du profil puis les exceptions de compatibilité temporaires, limitées au site principal et au type concerné.
3. Tester les suffixes réseau puis les motifs HTTP sur l’URL, la catégorie de ressource et l’initiateur. Ne pas bloquer un domaine partagé entier si seul un chemin publicitaire est connu. Filtrer les pixels de webmail à partir du contexte et d’une liste, sans supposer que toute petite image est un traceur.
4. Pour un lien de navigation GET, supprimer les identifiants de campagne connus avant émission. Exclure OAuth, paiements, liens signés et URL à sémantique inconnue. La suppression de paramètres affiliés est une préférence distincte.
5. Consigner localement le motif, la catégorie et la durée de décision sans URL complète. Répondre par une erreur de blocage explicite. Aucun proxy d’interception TLS.

**DNS, HTTP et scripts.** Contrôler la destination au niveau fabrique avant résolution. Pour les résolutions explicites, spéculatives et préconnexions, appliquer une table minimale au contexte réseau en tenant compte de la partition. Éviter une interdiction globale d’adresse IP de CDN. Le mode strict limite les scripts tiers selon leur origine et leur type, avec exception temporaire sur rupture. Pour l’anti-empreinte, utiliser une réduction de précision homogène par site, puis tester les incohérences canvas, audio et Client Hints. Ne pas dériver une identité stable entre domaines.

**Smart Reflow et Zap.** Appliquer le CSS avant le premier rendu quand cela est possible. Lier les ressources bloquées à leur conteneur et ne replier un parent que si aucun contenu utile ou élément accessible ne subsiste. Observer les mutations par lots et limiter le temps par image. Zap doit prévisualiser la cible, proposer annulation, stocker un sélecteur stable avec contexte et suspendre la règle si elle devient ambiguë. Ne pas retirer les contrôles de paiement ni les formulaires. Désactiver la règle d’un site en un geste.

**Consentement, contenus sponsorisés et pièges.** Utiliser des adaptateurs CMP testés pour refuser les options facultatives lorsqu’un refus réel est disponible. Sinon masquer les bannières connues sans fabriquer de consentement, proposer leur restauration et distinguer les deux compteurs. Détecter Taboola, Outbrain et les blocs éditoriaux sponsorisés par sélecteurs explicites. Les urgences factices, faux boutons, cases précochées et superpositions invisibles entraînent un avertissement ou une seconde confirmation. Préserver les choix légitimes. Les adaptations anti-détection se limitent à des substituts locaux sans réseau pour les API de mise en page attendues. Ne jamais simuler une impression facturable, un clic ou une preuve de lecture.

**Vidéo.** Pour SponsorBlock, demander le consentement avant consultation externe, utiliser les préfixes d’empreinte et le filtrage local des réponses, borner les intervalles à la durée et offrir Annuler. Prévoir un cache local et un interrupteur par site. Si la publicité est insérée côté serveur, exploiter uniquement les repères explicites et le saut autorisé du lecteur. Sans marqueur fiable, laisser le flux intact. Ne pas tenter de contourner le DRM.

**Tableau de bord.** Afficher les nombres observés immédiatement. Estimer les octets évités par médiane de catégorie issue de traces de test consenties avec intervalle d’incertitude. Estimer le temps via essais A/B de chargement sur la même page et le même réseau. Ne pas sommer les latences de ressources parallèles. Omettre l’estimation si les échantillons sont insuffisants. Le soutien éthique facultatif autorise des créations statiques vérifiées, sans JavaScript, identifiant, pixel, cookie ni redirection de mesure. Aucun domaine banni ne peut être réactivé par cette option.

## 2. Kill-Switch cible

Schéma logique d’une entrée : hôte canonique, portée exacte ou sous-arbre, profil, mode d’expiration, échéance, génération, compteur. Pour la racine, calculer eTLD+1 avec suffixes privés. Interdire un suffixe public seul. Présenter le nom ASCII en cas d’IDN ambigu. Durée 24 h conservée en UTC avec contrôle monotone en cours de session. Une règle session ne survit pas à la fin du profil.

| Étape | Point d’application | Condition de réussite |
|---|---|---|
| Décision utilisateur | Contrôleur du profil sur le thread UI | Installer immédiatement la génération N+1 et suspendre les nouvelles ouvertures concernées. |
| Navigation | NavigationThrottle, contrôle avant activation et création de fenêtres | Arrêter document, iframe, meta refresh, location, redirections, activation BFCache et préchargements interdits. |
| Ressources | Fabriques URLLoader de cadres et workers, suivi des redirections, cache et réponses synthétiques | Couvrir fetch, XHR, balises, beacon, service worker et cache. Ne pas considérer le DNS seul comme un blocage. |
| Connexions | Adaptateurs de création WebSocket et WebTransport, registre de flux par partition et origine | Refuser les nouveaux flux, annuler les flux actifs concernés. Pour HTTP/2 ou HTTP/3 partagé, révoquer le flux ciblé sans exclure toutes les origines du serveur. |
| Révocation | Index des WebContents, workers et chaînes d’ouverture | Stopper les documents ciblés, invalider les jetons de réouverture et effacer les entrées interdites du tiroir. Empêcher une réponse tardive de ressusciter une chaîne. |
| Confirmation | Accusé de réception des contextes concernés | Afficher « actif » après convergence. Si un processus tombe, maintenir le verrou et réinstaller la politique avant reprise. |

Une restauration autorise les **prochaines** demandes, sans relancer la précédente. L’import doit être borné, prévisualisé et atomique. Un compteur par règle déduplique les refus vus par plusieurs couches. Un test de course vérifie qu’après acquittement aucune nouvelle requête vers la cible n’atteint un serveur témoin, y compris après restauration du cache et redémarrage du Network Service.

## 3. Popup Jail cible

**Avant création.** Examiner CanCreateWindow, la politique de WebContents et la création de nouveaux contenus. Utiliser un identifiant de chaîne interne, l’origine réelle du cadre, le site supérieur, la destination, la disposition et l’activation utilisateur. Ne pas accepter une origine déclarée en JavaScript. Si la décision arrive trop tard pour choisir une partition sûre, annuler et conserver seulement la demande. Ne jamais commencer la navigation dans la partition ordinaire pour la déplacer ensuite.

**États.** Demandée → refusée ou retenue → aperçu facultatif → supprimée, expirée ou ouverte par l’utilisateur. Regrouper par chaîne et source, limiter à huit sauts et trente entrées, purger après cinq minutes. Une destination vide ou un POST sans corps transférable reste non rejouable. Les autorisations, sélecteurs de fichier, boîtes modales, presse-papiers, plein écran, téléchargements, son et focus sont bloqués avant le premier document. Le parent ne reçoit ni référence exploitable ni canal opener.

**Aperçu isolé.** Par défaut stocker uniquement les métadonnées. Sur demande charger un GET éligible dans un WebContents muet, hors écran, dans un BrowserContext en mémoire sans identifiants ni référent. Aucun préchargement de lien signé, paiement, OAuth ou URL à usage unique. Revalider chaque redirection et traiter les ouvertures filles dans la même chaîne. Après première image ou deux secondes, figer une miniature locale et détruire le contexte. Une requête d’aperçu peut révéler l’IP au site. Proposer le mode sans aperçu.

**Tiroir.** Afficher source, cadre, hôte final observé ou « inconnu », URL consultable avec paramètres sensibles masqués, chaîne et nombre de tentatives. Supprimer, vider, bannir la source ou ouvrir dans un nouvel onglet. Une promotion revérifie les règles et recrée le GET, sans copier le stockage de quarantaine. Ne jamais rejouer automatiquement un POST ou un jeton.

**OAuth, SSO et 3DS.** Sur geste vérifié, avant l’ouverture, proposer une fenêtre de compatibilité distincte limitée au triplet site initiateur, fournisseur et origine de retour. Pas d’autorisation globale fondée sur une chaîne comme « login ». Accorder une seule transaction pendant 120 s, exiger HTTPS, vérifier chaque saut et refermer au retour prévu. Une relation opener ou une partition partagée n’est possible que dans ce parcours visible et consenti. La validation state, nonce et PKCE reste à la charge du client d’authentification. En cas d’ambiguïté, proposer de relancer depuis le marchand dans un navigateur compatible. Tester annulation, double clic, expiration et retour inattendu avec des fournisseurs de test.
