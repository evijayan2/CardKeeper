# Google Play Store Release Checklist

> For step-by-step instructions on executing automated and manual releases, see [RELEASING.md](RELEASING.md).

## GitHub Actions upload setup

- [ ] Upload the first app bundle manually in Play Console so the app is initialized for API uploads
- [ ] Enable the Google Play Android Developer API and grant a service account release access in Play Console
- [ ] Add the service account JSON as the GitHub Actions secret `PLAY_STORE_SERVICE_ACCOUNT_JSON`
- [ ] Confirm internal testers and their tester list are configured in Play Console
- [ ] Push a `v*` tag to build, sign, and upload the bundle to the Internal testing track

## Version and build

- [ ] Set the intended `versionName` before tagging a release (currently `2.0.1-beta`)
- [ ] Increase `versionCode` for every Play upload
- [ ] Verify the uploaded bundle appears in Play Console Internal testing
- [ ] Test an uploaded bundle through Play Console Internal testing
- [ ] Verify Play App Signing is enabled and securely store recovery information
- [ ] Complete at least one real-device test pass before promotion

## Required store configuration

- [ ] Privacy policy URL: `https://www.impactflowlabs.com/kards/privacy-policy`
- [ ] Terms URL: `https://www.impactflowlabs.com/kards/terms`
- [ ] Third-party notices URL: `https://www.impactflowlabs.com/kards/licenses`
- [ ] Support email: `hello@impactflowlabs.com`
- [ ] Developer identity and organization information
- [ ] App name, short description, full description, and category
- [ ] 512x512 icon
- [ ] 1024x500 feature graphic
- [ ] At least two quality phone screenshots
- [ ] Content rating questionnaire
- [ ] Target age declaration
- [ ] Ads declaration: select "No"
- [ ] Camera and notification permission declarations
- [ ] Data safety questionnaire
- [ ] Permission access reasons and reviewer instructions

## Data safety

Manually verify declarations against the actual installed app and SDK dependencies:

- [ ] Confirm sensitive fields are not uploaded
- [ ] Declare camera and photo collection accurately
- [ ] Declare app-local data and encrypted backup export behavior
- [ ] Declare network asset requests and network providers
- [ ] Confirm no analytics or advertising SDKs
- [ ] Describe data retention and deletion behavior
- [ ] Explain that Android system backup is disabled

## Policy and legal review

- [ ] Replace the draft terms/privacy policy with counsel-reviewed copies if needed
- [ ] Search and clear the "Kards" name and logo for trademark conflicts
- [ ] Verify rights to all icons, including card-network artwork
- [ ] Provide third-party license texts and source notices
- [ ] Verify the UIDAI and Aadhaar references comply with applicable government use rules
- [ ] Verify all branding and screenshots contain only owned or licensed assets

## Release quality

- [ ] Run unit tests
- [ ] Run Android lint
- [ ] Test fresh install, authentication, backup restore, camera, notifications, and data deletion
- [ ] Test on API 26 and current API 36 devices
- [ ] Test denied and permanently denied camera/notification permissions
- [ ] Test release shrinkers by exercising the main flows
