# Releases and Google Play

## How releases work now

Every merge to `main` builds a signed app and puts two files on the [Releases page](https://github.com/Garemat/FSUO/releases):

- **`.apk`** to install directly on a phone.
- **`.aab`** for Google Play.

The version goes up by itself: v1.0.0, v1.0.1 and so on. To jump to a bigger number such as v1.1.0, run **Actions → Release → Run workflow** and choose "minor" or "major".

## Putting the app on Google Play

This is done once, by the person who will own the listing.

1. Create a [Google Play developer account](https://play.google.com/console/signup). There is a one-time fee and Google checks your identity.
2. Create the app in Play Console. Accept **Play App Signing** when asked.
3. **Upload the first `.aab` by hand** under Testing → Internal testing. Google does not accept the first upload from a robot.
4. Fill in the listing: description, screenshots, a 512×512 icon, a 1024×500 banner, content rating and data safety. The answer to every data collection question is "no". For the privacy policy, use `https://github.com/Garemat/FSUO/blob/main/PRIVACY.md`.
5. New personal accounts must run a closed test with a group of testers before the app can go public. Play Console shows the current requirement.

Do this before sharing the app widely: the ID `io.github.garemat.fsuo` cannot be changed once it is on Google Play.

## Automatic uploads

After the first manual upload, releases can go to the internal testing track by themselves.

1. In Google Cloud, create a service account and download its JSON key.
2. In Play Console, under Users and permissions, invite the service account's email address and allow it to release to testing tracks.
3. In this repository, open **Settings → Secrets and variables → Actions** and add a secret named `PLAY_SERVICE_ACCOUNT_JSON` containing the whole file.

The next release uploads itself. Moving a version from internal testing to the public stays a button you press in Play Console.

## Signing key

Google Play only accepts updates signed with the same key. It is stored in these repository secrets: `RELEASE_KEYSTORE` (base64), `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`. GitHub never shows secrets again, so whoever maintains the app must keep a backup of the original file and password.

If it is lost, Google can replace the upload key for a Play app. People who installed the `.apk` directly would have to uninstall first, losing their saved forces.

## If updates stop appearing

GitHub pauses scheduled jobs in public repositories after 60 days without activity. Open **Actions → Check for new game data** and press **Enable workflow**.
