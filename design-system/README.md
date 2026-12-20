# Pangu Design System

This folder is the brand and UI source of truth for Android, PWA and desktop web.

## Brand
- Product name: Pangu
- Tamil wordmark: பங்கு
- Master artwork: `app/src/main/res/drawable/img_pangu_tamil_logo_1797183135101.jpg`
- Primary brand colours: deep teal `#073E3C`, teal `#0B4A46`, gold `#E9A817`, ivory `#FFF5D8`.
- Do not create a competing logo or replace the Tamil wordmark with an unrelated letter/icon.

## Platform mapping
- Android Compose: `app/src/main/java/com/example/ui/theme/Color.kt`, `Theme.kt`, `Type.kt`.
- PWA and desktop web: `web/src/design-tokens.css` and `web/src/styles.css`.
- Browser install artwork: `web/public/pangu-icon.svg` and `web/public/manifest.webmanifest`.
- Canonical machine-readable values: `pangu.tokens.json`.

## Rules
1. Keep the same logo, brand colours, typography roles, spacing scale, corner radii, icon family and interaction principles on all platforms.
2. Light and dark surfaces may adapt to platform and user preference, but brand colours and semantic meanings must not change.
3. Use gold for brand emphasis and primary actions; reserve green for positive/credit states, coral for negative/deficit states, amber for warnings, and indigo for informational/neutral states.
4. Use translucent glass only where text contrast remains accessible. Provide opaque fallbacks when blur is unavailable.
5. Use the same content hierarchy and navigation names. Reflow layouts for phone, tablet and desktop rather than inventing different identities.
6. Respect reduced-motion settings. Keep standard transitions subtle and avoid motion that blocks task completion.
7. Every UI or brand change must update the canonical tokens and the affected Android, PWA and web implementations in the same change set. Run Android and web checks before considering it complete.
8. Never change Android production behaviour, Firebase data/rules, release version or publish an APK without the user's explicit approval.

## Update workflow
- Edit `pangu.tokens.json` first when a design token changes.
- Run `node design-system/sync-tokens.mjs` from the repository root to regenerate web CSS, Android Compose constants and Android XML colours.
- Run `node design-system/sync-tokens.mjs --check` to verify generated files are synchronized; both platform CI workflows validate this.
- Update Android Compose theme resources and web CSS from the same values.
- Update the browser logo/manifest when brand artwork changes.
- Verify Android build and PWA build; manually compare phone, tablet and desktop layouts.
- Keep platform-specific implementation details documented here.
