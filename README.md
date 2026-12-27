<div align="center">
  <img src="app/src/main/res/drawable-nodpi/spare_logo.webp" width="104" alt="Spare Contact logo">
  <h1>Spare Contact</h1>
  <p>A separate Android address book for the numbers you want to keep out of your phone’s contacts.</p>
  <p><strong>1.0.4</strong> · Android 8.0+ · Kotlin · Jetpack Compose · Material 3</p>
  <p><a href="#get-started">Get started</a> · <a href="#birthdays-and-widgets">Birthdays</a> · <a href="#directory">Directory</a> · <a href="#bring-your-contacts">Import</a> · <a href="#build-and-test">Build</a> · <a href="https://github.com/mehrshadmatinfar/Spare-Contacts/issues">Report a bug</a></p>
</div>

## About the project

Save a barber, a repair shop or a delivery driver, find their number later and call with one tap. Spare Contact keeps its own address book on your device. Saving a number here does not create an Android contact for Telegram, WhatsApp or other apps to discover.

You can use the local address book without signing in or granting contact access. The interface follows your system theme, with **Light** and **Dark** overrides in Settings.

| Tab | What you can do |
| --- | --- |
| Spare | Search private contacts and add numbers, nicknames and jobs |
| Phone | Link or disconnect your read-only Android address book |
| Birthdays | Compare upcoming Jalali and Gregorian anniversaries |
| Directory | Search work contacts, download supported address books and call directly or save in Company contacts |
| Settings | Manage accounts, backups, widgets, themes, reminders and connection logs |

## Updating to 1.0.4

The launcher name is **Spare Contact**. Version 1.0.4 uses English throughout the interface, including the birthday animal and zodiac labels. Set up connections in **Settings → Accounts**. Directory shows the accounts you can use and your offline company contacts.

For a matching 1.0.3 or 1.0.2 test installation, back up first and install the update over the existing app. The package and signing certificate must match. Previously remembered ActiveSync, EWS and CardDAV accounts are read using their original device keys. Contacts saved before 1.0.3 stay in Spare. Use **Edit → Address book → Company → Save** to move a contact.

If you use an earlier package, export a backup first, open **Settings → Import or restore → Open file** in the new app and verify the restored entries before removing the old installation. Link phone contacts again and choose which installation should send reminders.

## Get started

1. In **Spare**, tap **Add contact**, enter a name and add one or more phone numbers. Include the country code, such as +98, for messaging links.
2. Choose an existing category or type a new one. Add a nickname, job, photo, email, birthday, Instagram or Telegram username, favorite star and private notes as needed.
3. Search by name, nickname, job, number, username or category. Numbers can include spacing, parentheses, hyphens and Persian or Arabic digits. Tap the phone icon to open the dialer, or tap a row for the complete profile.
4. Use **Share** to send just a phone number, a vCard, or a full contact as JSON. JSON includes the photo and notes. vCard omits those two fields.

Opening an external app gives it the selected address or number. Calls and texts may appear in system history. Messaging links depend on the recipient’s account and privacy settings. Existing copies in your phone or online accounts remain visible wherever they were already saved.

## Phone contacts

Open **Phone → Link phone contacts** to grant read access. The Phone tab shows your Android contacts, including their photos, numbers, email addresses and birthdays. Change them in your phone’s Contacts app. Spare Contact refreshes the linked list on changes and when you return. **Disconnect** removes the linked view and excludes these birthdays from future reminders and widget updates.

**Numbers & birthdays** is the default Phone filter. Choose **All contacts** to include email-only and photo-only entries. Name-only placeholders are skipped. The phone list combines compatible records with the same name and matching phone, email or birthday when possible. It prefers a photo-bearing record. Phone records and existing private copies remain unchanged.

**Spare** holds your private entries. **Birthdays** combines Spare, Company and linked phone contacts. Backups include both local address books and exclude linked phone entries. If you imported phone contacts with 1.0.0, those copies remain private records. Review them before deleting any duplicates.

## Birthdays and widgets

