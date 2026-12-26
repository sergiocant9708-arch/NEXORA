# Permanent Android release signing

NEXORA must keep the same Android application ID and signing certificate for every update that is expected to install over an existing installation.

- Application ID: `com.nexora.wallpaper`
- This milestone: versionCode `3`, versionName `0.3.0`
- Never commit a keystore or passwords to Git.
- Back up the keystore securely in at least two private locations. Losing it prevents signing compatible updates.

## One-time setup

The debug APK currently installed on the test phone was signed with GitHub Actions' ephemeral runner debug key. That key is not retained, so the first permanent-key release cannot update that debug installation. Uninstall the current debug build once, then install the first signed release. After that, every release signed with this same key can update the installed app without uninstalling.

Generate a permanent keystore on a trusted computer with JDK 17 or newer:

```bash
keytool -genkeypair -v -keystore nexora-release.jks -alias nexora -keyalg RSA -keysize 4096 -validity 10000
```

Choose strong passwords and keep them private. Do not upload the keystore to the repository.

Convert the keystore to Base64:
- macOS/Linux: `base64 -w 0 nexora-release.jks`
- Windows PowerShell: `[Convert]::ToBase64String([IO.File]::ReadAllBytes("nexora-release.jks"))`

In GitHub repository Settings > Secrets and variables > Actions, create these repository secrets:
- `NEXORA_KEYSTORE_BASE64`: complete Base64 output
- `NEXORA_KEYSTORE_PASSWORD`: keystore password
- `NEXORA_KEY_ALIAS`: `nexora` (or the alias chosen)
- `NEXORA_KEY_PASSWORD`: key password

The workflow builds a signed `nexora-release-apk` only when all four secrets exist. Otherwise, it still runs tests, lint and the debug build. Never share the passwords or Base64 keystore in chat.

## Update rules

For every future release:
1. Keep `applicationId` unchanged.
2. Keep and protect the same keystore and alias.
3. Increase `versionCode`; never reuse or decrease it.
4. Preserve user data and wallpaper selections during migrations.
5. Install the signed release APK over the prior signed release to verify the upgrade path.
