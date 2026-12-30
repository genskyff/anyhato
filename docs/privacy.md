# Privacy and permissions

AnyHato sends messages directly to the Telegram Bot API over HTTPS. It has no relay server, analytics, ads, or crash reporting. Use it only on devices and in chats you are authorized to manage.

## What leaves your phone

After you add a destination, review what it will receive and the risks of forwarding. You can then grant access and turn on forwarding. Each destination uses its own template, which can include the message body, phone numbers, SIM details, carrier, and timestamps.

- **With forwarding on and no rules enabled, every new SMS goes to every enabled destination.** AnyHato asks for confirmation before you turn off the last active rule. To pause all forwarding, use the switch on the home screen.
- AnyHato masks both the sender’s number and the receiving SIM’s number by default. It keeps the first three and last four digits of long numbers and shows numbers of seven digits or fewer in full. Choose **None** to omit a number field. Phone numbers and verification codes in the message body remain visible.
- Telegram stores bot messages in the cloud. Anyone with access to the chat may read them. [Bot chats lack end-to-end encryption](https://telegram.org/faq#q-how-secure-is-telegram). Spoiler formatting such as `||text||` only hides the text on screen.
- The Telegram request URL contains your bot token. A link copied from **Help** can include it. AnyHato marks sensitive clipboard content, but you should still keep the link private and paste it only where you trust the recipient.
- **Settings → About → Check for updates** queries GitHub for the latest public release. The version comparison happens on your phone. GitHub receives your IP address, but no messages, credentials or settings. If a newer version is available, AnyHato opens its release page.

## What stays on your phone

- **Settings.** AnyHato encrypts destinations, bot tokens, rules, templates, and source settings with AES-GCM in private app storage. [Android Keystore](https://developer.android.com/privacy-and-security/keystore) manages the key. If decryption fails, AnyHato stops forwarding and preserves the file. Permanent loss of the key makes the settings unrecoverable.
- **History.** The local database stores the original sender, available SIM and carrier details, timestamps, destination name, masked destination ID, and delivery result. It stores the receiving phone number only when **Log receiving phone number** is on and the number is available. The database has no separate encryption. The home screen masks phone numbers, while the details view can show recorded numbers in full.
- **Body searches.** AnyHato does not save incoming SMS bodies. When you search by content, it queries the system inbox. Deleted or restricted messages may no longer match. The search term stays in memory. Other history filters are saved locally.
- **Backups and previews.** Settings, history, and filters are excluded from cloud backups and device transfers. Screenshots and Android's Recents previews can include anything visible on screen.

In **Settings → Data management**, choose **Clear forwarding history** to remove local records or **Clear all app data** to reset AnyHato. Both options leave messages in the system inbox and Telegram chats untouched.

## Runtime permissions

| Permission | When AnyHato uses it |
| --- | --- |
| Receive SMS (`RECEIVE_SMS`) | Required to forward new SMS messages. Existing messages are never forwarded retroactively. |
| Read phone state (`READ_PHONE_STATE`) | Optional. Identifies the receiving SIM, carrier, and subscription. |
| Read phone numbers (`READ_PHONE_NUMBERS`) | Optional. Works with SIM identification. Some carriers leave the number blank. |
| Read SMS (`READ_SMS`) | Optional. Used only when you search the inbox by message content. |
| Notifications (`POST_NOTIFICATIONS`) | Optional. Shows forwarding status and temporary delivery notifications. |

AnyHato also uses network access, connectivity information, boot broadcasts, short-lived foreground services, and a wake lock during delivery. See **Settings → Permissions and access → All permissions** for the complete list.

Without phone state access, subscription-specific rules pause. Slot-based rules can still match if Android supplies a slot. When the slot is unknown, only rules that accept any SIM can match.

If AnyHato detects that no forwarding route is available, it switches forwarding off. Turn it back on manually once the route is available again. If you revoke and restore a permission while the app is stopped, it may miss that change.

Unlock your phone once after a restart. If forwarding stalls while the phone is locked, check **Settings → Background activity**. RCS and other messages delivered over the internet may never trigger an SMS broadcast.