Each profile and birthday row shows the traditional birth-year animal and month sign in English, such as **Year of the Snake 🐍 · Scorpio ♏**. Both use the original Jalali birth date. A yearless Jalali birthday still shows its month sign. Add a year for a Gregorian birthday to identify the equivalent Jalali date.

Birthdays are grouped by the month and year of their next occurrence in the selected calendar. When a birth year is known, each row shows the current age and the age at the next birthday. On the birthday, the app shows the age reached today.

Enter a birthday in **Jalali** or **Gregorian** (Gregorian) using YYYY-MM-DD. Switching calendars converts the full date in the editor. If the year is unknown, enter MM-DD. Both views then follow the original calendar.

The two calendars can place the same anniversary on different days. For someone born on **1 Farvardin 1403 / March 20, 2024**, the next anniversaries are March 20, 2025 in Gregorian and March 21, 2025 in Jalali. Open the profile to compare both dates. On a shorter year, the app observes February 29 on February 28 and Esfand 30 on Esfand 29.

* **Home screen** — Long-press an empty area, select Widgets and find Spare Contact. Add the Jalali widget, the Gregorian widget or both. Each sorts birthdays independently.
* **1 × 1 and 2 × 1** — See the next birthday or the next two birthdays. Tap a photo or name to open the profile.
* **4 × 1** — Four rows show a photo or fallback avatar, month/day, name, days remaining and the age the person will turn if the year is known. Today’s birthdays appear larger with a confetti background. Make it taller to see up to eight people. The available space depends on your launcher.
* **Widget appearance** — In **Settings → Home screen widgets**, switch the 4 × 1 layout from List to Portraits for four side-by-side photos. Choose Faces or Initials for missing pictures in all sizes.
* **Reminders** — Choose a calendar in Settings and enable birthday reminders. Android 13+ asks for notification permission. The app checks after 8 AM local time. Android may defer background work. Each alert uses the person’s photo or initials.

## Directory

### Connect an account

