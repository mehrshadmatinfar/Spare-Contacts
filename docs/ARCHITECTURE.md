# How Spare Contact works

## Privacy boundary

A new contact only goes to the app’s Room database, `spare_contacts.db`. The app has no ContactsProvider write permission, sync adapter, account service or default dialer role. Android’s backup option is disabled. The database relies on Android app-private storage. Only password-protected exports add file-level encryption.

Linking Phone requests READ_CONTACTS. The app groups Android data rows by contact ID and represents them in memory using negative IDs to keep them distinct from Room records. Thumbnails are loaded on demand. The phone list is refreshed on resume and via a debounced ContentObserver. Background updates use a WorkManager content trigger while reminders or widgets are active, plus the normal widget refresh. Android can defer these jobs. Disconnecting clears the view. To revoke the system permission, use Android settings.

Room schema 4 adds a company flag, defaulting to false. Directory saves set the flag and check duplicates only in the selected company category. A contact can change books through the editor. Full JSON and encrypted backups preserve the flag. Older backups default to Spare.

Room schema 3 adds nickname and job with empty defaults. Schema 2 entries survive intact. Older imports did not track source IDs, so they are never removed or relabeled automatically.

A system dialer, SMS composer, social app, browser, file provider or share recipient can retain information you send to it. The number can appear in system call or SMS history. Launchers display widget names and photos. Notifications use private lock-screen visibility, subject to device settings.

## Source map

| File | Responsibility |
| --- | --- |
| MainActivity.kt | Activity, lifecycle, ViewModel, navigation, Material 3 palettes, search and filters |
| data/Contact.kt | Room entity, DAO and non-destructive migrations for email, nickname, job and company membership |
| ContactScreens.kt | Profile, editor, calendar selection, contact sharing and birthdays |
| AndroidIO.kt | Android contact queries, private photos, external intents and share URIs |
| Birthdays.kt | Date validation and conversion, annual recurrence and sorting |
| Reminders.kt | Responsive RemoteViews, WorkManager, notification channels and tap targets |
| Settings.kt and Imports.kt | Preferences, backups, connection log, import preview and duplicate selection |
| AccountDirectory.kt | Search Android directory providers and enforce their export policy |
| ContactMerge.kt | Duplicate filtering, source selection and category matching |
| PhoneDirectory.kt | Optional phone link, change observation and thumbnail invalidation |
| Accounts.kt | Account settings, sign-in routes, icons and profile management |
| CompanyAccount.kt | Encrypted account profiles, legacy aliases and in-memory sessions |
| MailPage.kt | Contact sources, directory results, category saves and redacted diagnostics |
| Exchange.kt | OWA address handling, EWS directory lookup and paged personal contacts |
| Mailbox.kt | Exchange ActiveSync contact commands and bounded WBXML parsing |
| Providers.kt | Microsoft Graph and HTTPS CardDAV clients |
| Transfer.kt | Versioned JSON, authenticated backup, basic vCard import and export |

## Birthdays

The traditional year animal uses a 12-year cycle with 1399 as the year of the rat. Month signs follow the twelve Jalali months from Aries through Pisces. A complete Gregorian birthday is converted to Jalali before lookup.

Store the entered calendar, month and day, with an optional year. Convert a complete birth **date** once to establish the month and day in the other calendar. For each calendar, find the first anniversary on or after the local civil date. Compare local dates without midnight timestamps or fixed 365-day offsets. In shorter years February 29 falls on February 28, and Esfand 30 falls on Esfand 29. The original remains intact. Without a year, both views follow the entered calendar because the other anniversary cannot be determined uniquely.

For example, 1 Farvardin 1403 was March 20, 2024. In 2025 the Gregorian anniversary is March 20 and the Jalali anniversary is March 21. Widgets for each calendar may therefore show different orders. The reminder setting selects one calendar to prevent double alerts.

