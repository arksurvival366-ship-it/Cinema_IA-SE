# Prompt complet — Application Android « VoxLivre »

Crée une application Android native en Kotlin et Jetpack Compose (Material Design 3, `enableEdgeToEdge()`) nommée **VoxLivre**, dédiée à la transformation illimitée de fichiers audio `.aac` (et `.m4a` / `.wav`) en véritables livres audio immersifs au format `.mp3`, sans aucun quota ni limite d'utilisation.

## Objectif principal
- Importer n'importe quel fichier `.aac` via le sélecteur système Android (`OpenDocument`, sans permission de stockage large) ou générer un fichier `.aac` de démonstration intégré (dialogue Femme + Homme).
- Préserver fidèlement les voix dynamiques **Femme** et **Homme** d'origine sans ajouter aucun effet sonore, réverbération, musique ou bruitage (*mode voix pure verrouillé*).
- Nettoyer le signal audio : filtre passe-haut 85 Hz, réduction de bruit adaptative configurable (*Doux*, *Studio*, *Silence Pur*), amélioration douce de la clarté vocale, nivellement dynamique (*Naturelle* ou *Immersive*) et normalisation du volume livre audio.
- Détecter automatiquement les tours de parole Femme / Homme par estimation de fréquence fondamentale (F0) et générer un chapitrage automatique sur les pauses longues.
- Encoder le résultat en véritable fichier **`.mp3`** (128, 192 ou 320 kbps) avec tags **ID3v2** (titre, narrateurs/auteur, album, genre *Audiobook*).

## Fonctionnalités complémentaires
1. **Studio Voix Duo (Femme & Homme hors ligne)** :
   - Éditeur de dialogue multi-répliques permettant d'écrire ou de coller un script balisé (`[Femme]` / `[Homme]`), de régler la vitesse par réplique, d'écouter un aperçu vocal via `TextToSpeech` et de générer un livre audio `.mp3` sans limite de longueur.
2. **Bibliothèque & Lecteur immersif** :
   - Lecteur intégré avec forme d'onde bicolore (rose pour les voix féminines, cyan pour les voix masculines), contrôle de vitesse (`0.85x` à `1.6x`), avance/retour rapide, saut par chapitre et mini-lecteur persistant.
3. **Liens de téléchargement externe & Exports** :
   - Serveur HTTP local intégré (avec support `Range` / reprise) générant des liens de téléchargement externe directs (`http://127.0.0.1:<port>/download/...` et URL réseau Wi-Fi LAN) accessibles depuis un navigateur ou un autre appareil, plus export vers `Téléchargements/VoxLivre` (`MediaStore`) et partage du fichier `.mp3` via `FileProvider`.

## Direction visuelle & Ergonomie
- Thème sombre éditorial audio haut de gamme : fond obsidienne (`#0E1015`), surfaces ardoise, or bruni (`#F2B84B`) pour les actions principales, rose corail (`#F472B6`) pour les voix féminines, cyan (`#38BDF8`) pour les voix masculines et vert émeraude (`#34D399`) pour les badges *Illimité • 0 Quota* et *Voix pures • Sans bruits*.
- Navigation adaptative (`NavigationBar` sur mobile, `NavigationRail` sur grands écrans) entre 3 onglets : **Studio AAC**, **Voix Duo** et **Bibliothèque**.
