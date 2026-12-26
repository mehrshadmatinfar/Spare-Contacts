<div align="center">
  <img src="app/src/main/res/drawable-nodpi/spare_logo.webp" width="104" alt="Spare Contacts logo">
  <h1>Spare Contacts</h1>
  <p>A separate Android address book for the numbers you want to keep out of your phone’s contacts.</p>
  <p><strong>1.0.1</strong> · Android 8.0+ · Kotlin · Jetpack Compose · Material 3</p>
  <p><a href="#get-started">Get started</a> · <a href="#birthdays-and-widgets">Birthdays</a> · <a href="#email-and-exchange">Email</a> · <a href="#bring-your-contacts">Import</a> · <a href="#build-and-test">Build</a> · <a href="https://github.com/mehrshadmatinfar/Spare-Contacts/issues">Report a bug</a></p>
</div>

## About the project

Save a barber, a repair shop or a delivery driver, find their number later and call with one tap. Spare Contacts keeps its own address book on your device. Saving a number here does not create an Android contact for Telegram, WhatsApp or other apps to discover.

You can use the local address book without signing in or granting contact access. The interface follows your system theme, with **Light** and **Dark** overrides in Settings.

| Tab | What you can do |
| --- | --- |
| Spare | Search private contacts and add numbers, nicknames and jobs |
| Phone | Link or disconnect your read-only Android address book |
| Birthdays | Compare upcoming Jalali and Miladi anniversaries |
| Email | Look up colleagues, review contacts or read your inbox |
| Settings | Choose a theme, set reminders, back up contacts and check connection errors |

## Get started

1. In **Spare**, tap **Add contact**, enter a name and add one or more phone numbers. Include the country code, such as +98, for messaging links.
2. Choose an existing category or type a new one. Add a nickname, job, photo, email, birthday, Instagram or Telegram username, favorite star and private notes as needed.
3. Search by name, nickname, job, number, username or category. Numbers can include spacing, parentheses, hyphens and Persian or Arabic digits. Tap the phone icon to open the dialer, or tap a row for the complete profile.
4. Use **Share** to send just a phone number, a vCard, or a full contact as JSON. JSON includes the photo and notes. vCard omits those two fields.

Opening an external app gives it the selected address or number. Calls and texts may appear in system history. Messaging links depend on the recipient’s account and privacy settings. Existing copies in your phone or online accounts remain visible wherever they were already saved.

## Phone contacts

Open **Phone → Link phone contacts** to grant read access. The Phone tab shows your Android contacts, including their photos, numbers, email addresses and birthdays. Change them in your phone’s Contacts app. Spare Contacts refreshes the linked list on changes and when you return. **Disconnect** removes the linked view and excludes these birthdays from future reminders and widget updates.

**Spare** holds your private entries. **Birthdays** combines both sources and labels phone entries. Backups only include Spare. If you imported phone contacts with 1.0.0, those copies remain private records. Review them before deleting any duplicates.

## Birthdays and widgets

Enter a birthday in **Jalali** or **Miladi** (Gregorian) using YYYY-MM-DD. Switching calendars converts the full date in the editor. If the year is unknown, enter MM-DD. Both views then follow the original calendar.

The two calendars can place the same anniversary on different days. For someone born on **1 Farvardin 1403 / March 20, 2024**, the next anniversaries are March 20, 2025 in Miladi and March 21, 2025 in Jalali. Open the profile to compare both dates. On a shorter year, the app observes February 29 on February 28 and Esfand 30 on Esfand 29.

* **Home screen** — Long-press an empty area, select Widgets and find Spare Contacts. Add the Jalali widget, the Miladi widget or both. Each sorts birthdays independently.
* **1 × 1 and 2 × 1** — See the next birthday or the next two birthdays. Tap a photo or name to open the profile.
* **4 × 1** — Four rows show a photo or initials, month/day, name, days remaining and the age the person will turn if the year is known. Today’s birthdays appear larger with a confetti background. Make it taller to see up to eight people. The available space depends on your launcher.
* **Reminders** — Choose a calendar in Settings and enable birthday reminders. Android 13+ asks for notification permission. The app checks after 8 AM local time. Android may defer background work. Each alert uses the person’s photo or initials.

## Email and Exchange

Open **Email**, select your provider and enter your address. This session runs inside Spare Contacts without adding an account to Android.

