# GitHub Releases

## Verify an APK

Download the APK and its `.apk.sha256` file from the same [release](https://github.com/genskyff/anyhato/releases). Run these commands in the download directory, substituting your version for `1.0.0`.

```shell
sha256sum -c AnyHato-1.0.0.apk.sha256
apksigner verify --verbose --print-certs AnyHato-1.0.0.apk
```

On Windows, you can also run `Get-FileHash -Algorithm SHA256 .\AnyHato-1.0.0.apk` in PowerShell and compare the result with the checksum file.

The checksum verifies file integrity. To verify the publisher, compare the signing certificate’s SHA-256 fingerprint with a trusted copy obtained independently. Updates must use the same signing key. If Android reports a signature conflict, check where the installed app came from before uninstalling it. Uninstalling erases local data.

## Publish a release

1. Set `anyhato.version` in `gradle.properties` to a stable version such as `1.0.0`. Use `MAJOR.MINOR.PATCH` with no prefix. Each component is a decimal integer from 0 to 999 without leading zeros. The version must be greater than `0.0.0` and all previous releases.
2. Test upgrades, forwarding routes, history, and permissions on an isolated device. Use the R8-optimized release build for performance measurements.
3. Wait for the `main` push CI run to pass for the exact commit you intend to release. Tag that commit with the version and push the tag. **Pushing the tag starts publication.**
4. Check the [release workflow](../.github/workflows/release.yaml) and the resulting assets. For `1.0.0`, expect `AnyHato-1.0.0.apk`, `AnyHato-1.0.0.apk.sha256`, and GitHub’s source archives for the same tag.

The build calculates `versionCode = MAJOR × 1000000 + MINOR × 1000 + PATCH`. The workflow checks the version, tag, and commit, then builds one universal APK. A separate job signs it and verifies the certificate. The publish job rechecks the tag and checksum. Distribute only the verified release APK.

### Check reproducibility

Use two clean Git checkouts of the same commit with identical JBR, SDK, and Gradle versions. In each checkout, run `sh ./gradlew --no-build-cache :app:assembleRelease`. Compare the SHA-256 digests of `app/build/outputs/apk/release/app-release-unsigned.apk`. The Android Gradle plugin embeds Git revision metadata that a downloaded source archive lacks.

## Set up signing

Maintainers should use a separate key and password for each project. The alias is always `release`. Skip key generation if the project already has a signing key. These commands use Nushell on Windows and prompt for the password interactively.

```nu
let keytool = 'C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe'
let signing_dir = ($env.USERPROFILE | path join '.android' 'signing')
let ks = ($signing_dir | path join 'anyhato-release.p12')
mkdir $signing_dir
if ($ks | path exists) { error make {msg: 'The keystore already exists'} }
^$keytool -genkeypair -keystore $ks -storetype PKCS12 -alias release -keyalg RSA -keysize 4096 -sigalg SHA256withRSA -validity 18263 -dname 'CN=AnyHato,O=Binwalker'
^$keytool -list -v -keystore $ks -alias release
```

Use the same strong, random password for this project’s PKCS12 keystore and key entry. Keep an encrypted offline backup of the keystore and save the password separately in a password manager. Run `keytool -list -v` on a backup copy to check the alias, `PrivateKeyEntry` type, and certificate fingerprint.

GitHub Secrets cannot be read back after submission. Keep private keys, passwords, and Base64-encoded keystores out of the repository, logs, and command-line arguments.

### GitHub environment

Create a `release` environment under **Settings → Environments**. Restrict deployments to selected tags. The two tag filters use different syntax.

| Location | Pattern |
| --- | --- |
| [Environment deployment rule](https://docs.github.com/en/rest/deployments/branch-policies) for tags | `[0-9]*.[0-9]*.[0-9]*` |
| [Workflow trigger](https://docs.github.com/en/actions/reference/workflows-and-actions/workflow-syntax#filter-pattern-cheat-sheet) under `on.push.tags` | `[0-9]+.[0-9]+.[0-9]+` |

Use repository rulesets to restrict who can create release tags and prevent tag updates and deletions. Protect `main` and review changes to workflows.

| Type | Name | Value |
| --- | --- | --- |
| Secret | `ANDROID_KEYSTORE_BASE64` | Entire PKCS12 file encoded as Base64 |
| Secret | `ANDROID_KEYSTORE_PASSWORD` | Signing password for this project |
| Variable | `ANDROID_CERT_SHA256` | SHA-256 fingerprint of the trusted local signing certificate, formatted as 64 hexadecimal characters without spaces or colons |

Use the certificate fingerprint printed by `keytool`. The keystore and APK have their own, different hashes. Only the signing step receives the two secrets. Its job runs without a source checkout or Gradle. Only the publish job has repository write access.

[Android app signing](https://developer.android.com/studio/publish/app-signing) · [apksigner](https://developer.android.com/studio/command-line/apksigner) · [GitHub environments](https://docs.github.com/en/actions/how-tos/deploy/configure-and-manage-deployments/manage-environments)
