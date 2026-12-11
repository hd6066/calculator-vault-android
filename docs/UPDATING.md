# In-app updates: one-time setup and release routine

## Why this is needed
Android only installs an update over an installed app if both APKs are signed with the **same key**.
Normal GitHub debug builds get a different random key every time, so they can never update each other.
Releases therefore use your own permanent key, kept only in GitHub Secrets.

## One-time setup (Termux)
1. `pkg install -y openjdk-17`
2. Create the key (choose a strong password, remember the alias `calculator`):
   `keytool -genkeypair -v -keystore ~/calculator-release.jks -alias calculator -keyalg RSA -keysize 4096 -validity 10000`
3. **Back up `~/calculator-release.jks` and its password somewhere safe (not in Git).** If it is lost, nobody can update the app; everyone must uninstall and reinstall.
4. Store it as secrets of the repo:
   - `base64 -w0 ~/calculator-release.jks | gh secret set KEYSTORE_BASE64 -R hd6066/calculator-vault-android`
   - `gh secret set KEYSTORE_PASSWORD -R hd6066/calculator-vault-android`
   - `gh secret set KEY_ALIAS -R hd6066/calculator-vault-android`  (type: calculator)
   - `gh secret set KEY_PASSWORD -R hd6066/calculator-vault-android` (same as keystore password if you pressed Enter)
5. The app asks GitHub without any token, so the release repository must be **public**:
   `gh repo edit hd6066/calculator-vault-android --visibility public --accept-visibility-change-consequences`
   (This makes the source code public too. Prefer private source? Create a second public repo for releases only, set repo variable `RELEASE_REPO` to it, add a token secret `RELEASES_TOKEN` with write access to it, and change `UpdateConfig.REPO` in the app.)

## Every release
1. Edit `RELEASE_NOTES.md` (shown inside the app).
2. `git add . && git commit -m "..." && git push`
3. `git tag v0.2.1 && git push origin v0.2.1`  (format must be vX.Y.Z; the number must be higher than the last one)
4. The Release workflow builds, signs, attaches `Calculator-v0.2.1.apk` and its `.sha256`.
5. On the phone: Settings → App updates → Check → Download → Install.

## First install of a signed build
The currently installed app was signed with a different (random) key, so Android will refuse to update it.
Uninstall it once (its history is lost) and install the first signed release. After that updates work in place.

## Security notes
- The app never contains a token or password.
- It checks GitHub only when you tap, accepts only files from its own repository's releases, verifies SHA-256 and package name, and Android verifies the signature.
