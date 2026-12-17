---
title: 'Fix alpha 29 unlock-storage failure'
type: bugfix
ticket: ''
created: '2026-12-12'
status: draft
baseline_revision: 'e1ccc12ddbd2c4790766d37a5f3af75c65de575e'
route: full
route_source: auto
risk: high
review: ''
review_source: ''
lenses_ran: []
review_loop_iteration: 0
context:
  - docs/project_spec.md
  - README.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problem:** On alpha release 29, startup reports that secure storage could not be unlocked, with a `null` error message. The failure blocks access to the app's encrypted data, and the message alone does not identify the failing Android Keystore operation.

**Approach:** Pin down the install state, Android environment, and actual exception before changing key handling. Apply the smallest safe correction to authentication or key retrieval, preserving existing encrypted data and making any unrecoverable error actionable.

**Success signal:** Affected users can authenticate and reach the app after installation or update; an unrecoverable failure identifies its cause without suggesting data-destructive recovery.

## Boundaries & Constraints

**Always:** Preserve the existing Keystore key and encrypted user data; do not silently reset keys, regenerate a passphrase over existing data, or suppress the underlying exception.

**Never:** Weaken the authentication requirement or broaden backup/sync behavior as a workaround.

</frozen-after-approval>

## Code Map

- `app/src/main/java/com/impactflowlabs/cardkeeper/AuthActivity.kt` -- Launcher and authentication flow. After biometric/device authentication (and possibly the Android 13+ notification-permission callback), `proceedToMain()` calls `KeyManager.getOrCreatePassphrase()`. Its catch displays only `e.message`, which explains the reported `null`; it also prints the stack trace.
- `app/src/main/java/com/impactflowlabs/cardkeeper/util/KeyManager.kt` -- Reads the encrypted passphrase and IV from `secure_prefs`, then decrypts with an auth-required Android Keystore AES-GCM key; on first setup it generates a passphrase and encrypts it with that key. Do not clear preferences or replace the key as generic recovery.
- `app/src/main/AndroidManifest.xml` -- `AuthActivity` is the exported launcher activity; the failure happens before `MainActivity` starts.
- `app/build.gradle.kts` -- alpha release 29 is `versionCode 29`; current package sources match the alpha.29 tag for the auth/key-manager files.
- `docs/project_spec.md` and `README.md` -- Require device authentication and hardware-backed encryption; use these as security boundaries.

## Tasks & Acceptance

**Execution:**
- [ ] `app/src/main/java/com/impactflowlabs/cardkeeper/AuthActivity.kt` and `app/src/main/java/com/impactflowlabs/cardkeeper/util/KeyManager.kt` -- Correct the confirmed failure mode with the existing Android authentication and Keystore APIs; preserve existing key/data and expose a useful error if recovery is not safe.
- [ ] Relevant app test source -- Add focused coverage for the confirmed failure/recovery case without requiring real user data.
- [ ] `app/src/main/AndroidManifest.xml` and `app/build.gradle.kts` -- Inspect existing startup/version configuration only; change only if the reproduced cause requires it.

**Acceptance Criteria:**
- When a user completes the supported device authentication after installation, the app shall open its secure storage and continue to `MainActivity`.
- When an existing Keystore key or encrypted passphrase cannot be used, the app shall not silently replace it or destroy encrypted data.
- When unlock fails, the user-facing/logged error shall identify the underlying failure rather than displaying only `null`.

## Open Questions

1. **What installation path reproduces the error, and what device is affected?** Choose clean install, update over an earlier alpha, both, or unsure; provide Android version and device model if available. A clean install points toward initial key provisioning, while an update may involve retrieving an existing key.
2. **Can you provide the Logcat stack trace from the failed attempt?** The stack trace printed by `AuthActivity` will identify the exception and the failing Keystore operation; redact any personal information. If unavailable, say so.

## Implementation Notes

## Plan Change Log

## Review Triage Log

## Verification

**Commands:**
- `.\gradlew.bat :app:testDebugUnitTest` -- expected: focused app tests pass.
- `.\gradlew.bat :app:assembleDebug` -- expected: debug app assembles.

**Manual checks:**
- On the affected install path and Android environment, authenticate and confirm secure storage opens; confirm an intentionally unrecoverable key error leaves existing encrypted data untouched and provides actionable diagnostics.
