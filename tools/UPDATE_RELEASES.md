# Pasin update delivery
- Bazaar: official BazaarUpdater SDK checks the version published for the installed package and opens the official update/install flow. SDK source is pinned and licensed in assets/licenses.
- Myket, Play and direct installs: optional publisher HTTPS JSON release feed; no verified Myket availability SDK is configured. Do not mark a version available until the matching store has actually published it.
- Configure the feed URL on the first distributed APK, e.g. Gradle property pasinUpdateFeedUrl in a private local Gradle properties file, or -PpasinUpdateFeedUrl=https://YOUR-DOMAIN/pasin/releases.json.
- Without the URL the app does not invent an available version. Bazaar can still check natively.
- JSON shape: {"package":"com.saeedgolchin.pasin","channels":{"myket":{"versionCode":23,"versionName":"1.7.7"},"direct":{"versionCode":23,"versionName":"1.7.7","url":"https://YOUR-DOMAIN/pasin/Pasin-1.7.7-release.apk"}}}
- Only publish a channel entry after its corresponding APK is available with the same signing key. Direct URL must be HTTPS on the feed's host; the browser handles downloading and Android asks the user to confirm installation. Do not serve a debug APK.
- Alarm features operate offline; version checks are optional network operations. No APK installation permission is requested by Pasin.
