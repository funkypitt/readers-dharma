# Politique de confidentialité — Reader's Dharma

*Dernière mise à jour : 22 décembre 2026*

Reader's Dharma (`com.freedomfighter.readersdharma`) est une application libre et indépendante publiée par Pierre Gallaz. Elle permet de chercher, écouter, télécharger, transcrire localement sur le téléphone et lire page par page les enseignements bouddhistes hébergés sur [Dharma Seed](https://dharmaseed.org). Elle est gratuite, sans publicité, sans compte et sans pistage.

## Données collectées

Aucune. L'application ne collecte, ne stocke ni ne transmet aucune donnée personnelle à son éditeur ni à aucun tiers, et n'intègre aucune bibliothèque d'analyse d'audience, de publicité ou de rapport de plantage.

## Catalogue, écoute et téléchargements hors ligne

L'application embarque un index complet hors ligne du catalogue public de Dharma Seed. Lorsqu'une connexion est disponible, elle effectue au plus une fois par jour une mise à jour incrémentale légère auprès de `dharmaseed.org/api/1/` (désactivable dans *Réglages*), et ne télécharge les enregistrements audio ou portraits publics des enseignants depuis `dharmaseed.org` que lorsque vous les écoutez, les affichez ou les téléchargez.

Les causeries demeurent l'œuvre de leurs enseignants et de Dharma Seed (`CC BY-NC-ND 4.0`). Les liens optionnels de *dāna* (don) ouvrent simplement une page publique de don dans votre navigateur : celle de Dharma Seed, ou, dans la version GitHub et F-Droid, également celle de l'enseignant. La version Google Play renvoie uniquement vers la page de don de Dharma Seed. Aucun paiement n'est traité dans l'application.

## Transcription, lecture, résumé et traduction sur le téléphone

La transcription vocale (`whisper.cpp`), le découpage en paragraphes, ainsi que le résumé et la traduction optionnels (`llama.cpp`) s'exécutent intégralement sur votre téléphone : aucun audio ni texte ne quitte l'appareil.

Lors de la première transcription, traduction ou synthèse, l'application télécharge le modèle nécessaire depuis `huggingface.co` (avec miroirs de secours automatiques sur `github.com/funkypitt/readers-speech` et `gallaz.ch/models`, ou import d'un fichier `.bin` / `.gguf` local) par simple requête HTTPS sans identifiant personnel. Vous pouvez supprimer tout modèle téléchargé à tout moment depuis *Réglages* ; les autres applications de la série *Reader's* signées par le même éditeur peuvent les lire sans les retélécharger en double.

## Notes, favoris, collections et export WebDAV optionnel

Vos positions d'écoute, favoris, collections, notes personnelles, MP3 hors ligne et transcriptions restent dans le stockage privé de l'application sur votre téléphone. Si vous configurez une bibliothèque WebDAV optionnelle (par ex. votre kDrive ou Nextcloud pour *Reader's Books*), les transcriptions y sont déposées sous forme de livres EPUB, et nulle part ailleurs.

## Contact

Pierre Gallaz — pierregallaz@gmail.com

Code source : https://github.com/funkypitt/readers-dharma
