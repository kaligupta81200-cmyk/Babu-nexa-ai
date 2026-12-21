# BABU NEXA AI release signing

The repository is configured to create a signed release APK only when all four GitHub Actions repository secrets are present. Never commit a keystore or paste signing values into source code or chat.

## Add the signing secrets

In Chrome, open the repository and go to **Settings → Secrets and variables → Actions → New repository secret**. Create these four secrets exactly:

- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

Use the matching values from the private signing-secrets file supplied separately. Do not share that file or the values publicly.

## Build

After saving all four secrets, open **Actions → Build BABU NEXA AI APK → Run workflow** (or push a new commit). The workflow will build the debug APK and, when signing secrets are configured, also build and upload `BABU-NEXA-AI-release-apk`.

## Keep the signing key safe

Keep the original `.jks` keystore and its passwords backed up in a secure place. Losing the keystore means a future release cannot update the already-installed signed app with the same signing identity. Do not regenerate it after distributing the first signed release.
