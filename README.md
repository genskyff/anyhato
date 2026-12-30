# <img src="docs/assets/icon.png" width="36" alt=""> AnyHato

AnyHato forwards incoming SMS messages to one or more Telegram chats through your own bot. It runs on Android 15 and later and supports multiple SIMs, including eSIMs.

Filter messages by SIM, sender, or keyword and choose a message template for each destination.

<p>
  <img src="docs/assets/screenshots/home.png" width="30%" alt="Forwarding routes and delivery history">
  <img src="docs/assets/screenshots/rule.png" width="30%" alt="A rule that filters messages by keyword and receiving SIM">
  <img src="docs/assets/screenshots/template.png" width="30%" alt="Message template editor with a live preview">
</p>

Screenshots use sample data.

## Getting started

1. Download `AnyHato-<version>.apk` from [GitHub Releases](https://github.com/genskyff/anyhato/releases). [Verify the APK](docs/release.md#verify-an-apk) before installing it.
2. Send `/newbot` to [@BotFather](https://t.me/BotFather) to create a bot. Open your new bot, tap **Start**, and send it a test message.
3. In AnyHato, tap **Set up** and enter a destination name, the Bot Token, and the Chat ID. Tap **Help** to find your Chat ID.
4. Review what will be sent and where. Allow AnyHato to receive SMS, then turn on forwarding. Send a test SMS to your phone using sample data and check the result on the home screen.

**If forwarding is on and no rules are enabled, every new SMS goes to every enabled destination.** This can include verification codes. Telegram bot chats are not end-to-end encrypted.

[Privacy and permissions](docs/privacy.md) · [Build and architecture](docs/architecture.md) · [Releases](docs/release.md) · [Report a security issue](SECURITY.md) · [AGPL-3.0](LICENSE) · [Third-party notices](NOTICE)