1. Open **Settings → Accounts → Add account** and choose an approved service. You can connect multiple accounts from the same provider.
2. Choose an account name and a built-in icon or use **Choose photo**. For Microsoft Graph, enter a distinct name and follow the [registration guide](docs/ARCHITECTURE.md#microsoft-personal-accounts-outlook-and-exchange-online).
3. For Exchange, choose **Directory** for coworkers or **Personal contacts** for the default address book. Enter the HTTPS server address, verify the displayed destination and sign in. ActiveSync defaults to 14.1. A directory sign-in checks access with your own work email or username.
4. Successful sign-in opens **Directory**. To change the name or picture, sign in again or remove a connection, select it in **Settings → Accounts**. Removing a login leaves saved company contacts untouched.

Basic-authentication profiles are encrypted with Android Keystore keys. Anyone with access to the unlocked app can use saved logins. Use this only if permitted by your organization. Microsoft Graph requires a new sign-in after the app process ends or its access token expires. An Android account directory links an existing system provider. This app never adds a system account or reads the inbox.

| Method | Search | Download |
| --- | --- | --- |
| Android account directory | Email, number or name lookup through an installed provider | Individual results only when the provider permits copying |
| ActiveSync | Global Address List, up to 100 matches | Default personal Contacts folder |
| Exchange Web Services (EWS) | ResolveNames, up to 100 matches | Default personal Contacts folder |
| Microsoft Graph | Organization name or email prefix | Personal contacts or permitted organization names and email addresses |
| CardDAV | Filter results after retrieval | Address book at the provided HTTPS collection URL |

### Find and save a contact

Open **Directory**, choose a connected account and enter at least two characters for a lookup. Tap **Call** to open the dialer without saving. Search results depend on the fields your provider returns. If you get 100 matches, try a more specific name.

Choose a company category and tap **Save** next to one person, or filter and confirm the group save. A matching email or a matching name and phone list for a person with no email is skipped within that category. **Directory → Company contacts** lets you browse saved copies offline. Private entries in Spare stay separate.

### Troubleshooting

If a directory lookup works, use that method for coworkers. The default personal folder may be empty. An empty HTTP 200 after sync initialization now finishes the import. Other unexpected responses show the stage, HTTP status, content type category and byte count when available.

Select **Settings → Connection log → Copy**. Entries include the app version, time, method, operation and outcome. New directory attempts also include elapsed time. Inspect the text before sharing. Do not send passwords, raw web requests, cookies or tokens.

On HTTP 401, check the sign-in methods reported in the log before trying again. A working browser or managed mail app does not guarantee third-party access. The on-premises connectors use Basic authentication over verified HTTPS. They do not support NTLM, integrated Windows authentication, device enrollment or form-based web login. Ask IT for approved access if required. There is no automatic login retry across methods.

## Bring your contacts

Open **Settings → Import or restore**. Review the list before saving. Likely duplicates start unchecked. Choose **Names and email addresses only** to leave numbers and other fields out of an import.

| Source | How to import |
| --- | --- |
| Android contacts | Open the read-only **Phone** tab to include phone birthdays and photos. |
| Gmail / Google Contacts | Sign in through the browser, export vCard or Google CSV and choose **Open file**. Use desktop view if the export menu is hidden. |
| Outlook / Exchange Online | Use a registered Microsoft public client ID and approve Contacts.Read in the browser. See the [setup guide](docs/ARCHITECTURE.md#microsoft-personal-accounts-outlook-and-exchange-online). A CSV export also works. |
| CardDAV | Use the final HTTPS address book URL, username and app password. The server must support address book queries. |
| Other providers | Open a UTF-8 vCard or supported CSV export. For on-premises Exchange, add the server in Settings → Accounts. |

Reviewed imports create one-time copies. Changes stay in Spare Contact. For connection failures, **Settings → Connection log** shows a short diagnostic you can share or clear. Never post credentials or address books in a bug report.

## Back up and restore

Open **Settings → Back up data** and select a destination. Encrypted backups include both local address books, contact photos, notes, categories and favorites. When accounts are available, **Accounts and icons** is selected by default. This includes display names, custom pictures, service details, usernames and protocol settings.

**Include saved account passwords** is off by default and available only in encrypted backups. Anyone with the file and its backup password can use included credentials. Leave it off unless your organization permits it. Store the backup password safely because it cannot be recovered. Plain JSON is readable and contains contacts only. Microsoft access tokens, Android account credentials, connection logs, phone contacts and device preferences are always excluded.

Use **Settings → Import or restore → Open file**, unlock the backup and review the accounts and contacts before confirming. Existing account profiles are skipped. Profiles without passwords need a new sign-in. Android directories must be linked again. Backups may contain accounts alone. The file size limit is 16 MiB.

Read [Architecture and privacy](docs/ARCHITECTURE.md) for permission boundaries, file formats, provider setup and calendar behavior.

## Build and test

Use JDK 17, Android SDK Platform 35 and Build Tools 35.0.0. Open the project root in Android Studio or run the included Gradle wrapper. First build and Robolectric tests require internet access to fetch dependencies.

**Windows PowerShell**

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

**Linux or macOS**

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Add the Gradle flag `-PparallelInstall=true` to produce a separate test installation with the .parallel package suffix. The installable test build is at `app/build/outputs/apk/debug/app-debug.apk`. To distribute your own release, use Android Studio’s **Generate Signed Bundle / APK** with a private signing key you retain for future updates. Do not commit keystores or passwords.

## Support and credits

Developed by **Mehrshad Matinfar**. Report bugs on [GitHub Issues](https://github.com/mehrshadmatinfar/Spare-Contacts/issues) or Telegram [@mehrshadmatinfar](https://t.me/mehrshadmatinfar). Include the Android version, app version and steps to reproduce. Remove personal details from screenshots.

Calendar behavior was checked against the [Persian Calendar project](https://github.com/persian-calendar/persian-calendar) and its [calendar module](https://github.com/persian-calendar/calendar). Spare Contact is released under the [MIT license](LICENSE).
