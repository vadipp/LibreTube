# Backend account

Open Account settings and choose **Domain, username and password**. Enter the
backend base domain, for example `video.example.com`, and save. HTTPS is required.
The app resolves the Piped API at `/_piped/api/` and the authentication portal at
`/authelia/` on that domain. No service paths or separate instance selection are
needed. The same form is available during initial setup.

Saving signs into Authelia and Piped with the same credentials. Both accounts
must already exist with matching credentials; background login supports
one-factor policies. A failed save keeps the previous configuration. Open the
form again to edit any one field; the other fields are prefilled from encrypted
credential storage. Passwords are excluded from Android view-state backups.

Credentials and cookies remain encrypted with Android Keystore in the app’s
no-backup directory. Expired sessions renew automatically, with a single retry;
a rejected renewal stops repeated attempts until settings are saved or the app
restarts. Cookie scope and TLS validation remain enforced.

This fork always uses Piped for browsing, account synchronization, playback and
downloads. Direct YouTube extraction/media and LibreTube sync-server selection
are disabled, including when restoring older settings. Offline downloads remain
available without configuring a server. Android 7.1/API 25 is supported.

## Saved video quality

The player keeps a **Downloaded** button for saved videos, including offline
playback. It opens saved quality details and **Delete from downloads** or
**Delete and download again**. Both actions ask for confirmation. Replacement
removes the old copy, pauses its playback, and opens the internal quality chooser;
an internet connection is needed to fetch formats and download again. Only one
quality is retained per video. Cancelling the confirmation keeps the current copy;
cancelling the chooser after deletion leaves the video without a saved copy.

CI covers domain validation, editable settings, encrypted-session credential
reuse/failed-edit rollback, deletion and replacement, existing download behavior,
strict API lint, and API 25 startup/instrumentation before release publication.
Physical-device authentication, playback and offline decoding still need device
verification.

## Fork builds and updates

Trusted branch builds publish a GitHub prerelease with a directly downloadable
APK and SHA-256 checksum. Actions artifacts remain ZIP downloads; use the release
asset to avoid extraction. The APK filename includes the app version, CI build
number, branch and commit. CI also embeds its build number in the Android version
name and a monotonically increasing version code. PR builds are test builds and
are not published as releases.

Configure these repository Actions secrets before publishing:

- `ANDROID_SIGNING_KEY`: base64-encoded private Java/PKCS12 signing keystore.
- `ANDROID_KEY_ALIAS`: the key alias in that keystore.
- `ANDROID_KEYSTORE_PASSWORD`: the keystore password.
- `ANDROID_KEY_PASSWORD`: the private key password.

All published branch builds use this same key. Publishing fails if a secret is
missing or signature verification fails. Keep a private backup of the keystore;
replacing it prevents Android from accepting updates to existing installations.
The debug package remains `com.github.libretube.debug`. Older builds signed with a
temporary runner key require a one-time uninstall before switching to this key;
export any wanted app data first. Later builds can update in place and retain
configuration. The signing secrets are not used for PRs and are never uploaded
as artifacts. The signing script removes its temporary keystore on exit.

Master builds include two signed APKs: `debug` is debuggable and installs as
`com.github.libretube.debug`; `release` uses code/resource shrinking and installs
as `com.github.libretube`. Both include the same functionality and CI version,
and both use the saved signing key. They can coexist; their app data is separate.
The release APK cannot update an official upstream install signed by another key.
Feature branches publish debug APKs only.

## Android 7.1 compatibility

The fork restores guards around Oreo-only picture-in-picture, HDR and
cache-quota APIs. Android 7 uses Coil's default disk-cache sizing and has PiP
disabled. Core-library desugaring remains enabled for time/NIO APIs used by
playback and downloads. Only API 25 resources additionally trust the bundled,
unmodified ISRG Root X1 certificate from Let's Encrypt; API 26+ keeps its existing
trust configuration. TLS chain and hostname verification remain enabled.

CI runs strict NewApi/InlinedApi lint, tests, assembly and signing, then installs
and opens the APK twice on a GitHub-hosted API 25 x86 emulator before publishing.
That startup check does not certify target-device media decoding, authentication, background
playback or offline downloads. Verify those on the target device.
