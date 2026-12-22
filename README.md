# ✦ Antares pour Android

Navigateur expérimental en français, avec une file de pop-ups et un bouton de bannissement par domaine. L’APK 0.1 utilise **Android System WebView (Chromium)** et un petit moteur C++ par JNI. La conception du fork Chromium est fournie séparément.

[Préversions Android](https://github.com/capmaster2023/Antares/releases) · [Compilations et tests](https://github.com/capmaster2023/Antares/actions/workflows/android.yml)

## Essayer en 30 secondes

1. Installer **Antares.apk** sur un téléphone Android 9 ou plus récent, architecture ARM64, ou sur un émulateur x86_64. Utiliser une version de WebView à jour.
2. Saisir une recherche ou une adresse HTTPS. Les recherches passent par DuckDuckGo. Essayer une adresse comme `https://example.org/?utm_source=test&article=42` et vérifier que le paramètre article reste présent.
3. Maintenir **✦** pour bannir le domaine et ses sous-domaines pendant la session. Un appui court permet aussi de choisir 24 h, une durée permanente ou le domaine enregistrable. Restaurer via **⋮ → Domaines bannis**. Pour transférer des règles, utiliser le dernier choix du menu **⋮**. La copie JSON passe par le presse-papiers Android.
4. Ouvrir **File** pour examiner les demandes de fenêtres, supprimer une entrée, bannir la source ou ouvrir une destination HTTPS connue. Une cible inconnue ne peut pas être ouverte.
5. Utiliser **✦ → Zap** puis toucher un élément à masquer. En cas d’erreur, annuler les masquages du site. Taper `/lecture` dans la barre ou utiliser Ctrl/Cmd + K pour accéder aux commandes.

## Périmètre réel

| Disponible dans cet APK | Reste à développer |
|---|---|
| Onglets en mémoire (12 maximum), reprise de la page active depuis l’accueil, recherche dans la page, lecture texte et thèmes clair/sombre | Arbre, split, hibernation, restauration fiable après crash, budgets par espace, synchronisation et IA locale |
| Liste C++ embarquée, règles CSS de masquage, nettoyage de liens, statistiques locales et suspension par site | Intégration au Network Service, filtrage DNS, listes dynamiques, gestion du consentement, SponsorBlock, anti-SSAI et mesures de temps ou de données économisées |
| Bannissement de session, 24 h ou permanent, gestion JSON et fermeture des vues ciblées | Révocation complète de sockets, de toutes les redirections et de tous les workers |
| Demandes de fenêtres retenues, sans navigation volontaire en arrière-plan, et décision manuelle | Conteneurs isolés, onglet jetable, aperçu figé, suivi complet des chaînes et compatibilité OAuth/3DS |

**Précautions de test.** Les onglets partagent leurs cookies et leur stockage. Le blocage par WebView ne couvre pas toutes les voies réseau. Éviter les données sensibles, les paiements et les connexions importantes. Les téléchargements et permissions multimédias sont désactivés. Le masquage de bannières ne choisit pas les préférences de consentement. Les éléments identifiés par Zap peuvent changer au prochain chargement. La signature de test change à chaque compilation. Pour installer une autre compilation, une désinstallation peut être nécessaire et celle-ci efface les données locales.

## Dossier de conception

- [Architecture et séparation des processus](docs/architecture.md)
- [Spécifications du bloqueur, du Kill-Switch et de Popup Jail](docs/protections.md)
- [MVP en trois phases, critères mesurables et matrice des risques](docs/roadmap.md)

## Compiler et tester

Sur Linux x86_64, prévoir JDK 17 complet avec JAVA_HOME, Android SDK avec ANDROID_HOME, plateforme 35, Build Tools 35.0.0, NDK récent, g++, Python 3 et zip. Le script utilise directement aapt2, javac, D8, Clang, zipalign et apksigner.

```sh
bash build.sh
```

Le script exécute les tests C++ et Java, assemble les bibliothèques arm64-v8a et x86_64, puis vérifie la signature de **build/Antares.apk**. Ne jamais distribuer le répertoire de construction complet. La CI conserve seulement l’APK. Le test d’intégration sous Android 35 utilise un hôte Linux jetable avec KVM. Consulter le résultat de chaque étape dans Actions, car l’archive de compilation est déposée avant le test d’installation.

Les domaines enregistrables utilisent les données [Public Suffix List](https://publicsuffix.org/list/) livrées par le JDK, incluant les suffixes privés, sous [Mozilla Public License 2.0](https://mozilla.org/MPL/2.0/). Le script retire l’indicateur ICANN/privé de chaque ligne et conserve les deux catégories. Aucune liste de navigation n’est téléchargée par le navigateur au lancement.
