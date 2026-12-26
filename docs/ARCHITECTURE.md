# How Spare Contacts works

## Privacy boundary

A new contact only goes to the app’s Room database, `spare_contacts.db`. The app has no ContactsProvider write permission, sync adapter, account service or default dialer role. Android’s backup option is disabled. The database relies on Android app-private storage. Only password-protected exports add file-level encryption.

The phone importer requests read access when you choose it. It groups phone, email and birthday rows by Android contact ID and previews copies. Permission can be revoked afterwards. Imported originals remain in their original address books and may still be visible to other apps.

A system dialer, SMS composer, social app, browser, file provider or share recipient can retain information you send to it. The number can appear in system call or SMS history. Launchers display widget names and photos. Notifications use private lock-screen visibility, subject to device settings.

## Source map

| File | Responsibility |
| --- | --- |
| MainActivity.kt | Activity, lifecycle, ViewModel, navigation, Material 3 palettes, search and filters |
| data/Contact.kt | Room entity, DAO and migration that adds email without dropping contacts |
| ContactScreens.kt | Profile, editor, calendar selection, contact sharing and birthdays |
| AndroidIO.kt | Read-only Android import, private photos, external intents and share URIs |
| Birthdays.kt | Date validation and conversion, annual recurrence and sorting |
| Reminders.kt | Responsive RemoteViews, WorkManager, notification channels and tap targets |
| Settings.kt and Imports.kt | Preferences, backups, connection log, import preview and duplicate selection |
| Providers.kt | Microsoft Graph and HTTPS CardDAV clients |
| Transfer.kt | Versioned JSON, authenticated backup, basic vCard import and export |

## Birthdays

Store the entered calendar, month and day, with an optional year. Convert a complete birth **date** once to establish the month and day in the other calendar. For each calendar, find the first anniversary on or after the local civil date. Compare local dates without midnight timestamps or fixed 365-day offsets. In shorter years February 29 falls on February 28, and Esfand 30 falls on Esfand 29. The original remains intact. Without a year, both views follow the entered calendar because the other anniversary cannot be determined uniquely.

For example, 1 Farvardin 1403 was March 20, 2024. In 2025 the Miladi anniversary is March 20 and the Jalali anniversary is March 21. The two widgets may therefore show different orders. The reminder setting selects one calendar to prevent double alerts.

The date engine uses a bounded civil leap schedule anchored to Nowruz 1403. It was checked against the [leap-year data](https://github.com/persian-calendar/calendar/blob/main/src/test/resources/leaps.txt) in the [calendar module used by Persian Calendar](https://github.com/persian-calendar/persian-calendar/blob/main/.gitmodules). No GPL application source is bundled. This implementation is designed for modern birthdays, not ancient dates or astronomical predictions.

The widget renders up to four columns and two rows. Android launchers supply the actual dimensions. On supported launchers the default request is four cells wide by one high. The daily reminder worker checks approximately hourly after 08:00, using the device time zone. A per-day set of local record IDs suppresses repeated alerts. Android can delay background work.

## Import providers

### Microsoft personal accounts, Outlook and Exchange Online

1. Register a public client in [Microsoft Entra](https://entra.microsoft.com/). Select the account types you support. To use both organizational and personal accounts, choose the multitenant option that includes personal Microsoft accounts.
2. Under Authentication, allow public client flows. Under API permissions, grant delegated Microsoft Graph **Contacts.Read**. A tenant may require administrator consent or disallow the device code flow.
3. In Spare Contacts, open Settings → Import or restore → Outlook. Enter the Application (client) ID. Never enter a client secret.
4. Use the displayed code only on Microsoft’s verification page. Check the app name and permission, approve, then return to the app. Review contacts before importing.

The app stores the public application ID locally. It holds the access token in memory while reading the default contacts folder through [Microsoft Graph](https://learn.microsoft.com/graph/api/user-list-contacts). It checks the origin of pagination links and disables automatic redirects. No refresh token, mailbox access or organization directory access is requested. The device authorization protocol is documented [here](https://learn.microsoft.com/entra/identity-platform/v2-oauth2-device-code). On-premises Exchange and custom folders require an export or a compatible CardDAV provider.

### Google Contacts and other providers

Open Google Contacts in the browser and export the desired entries as vCard. Choose **Open file** in the app. This path uses the browser’s own login. It does not implement native Google OAuth or background synchronization. For other providers use a vCard export or CardDAV. POP and IMAP are mail protocols and do not provide a common contact directory.

CardDAV requires the final HTTPS address book collection URL, a username and an app password accepted by the server. The client makes a read-only addressbook-query REPORT. It does not discover collections or follow redirects with credentials. Use only a server you trust. Servers requiring OAuth-only CardDAV may require file export instead.

The log keeps up to 30 recent connection results with time, provider and a predefined diagnostic. It excludes server addresses, tokens, passwords, contact fields and raw responses. Logs leave the device only when shared.

## File formats

* Full JSON version 1 includes all supported contact fields and JPEG thumbnails. Local row IDs are reassigned on import. Device preferences, account credentials, and logs are outside the backup.
* An encrypted .spare file stores the seven-byte SPARE01 header, a random 16-byte salt, a random 12-byte nonce, then AES-256-GCM ciphertext and a 128-bit authentication tag. The header is authenticated. PBKDF2-HMAC-SHA256 uses 600,000 iterations. Use a strong unique passphrase. The app cannot reset it.
* CSV import supports English column names from common Google and Outlook exports, UTF-8, comma or semicolon delimiters and quoted fields. Birthdays may use ISO dates or US month/day/year format. Review dates when exporting from other locales.
* vCard 3.0 exports standard name, phone, email, category and Gregorian birthday fields with optional custom social and Jalali fields. Notes and pictures are omitted. The reader supports common UTF-8 cards and folded lines. Legacy quoted-printable encodings, vendor fields and embedded photos may be lost. Use JSON or encrypted backups for a faithful round trip.
* File reads and backup writes are bounded to 16 MiB. An import adds selected copies in one transaction. Existing rows are never overwritten. Matching names, normalized phone lists and email identify likely duplicates, which are unchecked by default. Review similar records before importing.

## Device verification

Use a test phone or emulator with a disposable profile. Add a private contact and verify it is absent from the phone address book. Check cancellation of phone permission, file dialogs and external actions. Try both widgets at 2 × 1, 4 × 1 and 4 × 2. Check reminders with and without notification permission and after a timezone change. Verify live provider login with test accounts before distribution. Keep a backup before changing signing certificates.