The date engine uses a bounded civil leap schedule anchored to Nowruz 1403. It was checked against the [leap-year data](https://github.com/persian-calendar/calendar/blob/main/src/test/resources/leaps.txt) in the [calendar module used by Persian Calendar](https://github.com/persian-calendar/persian-calendar/blob/main/.gitmodules). No GPL application source is bundled. This implementation is designed for modern birthdays, not ancient dates or astronomical predictions.

Each calendar registers three providers. The 1 × 1 and 2 × 1 widgets use compact tiles. The original 4 × 1 providers now use four vertically stacked contact rows with an optional second group of four when resized. Android launchers supply the actual dimensions. On supported launchers the default request is four cells wide by one high. The daily reminder worker checks approximately hourly after 08:00, using the device time zone. A per-day set of local record IDs suppresses repeated alerts. Android can delay background work.

## Import providers

### Microsoft personal accounts, Outlook and Exchange Online

1. Register a public client in [Microsoft Entra](https://entra.microsoft.com/). Select the account types you support. To use both organizational and personal accounts, choose the multitenant option that includes personal Microsoft accounts.
2. Under Authentication, allow public client flows. Under API permissions, grant delegated Microsoft Graph **Contacts.Read** for contact import or **User.ReadBasic.All** for organization search and listing. Each action requests its own permission. A tenant may require administrator consent or disallow the device code flow.
3. Open Settings → Accounts → Add account → Microsoft Graph and select Personal, Search or Organization. Enter an account name and the Application (client) ID. Never enter a client secret.
4. Use the displayed code only on Microsoft’s verification page. Check the app name and permission, approve, then return to the app. Review contacts before importing.

The app stores the public application ID locally. It holds the access token in memory for the selected operation. It reads the personal contacts folder through [Microsoft Graph](https://learn.microsoft.com/graph/api/user-list-contacts). It checks the origin of pagination links and disables automatic redirects. Organization access uses the [users endpoint](https://learn.microsoft.com/graph/api/user-list-users) with basic fields only. Search takes the first 100 matches. Full downloads follow pagination with a 100-page limit. No flow requests a refresh token or access to mail. See [device authorization](https://learn.microsoft.com/entra/identity-platform/v2-oauth2-device-code).

### Saved connections

Settings owns sign-in. A successful directory check, address book read or Microsoft sign-in creates the profile. Each new profile has a UUID and an Android Keystore AES-256 key. The original Active, Ews and Dav aliases from 1.0.3 remain readable. A record holds its server, identity, protocol, operation, display name and icon or square JPEG. AES-GCM uses a fresh provider-generated 12-byte IV. Private preferences hold the encrypted record. There is no plaintext fallback.

Directory shows usable profiles and the offline company list. Changing a server or login requires entering fresh credentials in Settings. Removing the account deletes the local record and key. Microsoft access tokens remain in memory until removed or the process ends. A Graph HTTP 401 clears the session. Anyone using the unlocked app can use stored logins.

### Android account directory

The app requests READ_CONTACTS on demand. It queries the [system directory list](https://developer.android.com/reference/android/provider/ContactsContract.Directory) and excludes local directories. The user selects a provider and initiates a search. Queries go through Android ContactsProvider. Saving is allowed only for a provider advertising EXPORT_SUPPORT_ANY_ACCOUNT. Other results and name-only lookups are view-only. A company-managed profile may restrict access.

### Exchange work servers

The app discards OWA query strings and fragments. It displays the proposed HTTPS EWS endpoint before sending a request. It supports Basic authentication over verified TLS, disables HTTP redirects, and does not submit or scrape browser forms. Confirm deployment policy with your administrator. An OWA sign-in, IMAP login and EWS access are independent.

* Directory uses [ResolveNames](https://learn.microsoft.com/en-us/exchange/client-developer/web-service-reference/resolvenames-operation) scoped to ActiveDirectory. Multiple matches are expected and returned for review. This is a user-initiated lookup with up to 100 results. Phone availability depends on directory fields and permissions.
* EWS reads the default Contacts folder with FindItem and GetItem in pages of 100. The XML reader rejects document type and entity declarations.
* ActiveSync uses a randomly generated installation identifier and an explicit protocol version. It uses [GAL Search](https://learn.microsoft.com/en-us/openspecs/exchange_server_protocols/ms-ascmd/85214546-10c6-4b9c-8abb-bbf65a385dfa) or FolderSync followed by a read-only Sync for the default contact folder. The client accepts an [empty Sync response](https://learn.microsoft.com/en-us/openspecs/exchange_server_protocols/ms-ascmd/01073183-be2b-494d-882f-91515eb8b235) only after obtaining a sync key and receiving HTTP 200 with a compatible or absent content type. It keeps earlier pages. Unexpected responses report only safe metadata. The client issues no server edits. It stops on provisioning requirements. Server policy can prevent access even if a different client works.
* HTTP response reads are capped at 16 MiB per request. Contact imports target up to 10,000 contacts. A server may impose smaller limits. CardDAV, Exchange and ActiveSync do not follow redirects with credentials.

### Google Contacts and other providers

Open Google Contacts in the browser and export the desired entries as vCard. Choose **Open file** in the app. This path uses the browser’s own login. It does not implement native Google OAuth or background synchronization. For other providers use a vCard export or CardDAV. POP and IMAP are mail protocols and do not provide a common contact directory.

CardDAV requires the final HTTPS address book collection URL, a username and an app password accepted by the server. The client makes a read-only addressbook-query REPORT. It does not discover collections or follow redirects with credentials. Use only a server you trust. Servers requiring OAuth-only CardDAV may require file export instead.

The log keeps up to 30 recent connection results with time, provider and a predefined diagnostic. It excludes server addresses, tokens, passwords, contact fields and raw responses. Logs can be copied to the clipboard or shared explicitly.

## File formats

* Full JSON version 1 includes all supported contact fields and JPEG thumbnails. Local row IDs are reassigned on import. Plain JSON never carries app account records. Device preferences and logs are excluded.
* Only encrypted backups can contain the optional accounts array, limited to 100 profiles. Include saved passwords only by explicit choice. The importer ignores account fields in plain files. It checks the service address, assigns fresh local identifiers, skips existing profiles and uses new device keys. Graph tokens and Android directory bindings are never restored. Each account is saved separately before contact insertion. A retry skips successfully restored accounts.
* An encrypted .spare file stores the seven-byte SPARE01 header, a random 16-byte salt, a random 12-byte nonce, then AES-256-GCM ciphertext and a 128-bit authentication tag. The header is authenticated. PBKDF2-HMAC-SHA256 uses 600,000 iterations. Use a strong unique passphrase. The app cannot reset it.
* CSV import supports English column names from common Google and Outlook exports, UTF-8, comma or semicolon delimiters and quoted fields. Birthdays may use ISO dates or US month/day/year format. Review dates when exporting from other locales.
* vCard 3.0 exports standard name, nickname, job title, phone, email, category and Gregorian birthday fields with optional custom social and Jalali fields. Notes and pictures are omitted. The reader supports common UTF-8 cards and folded lines. Legacy quoted-printable encodings, vendor fields and embedded photos may be lost. Use JSON or encrypted backups for a faithful round trip.
* File reads and backup writes are bounded to 16 MiB. An import adds selected copies in one transaction. Existing rows are never overwritten. Matching names, normalized phone lists and email identify likely duplicates, which are unchecked by default. Review similar records before importing.

## Device verification

Use a test phone or emulator with a disposable profile. Add a private contact and verify it is absent from the phone address book. Check cancellation of phone permission, file dialogs and external actions. Try each calendar at 1 × 1, 2 × 1, 4 × 1 and 4 × 2. Change a phone contact photo, then disconnect and verify that private entries are unchanged. Check reminders with and without notification permission and after a timezone change. Verify live provider login with test accounts before distribution. Keep a backup before changing signing certificates.