### Find someone in Outlook People

1. Choose **Exchange and Office 365 → Work server → Directory**. Enter at least two characters of a colleague’s name, alias or email.
2. Paste your HTTPS Outlook Web Access (OWA) URL or the Exchange Web Services (EWS) address supplied by IT. The app suggests the EWS address from the webmail host. Check it before entering a password.
3. Enter the sign-in name your organization requires and choose **Search directory**. Review up to 100 matches. Available details depend on which fields your directory returns. You can filter the results locally by phone number.
4. Use the add-person icon to review one contact or review the results together. Choose **Names and email addresses only** to omit phone numbers and other fields. Saving makes private copies.

**Contacts** reads up to 100 entries from the default personal Exchange contacts folder. **Inbox** reads recent messages. The on-premises connector requires an authorized EWS endpoint supporting Exchange 2013 requests and Basic authentication over HTTPS. A working OWA page alone does not establish EWS access. If your workplace requires integrated Windows authentication, a browser-only form or single sign-on, ask IT about supported app access. Do not disable certificate checks.

### Read email

* **Google and Yahoo** use secure IMAP with an app password where the provider allows it. **Other** accepts a custom TLS host and port, typically 993.
* **Outlook, Hotmail and Live** or **Exchange and Office 365 → Microsoft 365** use Microsoft sign-in. You need a registered public client ID with delegated Mail.Read. See the [setup guide](docs/ARCHITECTURE.md#microsoft-personal-accounts-outlook-and-exchange-online).
* **Download inbox** retrieves up to 20 recent messages as text. Tap a message to read it, save a text file or review the sender as a spare contact. Long messages may be shortened. Attachments are excluded. The app does not send, delete or mark messages as read.
* Passwords and tokens are used for the current request. Leaving Email clears the in-app message list. Files you save remain in your chosen destination.

## Bring your contacts

Open **Settings → Import or restore**. Review the list before saving. Likely duplicates start unchecked. Choose **Names and email addresses only** to leave numbers and other fields out of an import.

| Source | How to import |
| --- | --- |
| Android contacts | Open the read-only **Phone** tab to include phone birthdays and photos. |
| Gmail / Google Contacts | Sign in through the browser, export vCard or Google CSV and choose **Open file**. Use desktop view if the export menu is hidden. |
| Outlook / Exchange Online | Use a registered Microsoft public client ID and approve Contacts.Read in the browser. See the [setup guide](docs/ARCHITECTURE.md#microsoft-personal-accounts-outlook-and-exchange-online). A CSV export also works. |
| CardDAV | Use the final HTTPS address book URL, username and app password. The server must support address book queries. |
| Other providers | Open a UTF-8 vCard or supported CSV export. For on-premises Exchange use the Email tab described above. |

Reviewed imports create one-time copies. Changes stay in Spare Contacts. Inbox access is a separate action in Email. For connection failures, **Settings → Connection log** shows a short diagnostic you can share or clear. Never post credentials or address books in a bug report.

## Back up and restore

Use **Settings → Back up contacts** and choose a destination. Encryption is selected by default. Store the password safely. There is no password recovery. Plain JSON is readable by anyone who has the file.

Restore with **Import or restore → Open file**. Review the entries and select **Import**. Backups include private contact photos, nicknames, jobs, categories, favorites and notes. Linked phone entries and mail are excluded. Device settings and logs stay separate. Files are limited to 16 MiB. Back up before uninstalling, clearing app storage or changing signing certificates.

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

The installable test build is at `app/build/outputs/apk/debug/app-debug.apk`. To distribute your own release, use Android Studio’s **Generate Signed Bundle / APK** with a private signing key you retain for future updates. Do not commit keystores or passwords.

## Support and credits

Developed by **Mehrshad Matinfar**. Report bugs on [GitHub Issues](https://github.com/mehrshadmatinfar/Spare-Contacts/issues) or Telegram [@mehrshadmatinfar](https://t.me/mehrshadmatinfar). Include the Android version, app version and steps to reproduce. Remove personal details from screenshots.

Calendar behavior was checked against the [Persian Calendar project](https://github.com/persian-calendar/persian-calendar) and its [calendar module](https://github.com/persian-calendar/calendar). Spare Contacts is released under the [MIT license](LICENSE).
