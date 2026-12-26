# Spare Contacts — architecture and roadmap

## Non-negotiable privacy boundary
All user-created contacts are saved in the app-private Room database. Never publish them to Android ContactsProvider, expose a SyncAdapter or request default dialer/contacts role. Imported contacts are copied into local records only after the user selects them.

## Implemented in this starter
- Kotlin, Jetpack Compose Material 3 baseline and Room database
- Contact name, phone and category creation, search, list, click-to-dial, click-to-SMS
- Contact schema reserves notes, Instagram, Telegram, birthday calendar, birth date, photo, favorites
- No WRITE_CONTACTS or CALL_PHONE permission requested

## Next implementation milestones
1. Contact details, editing/deleting, photo picker, notes and categories.
2. Birthday engine with exact original Jalali/Gregorian calendar stored on each record; recurring birthdays must be calculated in the birth calendar for the current year, then converted to civil date. Do not simply add 365 days or change calendars by month/day. Define Feb 29 and Esfand 30 leap policies. Respect user timezone and DST.
3. Home widgets: independent Jalali/Gregorian widgets with responsive launcher sizing and a carefully measured 4x1 layout containing four avatar/name entries. Show next four relevant birthdays; handle absence of profile photos.
4. Birthday reminders: WorkManager reconciliation and notifications (POST_NOTIFICATIONS on Android 13+), bitmap avatar where available, reboot/timezone changes and notification channels.
5. Import system contacts using READ_CONTACTS with separate explicit user interaction. Read CommonDataKinds.Event.TYPE_BIRTHDAY. Keep entries isolated.
6. Google People API (contacts.readonly) and Microsoft Graph delegated Contacts.Read through independent OAuth browser login, not Android AccountManager; Exchange Online via Graph, other CardDAV servers via explicit protocol configuration. Provider-specific permission/scope restrictions apply.
7. Diagnostics: connection test, redacted error class and HTTP status, recoverability guidance, time, correlation ID; export log only after consent. Never log passwords, bearer tokens, full phone numbers, or address books.
8. Backup/restore with Android Storage Access Framework: full versioned JSON (including photo bytes and categories), VCF (interoperability with lossy extensions), encrypted backup using user-provided passphrase and authenticated encryption. Resolve duplicates and display import preview. Restore only into private database.
9. Share contact via ACTION_SEND, VCF or JSON using content URI FileProvider; never expose private database directly.
10. WhatsApp/Telegram/Instagram deep links through official URL patterns with fallback web URLs; usernames provide more reliable routing than phone numbers, and not every number is discoverable.
11. App-level settings for Persian/English, RTL, material dynamic colors and daylight-safe date handling.

## Suggested contact schema
Primary ID, name, phone(s) in international format, category IDs, notes, photo URI, instagram username, telegram username, optional birthday {year?,month,day,sourceCalendar}, favorite, import provenance, createdAt, updatedAt.

## Calendar provenance and licensing
Reference https://github.com/persian-calendar/persian-calendar for behavior, localization and edge-case tests. That Android app is GPL-3.0. Its separate calendar conversion module at https://github.com/persian-calendar/calendar is GPLv2-or-later. Current Spare Contacts LICENSE is MIT; do not copy or link GPL implementation without examining distribution license implications. Implement independently or choose a compatible library. Write reference-date tests for Nowruz, leaps, month-end boundaries and date conversions.

## OAuth provider limitations
No universal 'any email' contacts API exists. For Gmail use Google People API, not Gmail email-reading scopes. For Outlook and supported Microsoft 365/Exchange Online use Microsoft Graph delegated Contacts.Read. On-prem Exchange may need EWS or another supported integration subject to server policy. Generic IMAP retrieves email messages, not necessarily the contacts address book; use CardDAV where available. OAuth consent may require organizational admin approval.

## Build
Open in recent Android Studio with JDK 17; install Android SDK 35. This repo starter intentionally does not include Gradle wrapper binaries: use Android Studio's Gradle configuration or generate a wrapper with a compatible Gradle 8.x install before command-line builds. Android build has not been executed in this environment.
