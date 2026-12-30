# BribeBank Privacy Policy

_Last updated: December 30, 2026_

BribeBank is a family app for chores, tasks and rewards. It is published on Google Play by homeflixlab ("we"). This policy explains what the BribeBank Android app collects, where that data goes, and the choices you have.

## The short version

- BribeBank connects only to a **BribeBank server that your family chooses**: one you run yourself, or one run by someone you trust. We don't run that server, and your family's data is not sent to us.
- The app sends **crash reports** to us through Google Firebase Crashlytics so we can fix bugs. They don't include your family's tasks, rewards, names or photos.
- **No ads, no tracking and no selling of data.** BribeBank has no advertising or analytics SDKs, and it never asks for your location, contacts or email address.

## Data your family's server stores

When you set up BribeBank, you type in the address of your family's server. Everything you enter in the app is sent to and stored on that server, which is controlled by whoever runs it:

- **Accounts:**
  - family name, display names and usernames;
  - passwords, which the server stores hashed, never in plain text;
  - profile pictures and colours, theme and preferences;
  - time zone, used for recurring tasks.
- **Family activity:**
  - tasks, rewards, tickets, store items, the prize wheel and savings goals;
  - history, notifications, and any **photos added as proof** of a finished task.
- **Notification tokens:** a Firebase Cloud Messaging token for each signed-in phone, so the server can send notifications.

Parents create and manage their children's accounts. A parent can delete a child's account, and the whole family, from the app. Deleting it removes that data from the family's server.

We don't receive or have access to any of this data unless we run your family's server ourselves.

## Data that stays on your phone

- **Your sign-in session** is stored on the phone, encrypted with the Android Keystore.
- **Fingerprint sign-in** (optional) uses Android's biometric prompt. Your fingerprint is handled entirely by Android and never reaches BribeBank or any server. The app only keeps a sign-in token protected by a key that unlocks with your fingerprint.
- **Recent family data** is cached on the phone so the app opens quickly and works briefly offline.

## Crash reports (Firebase Crashlytics)

When the app crashes or hits a serious error, it sends a crash report to us through **Google Firebase Crashlytics**. A report contains:

- the technical details of the error (a stack trace);
- the app version, the phone model, the Android version and the date and time;
- a random installation ID that Crashlytics generates.

Crash reports don't contain names, usernames, passwords, tasks, rewards or photos. We use them only to find and fix bugs, and Google keeps them for 90 days. Google processes this data under the [Firebase privacy terms](https://firebase.google.com/support/privacy).

## Notifications (Firebase Cloud Messaging)

Notifications, such as "a task was approved", are sent by your family's server through **Google Firebase Cloud Messaging**, the standard Android notification service. Google passes them to your phone.

## Children

BribeBank is meant to be used by families, including children. Children use accounts their parent creates in the app, and the app has no ads or links to buy anything. A child's data goes only to their family's server, apart from crash reports, which carry no personal information.

A parent can review, change or delete their child's information at any time in the app. If you have questions about a child's data, contact the person who runs your family's server, or contact us below.

## Sharing and selling

We don't sell personal data or share it with advertisers or data brokers. The only third party involved is Google, which provides crash reporting and notification delivery as described above.

## Security

- The app requires an encrypted (HTTPS) connection to your family's server.
- Passwords are stored hashed on the server.
- Sign-in data on the phone is encrypted.

## Deleting your account

You can delete your data from inside the app at any time:

- **A child** can delete their own account in **Me → Delete my account**.
- **A parent** can:
  - delete their own account (**Delete my account** on their profile);
  - remove a child's account (**Remove** on the child's profile);
  - delete the whole family, with every account, task, reward and photo (**Delete the family** in family settings).

Deletion removes the data from your family's server immediately and can't be undone.

Because your family's data is stored on your family's server and not with us, the person who runs that server can also delete it directly.

To have your crash reports deleted, or if you can't use the app, email support@homeflixlab.com. See also [how to delete your account](https://icanhazskillz.github.io/BribeBank/delete-account). Crash reports carry no names, so tell us roughly when the crashes happened and on which phone model.

## Changes

If this policy changes, we'll update it here and change the date at the top.

## Contact

Questions or requests: email support@homeflixlab.com.
